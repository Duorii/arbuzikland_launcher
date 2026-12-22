package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:cafe — канал-«метка»: у клиента есть рисунки рыбного кафе (фон и кнопки в arbuzik:fishing).
 * По ней плагин ArbuzikLand_Fishing решает, рисовать доску заказов или показать обычный сундук:
 * у старых версий мода рыбалка уже нарисована, а кафе ещё нет. Данных не несёт.
 */
public record CafeGlyphsPayload() implements CustomPayload {
    public static final Id<CafeGlyphsPayload> ID = new Id<>(Identifier.of("arbuzik", "cafe"));
    public static final PacketCodec<RegistryByteBuf, CafeGlyphsPayload> CODEC = PacketCodec.unit(new CafeGlyphsPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
