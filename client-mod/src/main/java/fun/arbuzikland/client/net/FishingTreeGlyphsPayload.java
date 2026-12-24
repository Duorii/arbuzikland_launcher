package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:fishing_tree — канал-«метка»: у клиента есть рисунки древа навыков (фон, побеги и значки в arbuzik:fishing).
 * По ней плагин ArbuzikLand_Fishing решает, рисовать древо или показать обычный сундук. Данных не несёт.
 */
public record FishingTreeGlyphsPayload() implements CustomPayload {
    public static final Id<FishingTreeGlyphsPayload> ID = new Id<>(Identifier.of("arbuzik", "fishing_tree"));
    public static final PacketCodec<RegistryByteBuf, FishingTreeGlyphsPayload> CODEC = PacketCodec.unit(new FishingTreeGlyphsPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
