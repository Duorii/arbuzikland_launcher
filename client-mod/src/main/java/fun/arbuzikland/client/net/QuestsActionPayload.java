package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** arbuzik:quests_action (клиент → сервер): {"action":"claim|deliver|bonus|close","key":ключ задания}. */
public record QuestsActionPayload(String json) implements CustomPayload {
    public static final Id<QuestsActionPayload> ID = new Id<>(Identifier.of("arbuzik", "quests_action"));
    public static final PacketCodec<RegistryByteBuf, QuestsActionPayload> CODEC =
            PacketCodec.tuple(PacketCodecs.string(512), QuestsActionPayload::json, QuestsActionPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
