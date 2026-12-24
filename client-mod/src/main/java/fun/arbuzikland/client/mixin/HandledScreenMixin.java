package fun.arbuzikland.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.GlassWindow;
import fun.arbuzikland.client.ui.Ui;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Окна с ячейками (инвентарь, верстак, печь, наковальня, чары, камнерез, сундуки…):
 * мягкая тень и тёплое свечение под окном, сверху — арбузная полоска.
 * Полупрозрачные окна ({@link GlassWindow}) рисуют себя сами: под ними только слегка темнеет мир.
 * Сами окна перекрашены текстурами (assets/minecraft/textures/gui, tools/recolor_gui.py).
 */
@Mixin(HandledScreen.class)
public abstract class HandledScreenMixin {
    /** Цвет окна — тот же, в который перекрашен ванильный фон 198 (tools/recolor_gui.py). */
    private static final int PANEL = 0xFF1E1829;

    @Shadow
    protected int x;
    @Shadow
    protected int y;
    @Shadow
    protected int backgroundWidth;
    @Shadow
    protected int backgroundHeight;

    @Unique
    private boolean arbuzik$glass;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void arbuzik$checkTitle(ScreenHandler handler, PlayerInventory inventory, Text title, CallbackInfo ci) {
        arbuzik$glass = GlassWindow.is(title);
    }

    @WrapWithCondition(method = "renderBackground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;drawBackground(Lnet/minecraft/client/gui/DrawContext;FII)V"))
    private boolean arbuzik$noPanelUnderGlass(HandledScreen<?> screen, DrawContext context, float deltaTicks, int mouseX, int mouseY) {
        return !arbuzik$glass;
    }

    @Inject(method = "renderBackground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screen/ingame/HandledScreen;drawBackground(Lnet/minecraft/client/gui/DrawContext;FII)V"))
    private void arbuzik$beforePanel(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        if (arbuzik$glass) return;
        Ui ui = Ui.gui(context);
        ui.begin();
        // мир позади приглушаем сильнее, чтобы окно читалось
        ui.gradientV(0, 0, ui.fullW, ui.fullH, 0x5517121F, 0x8817121F);
        float bw = backgroundWidth, bh = backgroundHeight;
        ui.glow(x + bw / 2f, y + bh / 2f, bw * 0.9f, bh * 0.8f, Colors.alpha(Colors.MELON, 0.10f));
        ui.shadow(x + 4, y + 8, bw - 8, bh - 4, 18, 0xB0060210);
        // своё скруглённое окно; ванильная квадратная рамка у текстур срезана (tools/recolor_gui.py)
        ui.panel(x, y, bw, bh, 7, PANEL, Colors.alpha(0xFFB58CD8, 0.22f), 1);
        ui.gradientRound(x + 1, y + 1, bw - 2, Math.min(40, bh / 3f), 6, 0x10FFECDC, 0x00FFECDC);
        ui.end();
    }

    @Inject(method = "renderBackground", at = @At("TAIL"))
    private void arbuzik$afterPanel(DrawContext context, int mouseX, int mouseY, float deltaTicks, CallbackInfo ci) {
        if (arbuzik$glass) return;
        Ui ui = Ui.gui(context);
        ui.begin();
        // арбузная полоска по верхнему краю окна
        ui.shadow(x + 14, y, backgroundWidth - 28, 1.5f, 5, Colors.alpha(Colors.MELON, 0.35f));
        ui.roundGradientH(x + 10, y - 0.25f, backgroundWidth - 20, 1.5f, 0.75f, Colors.MELON, Colors.LAMP);
        ui.end();
    }
}
