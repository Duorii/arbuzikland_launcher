package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:cafe_state (сервер → клиент): JSON рыбного кафе от плагина ArbuzikLand_Fishing — заказы, прогресс,
 * рыба с собой. С полем "open" открывает окно, {"close": true} закрывает. Разбор: data.CafeState.
 */
public record CafeStatePayload(String json) implements CustomPayload {
    public static final Id<CafeStatePayload> ID = new Id<>(Identifier.of("arbuzik", "cafe_state"));
    public static final PacketCodec<RegistryByteBuf, CafeStatePayload> CODEC =
            PacketCodec.tuple(PacketCodecs.string(32_767), CafeStatePayload::json, CafeStatePayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
