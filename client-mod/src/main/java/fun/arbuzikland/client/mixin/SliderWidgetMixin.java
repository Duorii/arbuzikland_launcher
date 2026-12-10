package fun.arbuzikland.client.mixin;

import fun.arbuzikland.client.skin.Skin;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.cursor.StandardCursors;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ползунки — с градиентной заливкой арбуз → фонарь и плавной ручкой. */
@Mixin(SliderWidget.class)
public abstract class SliderWidgetMixin {
    @Shadow
    protected double value;

    @Shadow
    private boolean dragging;

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void arbuzik$render(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        ClickableWidget self = (ClickableWidget) (Object) this;
        Skin.slider(context, self, value, self.getMessage(), self.getAlpha());
        if (self.isHovered()) context.setCursor(dragging ? StandardCursors.RESIZE_EW : StandardCursors.POINTING_HAND);
        ci.cancel();
    }
}
