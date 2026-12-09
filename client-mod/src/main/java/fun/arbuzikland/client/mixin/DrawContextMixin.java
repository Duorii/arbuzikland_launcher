package fun.arbuzikland.client.mixin;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.util.Colors;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Подписи окон («Создание», «Печь», «Инвентарь») были тёмно-серыми под светлый фон — делаем светлыми. */
@Mixin(DrawContext.class)
public abstract class DrawContextMixin {
    @ModifyVariable(method = "drawText(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/text/OrderedText;IIIZ)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int arbuzik$lightLabels(int color) {
        if (color == Colors.DARK_GRAY && MinecraftClient.getInstance().currentScreen instanceof HandledScreen<?>) {
            return 0xFFE9DCEF;
        }
        return color;
    }
}
