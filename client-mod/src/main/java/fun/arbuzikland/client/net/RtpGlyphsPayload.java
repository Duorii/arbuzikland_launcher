package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:rtp — канал-«метка»: у клиента есть рисунки окна /rtp (шрифт arbuzik:rtp, порталы и кнопки rtp/*).
 * По ней плагин ArbuzikLand_Rtp решает, рисовать порталы или показать обычный сундук. Данных не несёт.
 */
public record RtpGlyphsPayload() implements CustomPayload {
    public static final Id<RtpGlyphsPayload> ID = new Id<>(Identifier.of("arbuzik", "rtp"));
    public static final PacketCodec<RegistryByteBuf, RtpGlyphsPayload> CODEC = PacketCodec.unit(new RtpGlyphsPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
