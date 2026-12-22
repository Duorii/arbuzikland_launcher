package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:music — канал-«метка»: у клиента есть рисунки студии пластинок (шрифт arbuzik:music и кнопки music/*).
 * По ней плагин ArbuzikLand_Music решает, рисовать окно /music или показать обычный сундук. Данных не несёт.
 */
public record MusicGlyphsPayload() implements CustomPayload {
    public static final Id<MusicGlyphsPayload> ID = new Id<>(Identifier.of("arbuzik", "music"));
    public static final PacketCodec<RegistryByteBuf, MusicGlyphsPayload> CODEC = PacketCodec.unit(new MusicGlyphsPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
