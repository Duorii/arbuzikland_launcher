package fun.arbuzikland.client.net;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * arbuzik:restart (сервер → клиент): JSON о плановой перезагрузке — тост в правом верхнем углу.
 * Шлёт плагин ArbuzikLand_Restart, формат — docs/client-mod.md.
 */
public record RestartPayload(String json) implements CustomPayload {
    public static final Id<RestartPayload> ID = new Id<>(Identifier.of("arbuzik", "restart"));
    public static final PacketCodec<RegistryByteBuf, RestartPayload> CODEC =
            PacketCodec.tuple(PacketCodecs.string(8_192), RestartPayload::json, RestartPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
