package fun.arbuzikland.client.skin;

import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Ui;
import net.minecraft.client.gui.DrawContext;

/** Фон под всеми меню и окнами: сливовая ночь сайта с тёплым светом фонаря и арбузным отблеском. */
public final class Backdrop {
    private Backdrop() {}

    public static void draw(DrawContext ctx, float width, float height, float strength) {
        Ui ui = Ui.gui(ctx);
        ui.begin();
        ui.setAlpha(strength);
        ui.gradientV(0, 0, width, height, 0xA617121F, 0xE617121F);
        double t = Anim.now();
        float breathe = (float) (0.5 + 0.5 * Math.sin(t * 0.8));
        float s = Math.max(width, height);
        ui.glow(width * 0.08f, height * 1.02f, s * 0.42f, s * 0.30f, Colors.alpha(Colors.LAMP, 0.13f + 0.04f * breathe));
        ui.glow(width * 0.94f, height * 0.02f, s * 0.38f, s * 0.26f, Colors.alpha(Colors.MELON, 0.10f + 0.03f * (1 - breathe)));
        ui.end();
    }
}
