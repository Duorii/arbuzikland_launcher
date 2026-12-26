package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:chat_gifts — канал-«метка»: в шрифте чата есть плашка «Ищи подарки на спавне!»
 * (tools/gen_chat_panels.py, панель 4). Без метки ArbuzikLand_Chat 1.5.0 покажет обычный баннер.
 * Данных не несёт.
 */
public record GiftsPanelPayload() implements CustomPayload {
    public static final Id<GiftsPanelPayload> ID = new Id<>(Identifier.of("arbuzik", "chat_gifts"));
    public static final PacketCodec<RegistryByteBuf, GiftsPanelPayload> CODEC = PacketCodec.unit(new GiftsPanelPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
