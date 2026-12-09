package fun.arbuzikland.client.mixin;

import fun.arbuzikland.client.data.SessionStats;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.StatisticsS2CPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Статистика пришла — обновляем «за эту сессию». */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
    @Inject(method = "onStatistics", at = @At("TAIL"))
    private void arbuzik$onStatistics(StatisticsS2CPacket packet, CallbackInfo ci) {
        SessionStats.onStatsReceived();
    }
}
