package fun.arbuzikland.client.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.arbuzikland.client.ArbuzikClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Данные HUD и меню TAB из пакета arbuzik:hud (плагин ArbuzikLand_Hud).
 * Пока сервер ничего не прислал — плашки монет/ломтиков не показываем, карточки TAB честно пустые.
 * Монеты, ломтики, ранги и подписки — только отображение, на игру не влияют.
 */
public final class HudState {
    private HudState() {}

    public record Danger(String name, int kills) {}
    public record Friend(String name, boolean online, String rank, int rankColor) {}
    public record PlayerInfo(String rank, int rankColor, int order, boolean friend, boolean requested, String rankIcon) {}

    public static volatile boolean received = false;
    public static volatile Long coins = null, slices = null;
    public static volatile int todayKills, todayDeaths, seasonKills, seasonDeaths;
    public static volatile long todayResetAt = 0;
    public static volatile double tps = -1;
    public static volatile int maxPlayers = 0;
    public static volatile List<Danger> dangerous = List.of();
    public static volatile List<Friend> friends = List.of();
    public static volatile List<String> friendRequests = List.of();
    public static volatile Map<String, PlayerInfo> players = Map.of();

    public static void apply(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            received = true;
            if (o.has("coins")) coins = num(o.get("coins"));
            if (o.has("slices")) slices = num(o.get("slices"));
            if (o.has("today") && o.get("today").isJsonObject()) {
                JsonObject t = o.getAsJsonObject("today");
                todayKills = i(t, "kills");
                todayDeaths = i(t, "deaths");
            }
            if (o.has("season") && o.get("season").isJsonObject()) {
                JsonObject t = o.getAsJsonObject("season");
                seasonKills = i(t, "kills");
                seasonDeaths = i(t, "deaths");
            }
            if (o.has("tps") && !o.get("tps").isJsonNull()) tps = o.get("tps").getAsDouble();
            if (o.has("maxPlayers") && !o.get("maxPlayers").isJsonNull()) maxPlayers = o.get("maxPlayers").getAsInt();
            if (o.has("todayResetAt")) todayResetAt = o.get("todayResetAt").getAsLong();
            if (o.has("dangerous") && o.get("dangerous").isJsonArray()) {
                List<Danger> l = new ArrayList<>();
                for (JsonElement e : o.getAsJsonArray("dangerous")) {
                    JsonObject d = e.getAsJsonObject();
                    l.add(new Danger(s(d, "name", "?"), i(d, "kills")));
                }
                dangerous = List.copyOf(l);
            }
            if (o.has("friends") && o.get("friends").isJsonArray()) {
                List<Friend> l = new ArrayList<>();
                for (JsonElement e : o.getAsJsonArray("friends")) {
                    JsonObject d = e.getAsJsonObject();
                    l.add(new Friend(s(d, "name", "?"), d.has("online") && d.get("online").getAsBoolean(),
                            s(d, "rank", null), color(s(d, "rankColor", null), 0xFF7BD389)));
                }
                friends = List.copyOf(l);
            }
            if (o.has("friendRequests") && o.get("friendRequests").isJsonArray()) {
                List<String> l = new ArrayList<>();
                for (JsonElement e : o.getAsJsonArray("friendRequests")) l.add(e.getAsString());
                friendRequests = List.copyOf(l);
            }
            if (o.has("players") && o.get("players").isJsonObject()) {
                Map<String, PlayerInfo> m = new HashMap<>();
                for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("players").entrySet()) {
                    JsonObject p = e.getValue().getAsJsonObject();
                    m.put(e.getKey().toLowerCase(), new PlayerInfo(s(p, "rank", null), color(s(p, "rankColor", null), 0xFF7BD389),
                            i(p, "order"), p.has("friend") && p.get("friend").getAsBoolean(),
                            p.has("requested") && p.get("requested").getAsBoolean(), s(p, "rankIcon", null)));
                }
                players = Map.copyOf(m);
            }
            // общие поля с меню паузы (ранг, подписка, вайп, сезон)
            JsonObject menu = new JsonObject();
            for (String k : new String[]{"rank", "rankColor", "rankIcon", "subscription", "subscriptionColor", "wipeAt"}) {
                if (o.has(k)) menu.add(k, o.get(k));
            }
            if (o.has("season_no")) menu.add("season", o.get("season_no"));
            if (menu.size() > 0) ServerState.applyServerJson(menu.toString());
        } catch (Exception e) {
            ArbuzikClient.LOG.warn("Не разобрал arbuzik:hud: {}", e.toString());
        }
    }

    public static PlayerInfo player(String name) {
        return name == null ? null : players.get(name.toLowerCase());
    }

    public static void onDisconnect() {
        received = false;
        coins = null;
        slices = null;
        todayKills = todayDeaths = seasonKills = seasonDeaths = 0;
        todayResetAt = 0;
        tps = -1;
        maxPlayers = 0;
        dangerous = List.of();
        friends = List.of();
        friendRequests = List.of();
        players = Map.of();
    }

    private static Long num(JsonElement e) {
        return e == null || e.isJsonNull() ? null : e.getAsLong();
    }

    private static int i(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsInt() : 0;
    }

    private static String s(JsonObject o, String k, String def) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : def;
    }

    static int color(String hex, int def) {
        if (hex == null) return def;
        try {
            String h = hex.startsWith("#") ? hex.substring(1) : hex;
            return 0xFF000000 | (int) Long.parseLong(h, 16);
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
