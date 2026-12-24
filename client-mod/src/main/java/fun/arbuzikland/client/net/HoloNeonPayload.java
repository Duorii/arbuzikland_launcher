package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:holo_neon — канал-«метка»: у клиента есть рамки голограмм (шрифт arbuzik:holo, рисует tools/gen_holo_frames.py).
 * По ней ArbuzikLand_Core решает, кому показывать рамку вокруг топов. Данных не несёт.
 * Прежний канал arbuzik:holo был у рамок первой версии (1.2.52), у них другие размеры и символы.
 */
public record HoloNeonPayload() implements CustomPayload {
    public static final Id<HoloNeonPayload> ID = new Id<>(Identifier.of("arbuzik", "holo_neon"));
    public static final PacketCodec<RegistryByteBuf, HoloNeonPayload> CODEC = PacketCodec.unit(new HoloNeonPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
