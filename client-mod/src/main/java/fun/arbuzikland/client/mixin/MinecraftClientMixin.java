package fun.arbuzikland.client.mixin;

import fun.arbuzikland.client.screen.PauseScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Подменяем ванильное меню паузы на арбузное (F3+Esc «пауза без меню» остаётся ванильной). */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen arbuzik$replacePauseMenu(Screen screen) {
        if (screen != null && screen.getClass() == GameMenuScreen.class && ((GameMenuScreen) screen).shouldShowMenu()) {
            return new PauseScreen();
        }
        return screen;
    }
}
