package fun.arbuzikland.guard;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import fr.xephi.authme.api.v3.AuthMeApi;
import fr.xephi.authme.api.v3.AuthMePlayer;

import org.bukkit.Bukkit;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Аккаунты для тестового лаунчера, пока нет общего бэкенда: сервер и лаунчер на одном ПК.
 *
 * Слушает только 127.0.0.1 и работает с базой AuthMe, поэтому ник, занятый на сервере, занят и в лаунчере.
 * Отсюда же лаунчер берёт профиль игрока (PlayerProfiles) и онлайн.
 * Ничего не хранит в памяти: вход и ключ игры подписаны секретом из local-secret.bin и переживают
 * перезапуск сервера. На боевом сервере это выключено, там аккаунтами занимается бэкенд.
 */
final class LocalAccounts {
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final Pattern PASSWORD = Pattern.compile("[!-~]{8,64}");
    private static final Duration SESSION = Duration.ofDays(30);
    private static final int MAX_BODY = 4096;

    private final Logger log;
    private final byte[] secret;
    private final PlayerProfiles profiles;
    private final HttpServer server;
    private final ExecutorService threads = Executors.newFixedThreadPool(2);

    private static final class Refused extends Exception {
        final int status;
        final String code;

        Refused(int status, String code, String message) {
            super(message);
            this.status = status;
            this.code = code;
        }
    }

    private interface Action {
        JsonObject run(JsonObject body) throws Refused;
    }

    LocalAccounts(Logger log, Path dataFolder, int port, PlayerProfiles profiles) throws IOException {
        this.log = log;
        this.profiles = profiles;
        this.secret = loadSecret(dataFolder.resolve("local-secret.bin"));
        this.server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 0);
        server.setExecutor(threads);
        route("/nick", this::nick);
        route("/register", this::register);
        route("/login", this::login);
        route("/session", this::session);
        route("/password", this::password);
        route("/game", this::game);
        route("/profile", this::profile);
        route("/status", this::status);
        server.start();
    }

    void stop() {
        server.stop(0);
        threads.shutdownNow();
    }

    /** Подписал ли отчёт мода лаунчер, в котором вошли в этот аккаунт: ключ сегодняшний или вчерашний. */
    boolean signedByLauncher(String name, String payload, String mac) {
        AuthMePlayer account = find(name).orElse(null);
        if (account == null) return false;
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        for (LocalDate day : new LocalDate[]{today, today.minusDays(1)}) {
            byte[] want = hmac(HexFormat.of().parseHex(gameKey(account, day)), payload);
            if (same(HexFormat.of().formatHex(want), mac)) return true;
        }
        return false;
    }

    // ---------------- запросы лаунчера ----------------

    private JsonObject nick(JsonObject body) {
        String name = text(body, "name");
        boolean valid = NAME.matcher(name).matches();
        JsonObject out = new JsonObject();
        out.addProperty("valid", valid);
        out.addProperty("available", valid && !AuthMeApi.getInstance().isRegistered(name));
        return out;
    }

    private synchronized JsonObject register(JsonObject body) throws Refused {
        String name = text(body, "name");
        String password = text(body, "password");
        if (!NAME.matcher(name).matches()) throw new Refused(400, "bad_name", "Ник: 3–16 символов — латиница, цифры и _");
        checkNewPassword(name, password);
        AuthMeApi api = AuthMeApi.getInstance();
        if (api.isRegistered(name) || !api.registerPlayer(name, password)) {
            throw new Refused(409, "name_taken", "Этот ник уже зарегистрирован. Если он ваш, войдите с паролем.");
        }
        log.info(name + ": регистрация из лаунчера");
        return entered(account(name));
    }

    private JsonObject login(JsonObject body) throws Refused {
        String name = text(body, "name");
        AuthMePlayer account = find(name).orElseThrow(() ->
                new Refused(401, "not_registered", "Такого аккаунта нет. Сначала зарегистрируйтесь."));
        if (!AuthMeApi.getInstance().checkPassword(name, text(body, "password"))) {
            throw new Refused(401, "bad_credentials", "Неверный пароль");
        }
        return entered(account);
    }

    private JsonObject session(JsonObject body) throws Refused {
        return entered(authorized(body));
    }

    private JsonObject password(JsonObject body) throws Refused {
        AuthMePlayer account = authorized(body);
        String next = text(body, "newPassword");
        if (!AuthMeApi.getInstance().checkPassword(account.getName(), text(body, "oldPassword"))) {
            throw new Refused(403, "bad_credentials", "Текущий пароль неверен");
        }
        checkNewPassword(account.getName(), next);
        AuthMeApi.getInstance().changePassword(account.getName(), next);
        awaitPassword(account.getName(), next);
        return new JsonObject();
    }

    /** AuthMe меняет пароль в фоне и об итоге не сообщает, поэтому отвечаем лаунчеру, когда новый уже подходит. */
    private static void awaitPassword(String name, String password) throws Refused {
        for (int attempt = 0; attempt < 25; attempt++) {
            if (AuthMeApi.getInstance().checkPassword(name, password)) return;
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new Refused(500, "not_changed", "Сервер не сменил пароль. Попробуйте ещё раз.");
    }

    private JsonObject game(JsonObject body) throws Refused {
        AuthMePlayer account = authorized(body);
        JsonObject out = new JsonObject();
        out.addProperty("name", account.getName());
        out.addProperty("guardKey", gameKey(account, LocalDate.now(ZoneOffset.UTC)));
        return out;
    }

    private JsonObject profile(JsonObject body) throws Refused {
        AuthMePlayer account = authorized(body);
        JsonObject out = new JsonObject();
        out.addProperty("registeredAt", account.getRegistrationDate().toEpochMilli());
        try {
            out.add("game", profiles.load(account.getName()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new Refused(503, "busy", "Сервер останавливается");
        } catch (Exception e) {
            log.log(Level.WARNING, "Профиль " + account.getName() + " для лаунчера", e);
            throw new Refused(503, "busy", "Сервер сейчас занят и не отдал профиль. Попробуйте через минуту.");
        }
        return out;
    }

    private JsonObject status(JsonObject body) {
        JsonObject out = new JsonObject();
        out.addProperty("players", Bukkit.getOnlinePlayers().size());
        out.addProperty("max", Bukkit.getMaxPlayers());
        out.addProperty("version", Bukkit.getMinecraftVersion());
        return out;
    }

    // ---------------- аккаунты и подписи ----------------

    private static Optional<AuthMePlayer> find(String name) {
        return NAME.matcher(name).matches() ? AuthMeApi.getInstance().getPlayerInfo(name) : Optional.empty();
    }

    private static AuthMePlayer account(String name) {
        return find(name).orElseThrow(() -> new IllegalStateException("Аккаунт " + name + " исчез сразу после записи"));
    }

    private static void checkNewPassword(String name, String password) throws Refused {
        if (!PASSWORD.matcher(password).matches()) {
            throw new Refused(400, "weak_password", "Пароль — от 8 до 64 символов: латинские буквы, цифры и символы, без пробелов");
        }
        if (password.equalsIgnoreCase(name)) throw new Refused(400, "weak_password", "Пароль не должен совпадать с ником");
    }

    private JsonObject entered(AuthMePlayer account) {
        String head = account.getName() + "." + System.currentTimeMillis() / 1000;
        JsonObject out = new JsonObject();
        out.addProperty("name", account.getName());
        out.addProperty("token", head + "." + sign("session", account, head));
        JsonObject known = profiles.lastKnown(account.getName());
        for (String key : new String[]{"rank", "rankColor"}) {
            if (known.has(key)) out.add(key, known.get(key));
        }
        return out;
    }

    private AuthMePlayer authorized(JsonObject body) throws Refused {
        String token = text(body, "token");
        String[] part = token.split("\\.");
        if (part.length == 3 && part[1].matches("\\d{1,12}")) {
            AuthMePlayer account = find(part[0]).orElse(null);
            boolean fresh = Long.parseLong(part[1]) + SESSION.toSeconds() > System.currentTimeMillis() / 1000;
            if (account != null && fresh && same(sign("session", account, part[0] + "." + part[1]), part[2])) return account;
        }
        throw new Refused(401, "unauthorized", "Нужно войти в аккаунт");
    }

    private String gameKey(AuthMePlayer account, LocalDate day) {
        return sign("game", account, day.toString());
    }

    /** Дата регистрации в подписи: удалили аккаунт и заняли ник заново — старые входы не действуют. */
    private String sign(String purpose, AuthMePlayer account, String value) {
        String data = String.join("|", purpose, account.getName(), String.valueOf(account.getRegistrationDate()), value);
        return HexFormat.of().formatHex(hmac(secret, data));
    }

    private static byte[] hmac(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean same(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] loadSecret(Path file) throws IOException {
        if (Files.exists(file)) {
            byte[] saved = Files.readAllBytes(file);
            if (saved.length == 32) return saved;
        }
        byte[] fresh = new byte[32];
        new SecureRandom().nextBytes(fresh);
        Files.createDirectories(file.getParent());
        Files.write(file, fresh);
        return fresh;
    }

    // ---------------- HTTP ----------------

    private void route(String path, Action action) {
        server.createContext(path, exchange -> {
            try (exchange) {
                int status = 200;
                JsonObject out;
                try {
                    out = action.run(read(exchange));
                    out.addProperty("ok", true);
                } catch (Refused e) {
                    status = e.status;
                    out = error(e.getMessage(), e.code);
                } catch (RuntimeException e) {
                    log.log(Level.SEVERE, "Запрос лаунчера " + path, e);
                    status = 500;
                    out = error("Ошибка сервера, подробности в его консоли", "internal");
                }
                byte[] data = out.toString().getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
                exchange.sendResponseHeaders(status, data.length);
                exchange.getResponseBody().write(data);
            }
        });
    }

    /** Свой заголовок сайт из браузера поставить не может, поэтому открытая вкладка сюда не достучится. */
    private static JsonObject read(HttpExchange exchange) throws IOException, Refused {
        if (!"POST".equals(exchange.getRequestMethod()) || !"1".equals(exchange.getRequestHeaders().getFirst("X-Arbuzik-Launcher"))) {
            throw new Refused(403, "forbidden", "Запрос не из лаунчера");
        }
        byte[] raw = exchange.getRequestBody().readNBytes(MAX_BODY + 1);
        if (raw.length > MAX_BODY) throw new Refused(413, "too_large", "Слишком большой запрос");
        try {
            return JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new Refused(400, "bad_request", "Некорректный запрос");
        }
    }

    private static String text(JsonObject body, String key) {
        return body.has(key) && body.get(key).isJsonPrimitive() ? body.get(key).getAsString() : "";
    }

    private static JsonObject error(String message, String code) {
        JsonObject out = new JsonObject();
        out.addProperty("ok", false);
        out.addProperty("error", message);
        out.addProperty("code", code);
        return out;
    }
}
