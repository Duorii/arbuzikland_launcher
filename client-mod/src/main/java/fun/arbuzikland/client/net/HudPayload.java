package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:hud (сервер → клиент): JSON для HUD и меню TAB (монеты, ломтики, ранги, убийства, друзья).
 * Шлёт плагин ArbuzikLand_Hud, формат — docs/client-mod.md.
 */
public record HudPayload(String json) implements CustomPayload {
    public static final Id<HudPayload> ID = new Id<>(Identifier.of("arbuzik", "hud"));
    public static final PacketCodec<RegistryByteBuf, HudPayload> CODEC =
            PacketCodec.tuple(PacketCodecs.string(262_144), HudPayload::json, HudPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
