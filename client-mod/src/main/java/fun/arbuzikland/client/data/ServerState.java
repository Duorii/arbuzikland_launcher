package fun.arbuzikland.client.data;

import fun.arbuzikland.client.ui.Ui;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.arbuzikland.client.ArbuzikClient;
import net.minecraft.util.Util;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Данные сервера для меню: вайп, сезон, задания дня, награда.
 *
 * Источники (что пришло последним, то и показываем):
 *  1. Публичный API бэкенда: GET https://api.arbuzikland.fun/api/wipe — дата вайпа и голосования.
 *     Запрос в фоне (HttpClient, не главный поток), не чаще раза в 5 минут.
 *  2. Пакет сервера arbuzik:menu_state (JSON, см. docs/client-mod.md) — когда появится плагин.
 *     Он может прислать всё, включая задания и награды.
 * Пока данных нет, карточки показывают честное «скоро» вместо выдуманных цифр.
 */
public final class ServerState {
    private ServerState() {}

    public static final String API = "https://api.arbuzikland.fun/api";

    public record Quest(String title, int progress, int goal, String icon) {}

    public record Reward(String title, long readyAt, String icon) {}

    public static volatile long wipeAt = 0;          // epoch ms, 0 — неизвестно
    public static volatile long seasonStartAt = 0;
    public static volatile boolean voteOpen = false;
    public static volatile long voteOpensAt = 0;
    public static volatile int season = 0;
    public static volatile List<Quest> quests = null; // null — сервер не прислал (плагина ещё нет)
    public static volatile Reward reward = null;
    public static volatile boolean fromServer = false;
    /** Косметика: ранг (по игровым заслугам) и подписка. На игру не влияют. */
    public static volatile String rank = "Игрок";
    public static volatile int rankColor = 0xFF7BD389;
    /** Значок ранга или роли (sword, moder…): картинка arbuzik:textures/item/ranks/emblem_<имя>.png. */
    public static volatile String rankIcon = null;
    public static volatile String subscription = null; // null — подписки нет, плашку не рисуем
    public static volatile int subscriptionColor = 0xFFFFB347;

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private static volatile long lastFetch = 0;

    /** Подтянуть дату вайпа из API (в фоне). */
    public static void refreshAsync() {
        long now = System.currentTimeMillis();
        if (now - lastFetch < 5 * 60_000) return;
        lastFetch = now;
        HttpRequest req = HttpRequest.newBuilder(URI.create(API + "/wipe"))
                .timeout(Duration.ofSeconds(8))
                .header("User-Agent", "ArbuzikLandClient-mod/" + ArbuzikClient.VERSION)
                .GET().build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).whenCompleteAsync((resp, err) -> {
            if (err != null || resp == null || resp.statusCode() != 200) {
                ArbuzikClient.LOG.debug("API вайпа недоступно: {}", err != null ? err.toString() : resp == null ? "-" : resp.statusCode());
                return;
            }
            try {
                JsonObject w = JsonParser.parseString(resp.body()).getAsJsonObject().getAsJsonObject("wipe");
                if (fromServer && wipeAt > 0) return; // данные сервера главнее
                wipeAt = iso(w, "nextWipeAt");
                seasonStartAt = iso(w, "seasonStartAt");
                voteOpensAt = iso(w, "votingOpensAt");
                voteOpen = w.has("votingOpen") && w.get("votingOpen").getAsBoolean();
            } catch (Exception e) {
                ArbuzikClient.LOG.debug("Не разобрал ответ API вайпа", e);
            }
        }, Util.getIoWorkerExecutor());
    }

    private static long iso(JsonObject o, String key) {
        JsonElement e = o.get(key);
        if (e == null || e.isJsonNull()) return 0;
        return Instant.parse(e.getAsString()).toEpochMilli();
    }

    /** Пакет arbuzik:menu_state от серверного плагина. */
    public static void applyServerJson(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            fromServer = true;
            if (o.has("season")) season = o.get("season").getAsInt();
            if (o.has("rank")) rank = str(o, "rank", "Игрок");
            if (o.has("rankColor")) rankColor = color(str(o, "rankColor", null), rankColor);
            if (o.has("rankIcon")) rankIcon = Ui.rankIconName(str(o, "rankIcon", null));
            if (o.has("subscription")) {
                String sub = str(o, "subscription", null);
                subscription = sub == null || sub.isBlank() ? null : sub;
            }
            if (o.has("subscriptionColor")) subscriptionColor = color(str(o, "subscriptionColor", null), subscriptionColor);
            if (o.has("wipeAt")) wipeAt = o.get("wipeAt").getAsLong();
            if (o.has("seasonStartAt")) seasonStartAt = o.get("seasonStartAt").getAsLong();
            if (o.has("voteOpen")) voteOpen = o.get("voteOpen").getAsBoolean();
            if (o.has("voteOpensAt")) voteOpensAt = o.get("voteOpensAt").getAsLong();
            if (o.has("quests")) {
                List<Quest> list = new ArrayList<>();
                JsonArray arr = o.getAsJsonArray("quests");
                for (int i = 0; i < arr.size() && i < 3; i++) {
                    JsonObject q = arr.get(i).getAsJsonObject();
                    list.add(new Quest(str(q, "title", "Задание"), q.has("progress") ? q.get("progress").getAsInt() : 0,
                            Math.max(1, q.has("goal") ? q.get("goal").getAsInt() : 1), str(q, "icon", "minecraft:melon_slice")));
                }
                quests = list;
            }
            if (o.has("reward") && o.get("reward").isJsonObject()) {
                JsonObject r = o.getAsJsonObject("reward");
                reward = new Reward(str(r, "title", "Награда"), r.has("readyAt") ? r.get("readyAt").getAsLong() : 0, str(r, "icon", "minecraft:emerald"));
            } else if (o.has("reward")) {
                reward = null;
            }
        } catch (Exception e) {
            ArbuzikClient.LOG.warn("Сервер прислал непонятный arbuzik:menu_state", e);
        }
    }

    private static String str(JsonObject o, String k, String def) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : def;
    }

    /** При выходе с сервера — забыть данные сервера (API-данные остаются). */
    private static int color(String hex, int def) {
        if (hex == null) return def;
        try {
            String h = hex.startsWith("#") ? hex.substring(1) : hex;
            return 0xFF000000 | (int) Long.parseLong(h, 16);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static void onDisconnect() {
        fromServer = false;
        quests = null;
        reward = null;
        season = 0;
        rank = "Игрок";
        rankColor = 0xFF7BD389;
        rankIcon = null;
        subscription = null;
    }
}
