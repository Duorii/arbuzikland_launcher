package fun.arbuzikland.client.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * Доска заказов кафе, как её прислал сервер (arbuzik:cafe_state).
 *
 * @param deliver можно ли сдавать (игрок стоит у повара)
 * @param chef    id повара в мире или -1, если смотрят командой
 * @param fresh   сколько часов рыба считается свежей; 0 — всегда
 */
public record CafeState(long batch, boolean deliver, long coins, int fresh, int chef, List<Order> orders, List<Bag> bag) {

    /** need — сколько рыб нужно принести сейчас, fits — сколько подходит с собой, take и pay — сколько возьмут и за сколько. */
    public record Order(Identifier fish, String name, String rarity, String rarityTitle, Identifier water, String waterTitle,
                        String weight, String when, long from, long to, String premium,
                        int max, int done, int need, int fits, int take, long pay) {
        public boolean closed() {
            return done >= max;
        }

        public boolean ready() {
            return !closed() && fits >= need;
        }
    }

    /** Одинаковая рыба с собой: order — номер заказа, why — почему не подходит (пусто — подходит). */
    public record Bag(Identifier fish, int count, int order, String why) {}

    public static CafeState parse(JsonObject o) {
        List<Order> orders = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("orders")) {
            JsonObject r = e.getAsJsonObject();
            orders.add(new Order(fish(str(r, "fish")), str(r, "name"), str(r, "rarity"), str(r, "rarityTitle"),
                    texture("ui/water_" + str(r, "water")), str(r, "waterTitle"), str(r, "weight"), str(r, "when"),
                    r.get("from").getAsLong(), r.get("to").getAsLong(), str(r, "premium"),
                    r.get("max").getAsInt(), r.get("done").getAsInt(), r.get("need").getAsInt(),
                    r.get("fits").getAsInt(), r.get("take").getAsInt(), r.get("pay").getAsLong()));
        }
        List<Bag> bag = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("bag")) {
            JsonObject b = e.getAsJsonObject();
            bag.add(new Bag(fish(str(b, "fish")), b.get("n").getAsInt(), b.get("order").getAsInt(), str(b, "why")));
        }
        return new CafeState(o.get("batch").getAsLong(), o.get("deliver").getAsBoolean(), o.get("coins").getAsLong(),
                o.get("fresh").getAsInt(), o.has("chef") ? o.get("chef").getAsInt() : -1, List.copyOf(orders), List.copyOf(bag));
    }

    private static Identifier fish(String id) {
        return texture("fish/" + id);
    }

    private static Identifier texture(String path) {
        return Identifier.of("arbuzik", "textures/item/fishing/" + path + ".png");
    }

    private static String str(JsonObject o, String key) {
        return o.get(key).getAsString();
    }
}
