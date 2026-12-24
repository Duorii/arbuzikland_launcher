package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:holo — канал-«метка»: у клиента есть рамки голограмм (шрифт arbuzik:holo, рисует tools/gen_holo_frames.py).
 * По ней ArbuzikLand_Core решает, кому показывать рамку вокруг топов. Данных не несёт.
 */
public record HoloGlyphsPayload() implements CustomPayload {
    public static final Id<HoloGlyphsPayload> ID = new Id<>(Identifier.of("arbuzik", "holo"));
    public static final PacketCodec<RegistryByteBuf, HoloGlyphsPayload> CODEC = PacketCodec.unit(new HoloGlyphsPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
