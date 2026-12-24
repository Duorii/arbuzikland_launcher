package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:quests_state (сервер → клиент): JSON окна заданий от плагина ArbuzikLand_Quests. С полем "open" открывает
 * окно, {"close": true} закрывает. Разбор: data.QuestsState.
 */
public record QuestsStatePayload(String json) implements CustomPayload {
    public static final Id<QuestsStatePayload> ID = new Id<>(Identifier.of("arbuzik", "quests_state"));
    public static final PacketCodec<RegistryByteBuf, QuestsStatePayload> CODEC =
            PacketCodec.tuple(PacketCodecs.string(32_767), QuestsStatePayload::json, QuestsStatePayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
