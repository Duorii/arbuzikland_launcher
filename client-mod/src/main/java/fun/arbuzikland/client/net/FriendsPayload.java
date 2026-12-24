package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:friends (сервер → клиент): {"open":true} — открыть окно друзей, {"note":"Текст"} — ответ на нажатие в нём.
 * По этому каналу плагин ArbuzikLand_Hud понимает, что окно в моде есть; сами списки приходят в arbuzik:hud.
 */
public record FriendsPayload(String json) implements CustomPayload {
    public static final Id<FriendsPayload> ID = new Id<>(Identifier.of("arbuzik", "friends"));
    public static final PacketCodec<RegistryByteBuf, FriendsPayload> CODEC =
            PacketCodec.tuple(PacketCodecs.string(4096), FriendsPayload::json, FriendsPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
