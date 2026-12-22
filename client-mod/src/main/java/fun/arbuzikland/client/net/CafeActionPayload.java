package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** arbuzik:cafe_action (клиент → сервер): {"action":"deliver|all|close","batch":номер доски,"order":номер заказа}. */
public record CafeActionPayload(String json) implements CustomPayload {
    public static final Id<CafeActionPayload> ID = new Id<>(Identifier.of("arbuzik", "cafe_action"));
    public static final PacketCodec<RegistryByteBuf, CafeActionPayload> CODEC =
            PacketCodec.tuple(PacketCodecs.string(512), CafeActionPayload::json, CafeActionPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
