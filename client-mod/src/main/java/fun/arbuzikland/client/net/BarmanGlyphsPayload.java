package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:barman — канал-«метка»: у клиента есть рисунки стойки бармена (шрифт arbuzik:barman, струи и кнопки barman/*).
 * По ней плагин ArbuzikLand_Barman решает, рисовать стойку или показать обычный сундук. Данных не несёт.
 */
public record BarmanGlyphsPayload() implements CustomPayload {
    public static final Id<BarmanGlyphsPayload> ID = new Id<>(Identifier.of("arbuzik", "barman"));
    public static final PacketCodec<RegistryByteBuf, BarmanGlyphsPayload> CODEC = PacketCodec.unit(new BarmanGlyphsPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
