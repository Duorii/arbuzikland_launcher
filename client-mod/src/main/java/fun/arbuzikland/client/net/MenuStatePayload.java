package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:menu_state (сервер → клиент): строка JSON (VarInt длина + UTF-8), формат — docs/client-mod.md.
 * Серверный плагин шлёт его при входе и при изменениях (задания, награда, вайп).
 */
public record MenuStatePayload(String json) implements CustomPayload {
    public static final Id<MenuStatePayload> ID = new Id<>(Identifier.of("arbuzik", "menu_state"));
    public static final PacketCodec<RegistryByteBuf, MenuStatePayload> CODEC =
            PacketCodec.tuple(PacketCodecs.string(32_768), MenuStatePayload::json, MenuStatePayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
