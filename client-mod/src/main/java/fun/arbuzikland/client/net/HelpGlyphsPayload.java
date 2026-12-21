package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:help — канал-«метка»: у клиента есть рисунки и шрифты строчек для окон /help и /recept
 * (arbuzik:menu, arbuzik:menu_line0…9). По ней плагин ArbuzikLand_Menu решает, рисовать окно или
 * показать обычный сундук. Нужна отдельная от других каналов: у старых версий мода этих рисунков нет.
 * Данных не несёт.
 */
public record HelpGlyphsPayload() implements CustomPayload {
    public static final Id<HelpGlyphsPayload> ID = new Id<>(Identifier.of("arbuzik", "help"));
    public static final PacketCodec<RegistryByteBuf, HelpGlyphsPayload> CODEC = PacketCodec.unit(new HelpGlyphsPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
