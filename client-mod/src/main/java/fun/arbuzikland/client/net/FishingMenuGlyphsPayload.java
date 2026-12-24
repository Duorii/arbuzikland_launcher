package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:fishing_menu — канал-«метка»: у клиента есть полупрозрачные окна рыбалки (шрифт arbuzik:fishing, рыба, древо).
 * По ней плагин ArbuzikLand_Fishing решает, рисовать окна или показать обычные сундуки. Данных не несёт.
 */
public record FishingMenuGlyphsPayload() implements CustomPayload {
    public static final Id<FishingMenuGlyphsPayload> ID = new Id<>(Identifier.of("arbuzik", "fishing_menu"));
    public static final PacketCodec<RegistryByteBuf, FishingMenuGlyphsPayload> CODEC = PacketCodec.unit(new FishingMenuGlyphsPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
