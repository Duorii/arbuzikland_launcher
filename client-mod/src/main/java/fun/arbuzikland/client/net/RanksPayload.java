package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:ranks (сервер → клиент): ранги и «стили» всех, кто в игре, от плагина ArbuzikLand_Ranks.
 * {"v":1,"players":{"Ник":{"rank":"charodey","styles":["walk","circle"],…}}} — каждый раз полный список.
 */
public record RanksPayload(String json) implements CustomPayload {
    public static final Id<RanksPayload> ID = new Id<>(Identifier.of("arbuzik", "ranks"));
    public static final PacketCodec<RegistryByteBuf, RanksPayload> CODEC =
            PacketCodec.tuple(PacketCodecs.string(262_144), RanksPayload::json, RanksPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
