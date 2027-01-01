package fun.arbuzikland.client.mixin;

import fun.arbuzikland.client.render.FriendArmor;
import fun.arbuzikland.client.render.RankGait;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.PlayerLikeEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Перед отрисовкой игрока помечает друзей (см. FriendArmor) и считает походку ранга (см. RankGait). */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererMixin {
    @Inject(method = "updateRenderState(Lnet/minecraft/entity/PlayerLikeEntity;Lnet/minecraft/client/render/entity/state/PlayerEntityRenderState;F)V",
            at = @At("TAIL"))
    private void arbuzik$markPlayer(PlayerLikeEntity player, PlayerEntityRenderState state, float tickProgress, CallbackInfo ci) {
        state.setData(FriendArmor.FRIEND, FriendArmor.lit(player));
        state.setData(RankGait.POSE, RankGait.pose(player, state));
    }
}
