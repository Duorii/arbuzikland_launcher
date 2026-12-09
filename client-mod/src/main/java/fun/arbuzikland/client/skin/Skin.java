package fun.arbuzikland.client.skin;

import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Ui;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Арбузная «кожа» для ванильных виджетов: кнопки и ползунки во всех меню (настройки, управление,
 * звук, язык, наборы ресурсов…) рисуются скруглёнными, со шрифтом сайта и пружинным наведением.
 */
public final class Skin {
    private Skin() {}

    private static final Map<ClickableWidget, Anim.Spring> HOVER = new WeakHashMap<>();
    private static final Map<ClickableWidget, Anim.Spring> VALUE = new WeakHashMap<>();

    /** Кнопка, чей фон только что нарисован: следующий drawLabel рисуем своим шрифтом. */
    public static ClickableWidget pendingLabel;
    public static DrawContext pendingCtx;

    private static float hover(ClickableWidget w) {
        boolean on = w.active && w.isSelected();
        Anim.Spring s = HOVER.computeIfAbsent(w, k -> new Anim.Spring(on ? 1 : 0, 300, 28));
        return s.update(on ? 1 : 0);
    }

    public static void button(DrawContext ctx, ClickableWidget w, float alpha) {
        Ui ui = Ui.gui(ctx);
        float hv = hover(w);
        float x = w.getX(), y = w.getY(), bw = w.getWidth(), bh = w.getHeight();
        float r = Math.min(bh / 2f, 7f);
        ui.begin();
        ui.setAlpha(alpha);
        if (!w.active) {
            ui.panel(x, y, bw, bh, r, 0xCC17121F, 0x14FFECDC, 0.5f);
        } else {
            if (hv > 0.01f) ui.shadow(x + 2, y + 2, bw - 4, bh - 2, 6 + 3 * hv, Colors.alpha(Colors.MELON, 0.28f * hv));
            int border = Colors.lerp(0x33FFECDC, 0xCCFF7A86, hv);
            ui.round(x, y, bw, bh, r, border);
            float bwid = 0.5f + 0.25f * hv;
            ui.gradientRound(x + bwid, y + bwid, bw - bwid * 2, bh - bwid * 2, r - bwid,
                    Colors.lerp(0xF02A2238, 0xF8402A44, hv), Colors.lerp(0xF0211A2D, 0xF8301F36, hv));
            // тонкий блик сверху
            ui.round(x + 1.5f, y + 1, bw - 3, Math.max(1, bh * 0.42f), r - 1, Colors.alpha(0xFFFFFFFF, 0.04f + 0.04f * hv));
        }
        ui.end();
        pendingLabel = w;
        pendingCtx = ctx;
    }

    /** Подпись кнопки шрифтом Nunito, ужимается, если не влезает. */
    public static void label(DrawContext ctx, ClickableWidget w, Text message, float alpha) {
        Ui ui = Ui.gui(ctx);
        float hv = HOVER.containsKey(w) ? HOVER.get(w).value : 0;
        String s = message.getString();
        float size = Math.min(9.5f, w.getHeight() * 0.48f);
        float maxW = w.getWidth() - 10;
        float tw = ui.measure(s, Ui.Font.TEXT, size);
        if (tw > maxW && tw > 0) size *= maxW / tw;
        int color = !w.active ? Colors.DIM : Colors.lerp(Colors.SNOW, 0xFFFFFFFF, hv);
        ui.begin();
        ui.setAlpha(alpha);
        ui.text(s, w.getX() + w.getWidth() / 2f, w.getY() + w.getHeight() / 2f, Ui.Font.TEXT, size, color, 0.5f);
        ui.end();
    }

    public static void slider(DrawContext ctx, ClickableWidget w, double value, Text message, float alpha) {
        Ui ui = Ui.gui(ctx);
        float hv = hover(w);
        Anim.Spring sv = VALUE.computeIfAbsent(w, k -> new Anim.Spring((float) value, 420, 34));
        float v = Anim.clamp01(sv.update((float) value));
        float x = w.getX(), y = w.getY(), bw = w.getWidth(), bh = w.getHeight();
        float r = Math.min(bh / 2f, 7f);
        ui.begin();
        ui.setAlpha(alpha);
        ui.round(x, y, bw, bh, r, Colors.lerp(0x33FFECDC, 0x99FF7A86, hv));
        ui.round(x + 0.5f, y + 0.5f, bw - 1, bh - 1, r - 0.5f, 0xF0211A2D);
        // заполненная часть — мягкий градиент арбуз → фонарь (не спорит с подписью)
        float fill = Math.max(r * 2, (bw - 1) * v);
        ui.roundGradientH(x + 0.5f, y + 0.5f, fill, bh - 1, r - 0.5f, Colors.alpha(Colors.MELON_DEEP, 0.26f + 0.14f * hv), Colors.alpha(Colors.LAMP, 0.30f + 0.16f * hv));
        // дорожка снизу и бегунок-капля на ней
        float ty = y + bh - 3.5f;
        ui.round(x + 4, ty - 0.75f, bw - 8, 1.5f, 0.75f, 0x26FFECDC);
        float kx = x + 4 + (bw - 8) * v;
        ui.roundGradientH(x + 4, ty - 0.75f, Math.max(1.5f, kx - x - 4), 1.5f, 0.75f, Colors.MELON, Colors.LAMP_SOFT);
        ui.glow(kx, ty, 7 + 3 * hv, 5 + 2 * hv, Colors.alpha(Colors.LAMP, 0.45f + 0.3f * hv));
        ui.circle(kx, ty, 2.6f + 0.8f * hv, 0xFFFFF6EC);
        ui.end();
        label(ctx, w, message, alpha);
    }
}
