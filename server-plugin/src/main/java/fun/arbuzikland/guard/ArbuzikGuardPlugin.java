package fun.arbuzikland.guard;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.xephi.authme.api.v3.AuthMeApi;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ArbuzikGuard — вход без пароля для игроков из Arbuzik Land Client.
 *
 * Поток: игрок вошёл → сервер шлёт одноразовый nonce в канал arbuzik:guard_challenge →
 * мод arbuzik-guard отвечает в arbuzik:guard_report отчётом, подписанным HMAC-ключом игровой сессии
 * (ключ лаунчер получил, войдя в аккаунт) → бэкенд проверяет подпись, nonce и время
 * (/api/internal/guard/verify) → identity=true: плагин входит в AuthMe за игрока.
 *
 * local-accounts: true — бэкенда нет, аккаунты лаунчера и подпись проверяет сам плагин (LocalAccounts).
 *
 * Нет мода, нет ответа или бэкенд недоступен — игрок просто вводит пароль в окне AuthMe.
 * До входа его держит на месте сам AuthMe. С require-launcher: true такие игроки получают kick,
 * как и те, у кого моды отличаются от эталона из подписанного manifest.json.
 */
public final class ArbuzikGuardPlugin extends JavaPlugin implements Listener, PluginMessageListener {
    static final String CH_CHALLENGE = "arbuzik:guard_challenge";
    static final String CH_REPORT = "arbuzik:guard_report";

    private static final int LOGIN_ATTEMPTS = 5;

    private final SecureRandom random = new SecureRandom();
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();
    private final MiniMessage mm = MiniMessage.miniMessage();
    private HttpClient http;
    /** Не null, когда аккаунты лаунчера обслуживает сам сервер (local-accounts в config.yml). */
    private LocalAccounts local;
    private PlayerProfiles profiles;
    /** Бэкенд не принял профиль: пишем об этом в консоль один раз, а не раз в минуту. */
    private volatile boolean profilesRefused;

    private static final class Pending {
        final String nonce;
        volatile boolean challengeSent;
        volatile boolean reportReceived;
        BukkitTask timeout;

        Pending(String nonce) {
            this.nonce = nonce;
        }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        getServer().getMessenger().registerOutgoingPluginChannel(this, CH_CHALLENGE);
        getServer().getMessenger().registerIncomingPluginChannel(this, CH_REPORT, this);
        getServer().getPluginManager().registerEvents(this, this);
        boolean localAccounts = getConfig().getBoolean("local-accounts.enabled", false);
        try {
            profiles = new PlayerProfiles(this, localAccounts ? snapshot -> { } : this::sendProfile);
        } catch (IOException e) {
            throw new UncheckedIOException("Не создать папку профилей игроков", e);
        }
        if (localAccounts) {
            int port = getConfig().getInt("local-accounts.port", 25580);
            try {
                local = new LocalAccounts(getLogger(), getDataFolder().toPath(), port, profiles);
                getLogger().info("Аккаунты для лаунчера на этом ПК: 127.0.0.1:" + port);
            } catch (IOException e) {
                getLogger().severe("Лаунчер не сможет войти, порт " + port + " занят или недоступен: " + e.getMessage());
            }
        } else if ("CHANGE_ME".equals(getConfig().getString("api-secret"))) {
            getLogger().severe("api-secret не настроен в config.yml — игрокам из лаунчера придётся вводить пароль.");
        }
    }

    @Override
    public void onDisable() {
        if (local != null) local.stop();
        if (profiles != null) profiles.stop();
        pending.values().forEach(p -> {
            if (p.timeout != null) p.timeout.cancel();
        });
        pending.clear();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String @NotNull [] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            reloadConfig();
            sender.sendMessage(Component.text("ArbuzikGuard: конфиг перезагружен"));
            return true;
        }
        return false;
    }

    // ---------------- вход / выход ----------------

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        byte[] nonceBytes = new byte[24];
        random.nextBytes(nonceBytes);
        Pending st = new Pending(HexFormat.of().formatHex(nonceBytes));
        pending.put(p.getUniqueId(), st);

        if (requireLauncher(p)) {
            int timeout = Math.max(5, getConfig().getInt("timeout-seconds", 15));
            st.timeout = Bukkit.getScheduler().runTaskLater(this, () -> {
                if (pending.get(p.getUniqueId()) == st && p.isOnline()) {
                    getLogger().warning(p.getName() + ": нет отчёта arbuzik-guard за " + timeout + " с (challengeSent=" + st.challengeSent + ")");
                    p.kick(msg("messages.no-mod"));
                }
            }, timeout * 20L);
        }

        // Клиент мог зарегистрировать канал ещё до входа (configuration phase) — тогда шлём сразу.
        Bukkit.getScheduler().runTaskLater(this, () -> trySendChallenge(p), 2L);
    }

    @EventHandler
    public void onRegisterChannel(PlayerRegisterChannelEvent e) {
        if (CH_CHALLENGE.equals(e.getChannel())) Bukkit.getScheduler().runTask(this, () -> trySendChallenge(e.getPlayer()));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Pending st = pending.remove(e.getPlayer().getUniqueId());
        if (st != null && st.timeout != null) st.timeout.cancel();
    }

    private void trySendChallenge(Player p) {
        Pending st = pending.get(p.getUniqueId());
        if (st == null || st.challengeSent || !p.isOnline()) return;
        if (!p.getListeningPluginChannels().contains(CH_CHALLENGE)) return; // мод ещё не объявил канал (или его нет)
        st.challengeSent = true;
        p.sendPluginMessage(this, CH_CHALLENGE, writeString(st.nonce));
    }

    // ---------------- отчёт ----------------

    @Override
    public void onPluginMessageReceived(@NotNull String channel, @NotNull Player player, byte @NotNull [] message) {
        if (!CH_REPORT.equals(channel)) return;
        Pending st = pending.get(player.getUniqueId());
        if (st == null || !st.challengeSent || st.reportReceived) return; // ответ без запроса или повтор — игнор
        st.reportReceived = true;

        String payload;
        String mac;
        try {
            ByteBuffer buf = ByteBuffer.wrap(message);
            payload = readString(buf, 200_000);
            mac = readString(buf, 128);
        } catch (RuntimeException ex) {
            finish(player, st, false, false, "bad_packet");
            return;
        }

        if (local != null) {
            verifyLocally(player, st, payload, mac);
            return;
        }

        JsonObject body = new JsonObject();
        body.addProperty("uuid", player.getUniqueId().toString().replace("-", ""));
        body.addProperty("nonce", st.nonce);
        body.addProperty("payload", payload);
        body.addProperty("mac", mac);

        post("/internal/guard/verify", body).whenComplete((res, err) ->
                Bukkit.getScheduler().runTask(this, () -> {
                    if (!player.isOnline() || pending.get(player.getUniqueId()) != st) return;
                    if (err != null || res.statusCode() != 200) {
                        getLogger().severe("Бэкенд недоступен: " + (err != null ? err.getMessage() : "HTTP " + res.statusCode()));
                        close(player, st);
                        if (requireLauncher(player)) player.kick(msg("messages.backend-down"));
                        return;
                    }
                    JsonObject r = JsonParser.parseString(res.body()).getAsJsonObject();
                    finish(player, st, flag(r, "identity"), flag(r, "valid"), r.has("reason") ? r.get("reason").getAsString() : "unknown");
                }));
    }

    private CompletableFuture<HttpResponse<String>> post(String path, JsonObject body) {
        HttpRequest req = HttpRequest.newBuilder(URI.create(getConfig().getString("api-url", "") + path))
                .timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/json")
                .header("X-Server-Secret", getConfig().getString("api-secret", ""))
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        return http.sendAsync(req, HttpResponse.BodyHandlers.ofString());
    }

    /** Свежий снимок игрока — бэкенду: лаунчер на боевом сервере берёт профиль у него. */
    private void sendProfile(JsonObject snapshot) {
        if ("CHANGE_ME".equals(getConfig().getString("api-secret"))) return;
        post("/internal/profile", snapshot).whenComplete((res, err) -> {
            boolean refused = err != null || res.statusCode() != 200;
            if (refused && !profilesRefused) {
                getLogger().warning("Бэкенд не принял профиль игрока, в лаунчере будут старые данные: "
                        + (err != null ? err.getMessage() : "HTTP " + res.statusCode()));
            }
            profilesRefused = refused;
        });
    }

    /** Та же проверка личности, что у бэкенда. Моды сверять не с чем: подписанного manifest.json здесь нет. */
    private void verifyLocally(Player p, Pending st, String payload, String mac) {
        Bukkit.getScheduler().runTaskAsynchronously(this, () -> {
            String reason;
            try {
                JsonObject r = JsonParser.parseString(payload).getAsJsonObject();
                if (!st.nonce.equals(r.get("nonce").getAsString())) reason = "bad_nonce";
                else if (!p.getName().equals(r.get("name").getAsString())) reason = "name_mismatch";
                else if (Math.abs(System.currentTimeMillis() - r.get("ts").getAsLong()) > 120_000) reason = "stale_report";
                else if (!local.signedByLauncher(p.getName(), payload, mac)) reason = "bad_signature";
                else reason = "ok";
            } catch (RuntimeException e) {
                reason = "bad_payload";
            }
            String result = reason;
            boolean identity = result.equals("ok");
            if (!isEnabled()) return;
            Bukkit.getScheduler().runTask(this, () -> {
                if (p.isOnline() && pending.get(p.getUniqueId()) == st) finish(p, st, identity, identity, result);
            });
        });
    }

    private void finish(Player p, Pending st, boolean identity, boolean modsValid, String reason) {
        close(p, st);
        if (requireLauncher(p) && !(identity && modsValid)) {
            getLogger().warning(p.getName() + " кикнут ArbuzikGuard: " + reason);
            p.kick(mm.deserialize(getConfig().getString("messages.rejected", "<red>rejected"), Placeholder.unparsed("reason", reason)));
        } else if (identity) {
            getLogger().info(p.getName() + ": вход подтверждён лаунчером" + (modsValid ? "" : ", моды отличаются от сборки (" + reason + ")"));
            login(p, LOGIN_ATTEMPTS);
        } else {
            getLogger().warning(p.getName() + ": лаунчер не подтвердил вход (" + reason + "), нужен пароль");
        }
    }

    /** AuthMe готовит игрока ко входу в фоне, и первая попытка может прийти раньше — тогда повторяем. */
    private void login(Player p, int attemptsLeft) {
        AuthMeApi api = AuthMeApi.getInstance();
        if (!p.isOnline() || api.isAuthenticated(p)) return;
        if (attemptsLeft == 0) {
            getLogger().warning(p.getName() + ": AuthMe не принял вход из лаунчера, нужен пароль");
            return;
        }
        if (api.isRegistered(p.getName())) api.forceLogin(p);
        Bukkit.getScheduler().runTaskLater(this, () -> login(p, attemptsLeft - 1), 20L);
    }

    private void close(Player p, Pending st) {
        if (st.timeout != null) st.timeout.cancel();
        pending.remove(p.getUniqueId(), st);
    }

    private boolean requireLauncher(Player p) {
        return getConfig().getBoolean("require-launcher", false) && !p.hasPermission("arbuzikguard.bypass");
    }

    private static boolean flag(JsonObject o, String key) {
        return o.has(key) && o.get(key).getAsBoolean();
    }

    private Component msg(String path) {
        return mm.deserialize(getConfig().getString(path, path));
    }

    // ---------------- формат строк, как у Minecraft (VarInt длина + UTF-8) ----------------

    static byte[] writeString(String s) {
        byte[] data = s.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream(data.length + 5);
        int v = data.length;
        while ((v & ~0x7F) != 0) {
            out.write((v & 0x7F) | 0x80);
            v >>>= 7;
        }
        out.write(v);
        out.writeBytes(data);
        return out.toByteArray();
    }

    static String readString(ByteBuffer buf, int maxBytes) {
        int len = 0;
        for (int i = 0; ; i++) {
            if (i >= 5) throw new IllegalArgumentException("VarInt too long");
            byte b = buf.get();
            len |= (b & 0x7F) << (7 * i);
            if ((b & 0x80) == 0) break;
        }
        if (len < 0 || len > maxBytes || len > buf.remaining()) throw new IllegalArgumentException("bad string length");
        byte[] data = new byte[len];
        buf.get(data);
        return new String(data, StandardCharsets.UTF_8);
    }
}
