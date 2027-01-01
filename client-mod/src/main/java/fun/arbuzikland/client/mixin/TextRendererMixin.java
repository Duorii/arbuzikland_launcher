package fun.arbuzikland.client.mixin;

import fun.arbuzikland.client.render.RankBadgeAnim;
import net.minecraft.client.font.BakedGlyph;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Вместо неподвижной плашки Колдуна и Чародея рисует её текущий кадр (см. RankBadgeAnim). */
@Mixin(TextRenderer.class)
public abstract class TextRendererMixin {
    @Shadow
    abstract BakedGlyph getGlyph(int codePoint, Style style);

    @Inject(method = "getGlyph", at = @At("HEAD"), cancellable = true)
    private void arbuzik$rankBadge(int codePoint, Style style, CallbackInfoReturnable<BakedGlyph> cir) {
        int frame = RankBadgeAnim.glyph(codePoint, style);
        if (frame != 0) cir.setReturnValue(getGlyph(frame, RankBadgeAnim.STYLE));
    }
}
