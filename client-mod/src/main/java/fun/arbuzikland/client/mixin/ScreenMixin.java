package fun.arbuzikland.client.mixin;

import fun.arbuzikland.client.skin.Backdrop;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Затемнение под меню и окнами — наш фон вместо серой текстуры/градиента. */
@Mixin(Screen.class)
public abstract class ScreenMixin {
    @Shadow
    public int width;
    @Shadow
    public int height;

    @Inject(method = "renderDarkening(Lnet/minecraft/client/gui/DrawContext;)V", at = @At("HEAD"), cancellable = true)
    private void arbuzik$darkening(DrawContext context, CallbackInfo ci) {
        Backdrop.draw(context, width, height, 1f);
        ci.cancel();
    }

    @Inject(method = "renderInGameBackground", at = @At("HEAD"), cancellable = true)
    private void arbuzik$inGameBackground(DrawContext context, CallbackInfo ci) {
        Backdrop.draw(context, width, height, 0.85f);
        ci.cancel();
    }
}
