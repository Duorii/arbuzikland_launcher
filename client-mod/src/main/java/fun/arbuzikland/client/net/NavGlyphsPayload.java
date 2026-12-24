package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:nav — канал-«метка»: у клиента есть карточки нового окна /menu и шрифты подписей
 * arbuzik:menu_label0…3 (плагин ArbuzikLand_Menu 1.2.0 и новее). Без метки плагин откроет обычный сундук.
 * Данных не несёт.
 */
public record NavGlyphsPayload() implements CustomPayload {
    public static final Id<NavGlyphsPayload> ID = new Id<>(Identifier.of("arbuzik", "nav"));
    public static final PacketCodec<RegistryByteBuf, NavGlyphsPayload> CODEC = PacketCodec.unit(new NavGlyphsPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
