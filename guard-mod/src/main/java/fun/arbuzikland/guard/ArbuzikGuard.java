package fun.arbuzikland.guard;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import net.minecraft.text.TranslatableTextContent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * arbuzik-guard — клиентская часть защиты Arbuzik Land.
 *
 * 1. Подтверждает серверу вход в аккаунт, чтобы игроку не вводить пароль ещё раз. На запрос сервера
 *    (nonce) отправляет отчёт: jar-файлы из mods/ с SHA-256, id загруженных модов,
 *    версии лаунчера и манифеста. Отчёт подписан HMAC-SHA256 ключом игровой сессии, который
 *    лаунчер получил от бэкенда и передал через переменную окружения ARBUZIK_GUARD_KEY.
 *    Сервер проверяет подпись у бэкенда и сверяет моды с эталоном из подписанного manifest.json.
 * 2. Закрепляет адрес сервера в списке и скрывает «Прямое подключение» / «Добавить» / «Изменить».
 *
 * ВАЖНО: это не античит. Модифицированный клиент может подделать отчёт, если вытащит ключ сессии.
 * Пароль проверяет AuthMe на сервере; античит и логи там же обязательны.
 */
public final class ArbuzikGuard implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("arbuzik-guard");
    public static final String SERVER_NAME = "Arbuzik Land";
    /** Тестовый лаунчер передаёт адрес своего сервера: тогда список серверов не ограничиваем. */
    private static final String TEST_SERVER = System.getenv("ARBUZIK_SERVER_ADDRESS");
    public static final String SERVER_ADDRESS = TEST_SERVER == null || TEST_SERVER.isBlank() ? "play.arbuzikland.fun" : TEST_SERVER;
    private static final Set<String> HIDDEN_BUTTONS = Set.of("selectServer.direct", "selectServer.add", "selectServer.edit");

    /** Ключ сессии: читаем один раз и убираем ссылку на строку окружения из логов/краш-репортов. */
    private static final byte[] GUARD_KEY = readKey();
    private static final String LAUNCHER_VERSION = envOr("ARBUZIK_LAUNCHER_VERSION", "unknown");
    private static final int MANIFEST_VERSION = parseIntOr(System.getenv("ARBUZIK_MANIFEST_VERSION"), 0);

    /** Хеши модов считаем заранее в фоне, чтобы ответ на challenge был мгновенным. */
    private static CompletableFuture<JsonArray> jarsFuture;

    @Override
    public void onInitializeClient() {
        PayloadTypeRegistry.playS2C().register(GuardPayloads.Challenge.ID, GuardPayloads.Challenge.CODEC);
        PayloadTypeRegistry.playC2S().register(GuardPayloads.Report.ID, GuardPayloads.Report.CODEC);

        jarsFuture = CompletableFuture.supplyAsync(() -> {
            try {
                return ModScanner.jars();
            } catch (Exception e) {
                LOG.error("Не удалось прочитать папку mods", e);
                return new JsonArray();
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(GuardPayloads.Challenge.ID, (payload, context) -> {
            String nonce = payload.nonce();
            if (nonce == null || nonce.isEmpty() || nonce.length() > 128) return;
            try {
                GuardPayloads.Report report = buildReport(context.client(), nonce);
                ClientPlayNetworking.send(report);
            } catch (Exception e) {
                LOG.error("Не удалось сформировать отчёт arbuzik-guard", e);
            }
        });

        ClientLifecycleEvents.CLIENT_STARTED.register(ArbuzikGuard::pinServer);

        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (TEST_SERVER != null || !(screen instanceof MultiplayerScreen)) return;
            for (ClickableWidget b : Screens.getButtons(screen)) {
                if (b.getMessage().getContent() instanceof TranslatableTextContent t && HIDDEN_BUTTONS.contains(t.getKey())) {
                    b.visible = false;
                    b.active = false;
                }
            }
        });

        if (GUARD_KEY.length == 0) {
            LOG.warn("ARBUZIK_GUARD_KEY не задан — игра запущена не из Arbuzik Land Client, на сервере понадобится пароль");
        }
    }

    private static GuardPayloads.Report buildReport(MinecraftClient client, String nonce) throws Exception {
        UUID uuid = client.getSession().getUuidOrNull();
        JsonObject o = new JsonObject();
        o.addProperty("v", 1);
        o.addProperty("nonce", nonce);
        o.addProperty("uuid", uuid == null ? "" : uuid.toString().replace("-", ""));
        o.addProperty("name", client.getSession().getUsername());
        o.addProperty("ts", System.currentTimeMillis());
        o.addProperty("launcher", LAUNCHER_VERSION);
        o.addProperty("manifest", MANIFEST_VERSION);
        o.add("jars", jarsFuture.get());
        o.add("modIds", ModScanner.modIds());
        String json = o.toString();

        String mac = "";
        if (GUARD_KEY.length > 0) {
            Mac h = Mac.getInstance("HmacSHA256");
            h.init(new SecretKeySpec(GUARD_KEY, "HmacSHA256"));
            mac = HexFormat.of().formatHex(h.doFinal(json.getBytes(StandardCharsets.UTF_8)));
        }
        return new GuardPayloads.Report(json, mac);
    }

    /** Добавляет сервер Arbuzik Land в список, если его там нет (и поднимает наверх). */
    private static void pinServer(MinecraftClient client) {
        try {
            ServerList list = new ServerList(client);
            list.loadFile();
            for (int i = 0; i < list.size(); i++) {
                if (SERVER_ADDRESS.equalsIgnoreCase(list.get(i).address)) return;
            }
            list.add(new ServerInfo(SERVER_NAME, SERVER_ADDRESS, ServerInfo.ServerType.OTHER), false);
            list.swapEntries(0, list.size() - 1);
            list.saveFile();
        } catch (Exception e) {
            LOG.warn("Не удалось добавить сервер в список", e);
        }
    }

    private static byte[] readKey() {
        String k = System.getenv("ARBUZIK_GUARD_KEY");
        if (k == null || !k.matches("[0-9a-f]{64}")) return new byte[0];
        return HexFormat.of().parseHex(k);
    }

    private static String envOr(String name, String def) {
        String v = System.getenv(name);
        return v == null || v.isBlank() ? def : v;
    }

    private static int parseIntOr(String s, int def) {
        try {
            return s == null ? def : Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
