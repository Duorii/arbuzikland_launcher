package fun.arbuzikland.client.mixin;

import fun.arbuzikland.client.screen.PauseScreen;
import fun.arbuzikland.client.screen.ServerScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Подменяем ванильное меню паузы на арбузное (F3+Esc «пауза без меню» остаётся ванильной),
 * а в игре из нашего лаунчера — главное меню и экран отключения на {@link ServerScreen}.
 */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Shadow
    public ClientWorld world;
    @Shadow
    private boolean disconnecting;

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen arbuzik$replaceScreens(Screen screen) {
        if (screen != null && screen.getClass() == GameMenuScreen.class && ((GameMenuScreen) screen).shouldShowMenu()) {
            return new PauseScreen();
        }
        // null без мира игра сама превращает в главное меню
        boolean toTitle = screen == null && world == null && !disconnecting;
        return ServerScreen.replace(screen, toTitle);
    }
}
