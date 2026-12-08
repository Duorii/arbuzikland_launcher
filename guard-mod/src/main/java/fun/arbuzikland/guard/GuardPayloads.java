package fun.arbuzikland.guard;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Пакеты plugin channel. Формат на проводе (его же читает/пишет серверный плагин):
 *   строка = VarInt длина в байтах + UTF-8.
 *   arbuzik:guard_challenge (сервер → клиент): nonce
 *   arbuzik:guard_report    (клиент → сервер): payload(JSON), mac(hex HMAC-SHA256)
 */
public final class GuardPayloads {
    private GuardPayloads() {}

    public record Challenge(String nonce) implements CustomPayload {
        public static final Id<Challenge> ID = new Id<>(Identifier.of("arbuzik", "guard_challenge"));
        public static final PacketCodec<RegistryByteBuf, Challenge> CODEC =
                PacketCodec.tuple(PacketCodecs.string(256), Challenge::nonce, Challenge::new);

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public record Report(String payload, String mac) implements CustomPayload {
        public static final Id<Report> ID = new Id<>(Identifier.of("arbuzik", "guard_report"));
        public static final PacketCodec<RegistryByteBuf, Report> CODEC =
                PacketCodec.tuple(PacketCodecs.string(200_000), Report::payload, PacketCodecs.string(128), Report::mac, Report::new);

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }
}
