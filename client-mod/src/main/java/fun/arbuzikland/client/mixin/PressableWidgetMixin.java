package fun.arbuzikland.client.mixin;

import fun.arbuzikland.client.skin.Skin;
import net.minecraft.client.font.DrawnTextConsumer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.PressableWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Все ванильные кнопки — арбузные: свой фон и подпись шрифтом сайта. */
@Mixin(PressableWidget.class)
public abstract class PressableWidgetMixin {
    @Inject(method = "drawButton", at = @At("HEAD"), cancellable = true)
    private void arbuzik$drawButton(DrawContext context, CallbackInfo ci) {
        ClickableWidget self = (ClickableWidget) (Object) this;
        Skin.button(context, self, self.getAlpha());
        ci.cancel();
    }

    @Inject(method = "drawLabel", at = @At("HEAD"), cancellable = true)
    private void arbuzik$drawLabel(DrawnTextConsumer drawer, CallbackInfo ci) {
        ClickableWidget self = (ClickableWidget) (Object) this;
        if (Skin.pendingLabel == self && Skin.pendingCtx != null) {
            Skin.label(Skin.pendingCtx, self, self.getMessage(), self.getAlpha());
            Skin.pendingLabel = null;
            Skin.pendingCtx = null;
            ci.cancel();
        }
    }
}
