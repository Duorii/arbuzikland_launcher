package fun.arbuzikland.client.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.arbuzikland.client.ArbuzikClient;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Кому какая походка, частицы и круг чар положены: из пакета arbuzik:ranks. Решает сервер, мод только рисует. */
public final class RankStyles {
    private RankStyles() {}

    /** Ранг, под который нарисованы походка и частицы за спиной. */
    public enum Gait { NONE, VOIN, RYCAR, KOLDUN, CHARODEY }

    public record Style(Gait gait, Gait trail, boolean circle) {}

    private static final Style PLAIN = new Style(Gait.NONE, Gait.NONE, false);
    private static volatile Map<String, Style> players = Map.of();

    public static Style of(String name) {
        return players.getOrDefault(name, PLAIN);
    }

    public static boolean isEmpty() {
        return players.isEmpty();
    }

    public static void apply(String json) {
        try {
            Map<String, Style> next = new HashMap<>();
            JsonObject list = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("players");
            for (Map.Entry<String, JsonElement> e : list.entrySet()) {
                JsonObject p = e.getValue().getAsJsonObject();
                Set<String> styles = new HashSet<>();
                if (p.has("styles")) for (JsonElement s : p.getAsJsonArray("styles")) styles.add(s.getAsString());
                Gait look = look(p.has("rank") ? p.get("rank").getAsString() : "", styles);
                next.put(e.getKey(), new Style(styles.contains("walk") ? look : Gait.NONE,
                        styles.contains("trail") ? look : Gait.NONE, styles.contains("circle")));
            }
            players = Map.copyOf(next);
        } catch (RuntimeException e) {
            ArbuzikClient.LOG.warn("Не разобрал пакет arbuzik:ranks", e);
        }
    }

    /** Вид по рангу; у персонала без купленного ранга — по старшему из выданных прав. */
    private static Gait look(String rank, Set<String> styles) {
        return switch (rank) {
            case "voin" -> Gait.VOIN;
            case "rycar" -> Gait.RYCAR;
            case "koldun" -> Gait.KOLDUN;
            case "charodey" -> Gait.CHARODEY;
            default -> styles.contains("circle") ? Gait.CHARODEY : styles.contains("animated") ? Gait.KOLDUN
                    : styles.contains("trail") ? Gait.RYCAR : Gait.VOIN;
        };
    }

    public static void onDisconnect() {
        players = Map.of();
    }
}
