package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:pvp (сервер → клиент): JSON режима боя от плагина ArbuzikLand_PvP —
 * {"combat": мс до конца, "total": мс всего, "opponent": "Ник"}; {"combat": 0} — бой окончен.
 */
public record PvpPayload(String json) implements CustomPayload {
    public static final Id<PvpPayload> ID = new Id<>(Identifier.of("arbuzik", "pvp"));
    public static final PacketCodec<RegistryByteBuf, PvpPayload> CODEC =
            PacketCodec.tuple(PacketCodecs.string(4_096), PvpPayload::json, PvpPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
