package fun.arbuzikland.client.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Задания, как их прислал сервер (arbuzik:quests_state).
 *
 * @param near игрок стоит у Деда и может отдать предметы
 * @param npc  id Деда в мире или -1, если окно открыли командой
 */
public record QuestsState(boolean near, int npc, long coins, long slices, long bonusCoins, Progress bonus, List<Quest> quests) {

    /** Порядок как у плагина: он присылает номер. */
    public enum Progress { ACTIVE, DONE, CLAIMED }

    /**
     * @param icon    item:…, entity:… или fish:…
     * @param carried сколько нужных предметов с собой; -1 — задание не про «принеси»
     * @param until   до какого дня идёт праздничное задание; пусто — без срока
     */
    public record Quest(String key, String kind, String name, String text, String scene, String icon, int amount, int done,
                        Progress state, long coins, long slices, int carried, String until) {}

    public List<Quest> of(String kind) {
        return quests.stream().filter(q -> q.kind().equals(kind)).toList();
    }

    /** Сколько наград можно забрать на вкладке. */
    public int waiting(String kind) {
        int n = kind.equals("daily") && bonus == Progress.DONE ? 1 : 0;
        for (Quest q : of(kind)) n += q.state() == Progress.DONE ? 1 : 0;
        return n;
    }

    public static QuestsState parse(JsonObject o) {
        List<Quest> quests = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("quests")) {
            JsonObject q = e.getAsJsonObject();
            quests.add(new Quest(str(q, "key"), str(q, "kind"), str(q, "name"), str(q, "text"), str(q, "scene"), str(q, "icon"),
                    Math.max(1, q.get("amount").getAsInt()), q.get("done").getAsInt(), progress(q), q.get("coins").getAsLong(),
                    q.get("slices").getAsLong(), q.has("carried") ? q.get("carried").getAsInt() : -1,
                    q.has("until") ? str(q, "until") : ""));
        }
        JsonObject bonus = o.getAsJsonObject("bonus");
        return new QuestsState(o.get("near").getAsBoolean(), o.has("npc") ? o.get("npc").getAsInt() : -1,
                o.get("coins").getAsLong(), o.get("slices").getAsLong(), bonus.get("coins").getAsLong(), progress(bonus), List.copyOf(quests));
    }

    private static Progress progress(JsonObject o) {
        return Progress.values()[o.get("state").getAsInt()];
    }

    private static String str(JsonObject o, String key) {
        return o.get(key).getAsString();
    }
}
