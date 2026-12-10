package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** arbuzik:hud_action (клиент → сервер): {"action":"friend_add|friend_accept|friend_deny|friend_remove","name":"Ник"}. */
public record HudActionPayload(String json) implements CustomPayload {
    public static final Id<HudActionPayload> ID = new Id<>(Identifier.of("arbuzik", "hud_action"));
    public static final PacketCodec<RegistryByteBuf, HudActionPayload> CODEC =
            PacketCodec.tuple(PacketCodecs.string(4096), HudActionPayload::json, HudActionPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
