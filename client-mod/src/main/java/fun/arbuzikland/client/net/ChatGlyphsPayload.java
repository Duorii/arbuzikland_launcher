package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:chat — канал-«метка». Мод регистрирует его, и Fabric сообщает серверу (minecraft:register),
 * что у клиента есть шрифт arbuzik-client:chat (иконки чата и баннеры уведомлений). Плагин
 * ArbuzikLand_Chat по этой метке решает: слать картинки или простой текст. Данных не несёт.
 */
public record ChatGlyphsPayload() implements CustomPayload {
    public static final Id<ChatGlyphsPayload> ID = new Id<>(Identifier.of("arbuzik", "chat"));
    public static final PacketCodec<RegistryByteBuf, ChatGlyphsPayload> CODEC = PacketCodec.unit(new ChatGlyphsPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
