package fun.arbuzikland.client.ui;

import fun.arbuzikland.client.ArbuzikClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.joml.Matrix3x2fStack;

/**
 * Рисование интерфейса в «дизайн-пикселях» макета 1920×1080.
 *
 * Матрица: GUI-единицы → физические пиксели окна (1/guiScale) → сдвиг макета → масштаб макета ls.
 * Поэтому интерфейс выглядит одинаково при любом «Масштабе интерфейса» Minecraft и любом окне,
 * а скругления и шрифты рисуются в реальных пикселях, без «лесенки».
 *
 * Скругления и тени — 9-slice текстуры с линейной фильтрацией (сгенерированы tools/gen_assets.py).
 * Шрифты — Unbounded и Nunito (как на сайте) в лестнице размеров: выбирается размер, совпадающий
 * с физическими пикселями, иначе TTF-глифы Minecraft (фильтр nearest) мылятся или рвутся.
 */
public final class Ui {
    public static final float DESIGN_W = 1920f, DESIGN_H = 1080f;

    private static final Identifier RR = tex("rr");
    private static final Identifier SHADOW = tex("shadow");
    public static final Identifier CIRCLE = tex("circle");
    public static final Identifier RING = tex("ring");
    public static final Identifier GLOW = tex("glow");
    public static final Identifier PLAY = tex("play");
    public static final Identifier DIAMOND = tex("diamond");
    public static final Identifier SEED = tex("seed");
    public static final Identifier SPARK = tex("spark");
    public static final Identifier CHEVRON = tex("chevron");
    public static final Identifier CHECK = tex("check");
    public static final Identifier LOGO = tex("logo");

    private static final int[] FONT_SIZES = {10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 24, 26, 28, 30, 32, 34, 36, 38, 40, 44, 48, 52, 56, 60, 64, 72, 80, 88, 96};
    private static final Style[] NUNITO = new Style[FONT_SIZES.length];
    private static final Style[] UNBOUNDED = new Style[FONT_SIZES.length];

    static {
        for (int i = 0; i < FONT_SIZES.length; i++) {
            NUNITO[i] = Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of(ArbuzikClient.MOD_ID, "n" + FONT_SIZES[i])));
            UNBOUNDED[i] = Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of(ArbuzikClient.MOD_ID, "u" + FONT_SIZES[i])));
        }
    }

    public enum Font {
        /** Nunito Bold — основной текст. Высота заглавных 0.705 em. */
        TEXT(0.705f),
        /** Unbounded Bold — заголовки. */
        DISPLAY(0.75f);

        final float capHeight;

        Font(float capHeight) {
            this.capHeight = capHeight;
        }
    }

    public final DrawContext ctx;
    public final MinecraftClient mc;
    /** Масштаб GUI Minecraft, сдвиг и масштаб макета в физических пикселях. */
    public final float gui, ls, ox, oy;
    /** Макет 1920×1080 вписан в окно по центру; full* — всё окно в дизайн-пикселях (для фона). */
    public final float w = DESIGN_W, h = DESIGN_H;
    public final float fullX, fullY, fullW, fullH;
    /** Общая прозрачность (для анимаций появления). */
    private float alpha = 1f;

    public Ui(DrawContext ctx, MinecraftClient mc) {
        this.ctx = ctx;
        this.mc = mc;
        this.gui = mc.getWindow().getScaleFactor();
        float fw = mc.getWindow().getFramebufferWidth(), fh = mc.getWindow().getFramebufferHeight();
        this.ls = Math.min(fw / DESIGN_W, fh / DESIGN_H);
        this.ox = (fw - DESIGN_W * ls) / 2f;
        this.oy = (fh - DESIGN_H * ls) / 2f;
        this.fullX = -ox / ls;
        this.fullY = -oy / ls;
        this.fullW = fw / ls;
        this.fullH = fh / ls;
    }

    /** Рисование прямо в GUI-координатах Minecraft (для ванильных кнопок и окон), но с чёткостью физических пикселей. */
    private Ui(DrawContext ctx, MinecraftClient mc, float k) {
        this.ctx = ctx;
        this.mc = mc;
        this.gui = mc.getWindow().getScaleFactor();
        this.ls = gui * k;
        this.ox = 0;
        this.oy = 0;
        this.fullX = 0;
        this.fullY = 0;
        this.fullW = mc.getWindow().getScaledWidth() / k;
        this.fullH = mc.getWindow().getScaledHeight() / k;
    }

    public static Ui gui(DrawContext ctx) {
        return new Ui(ctx, MinecraftClient.getInstance(), 1f);
    }

    /** Как {@link #gui}, но единица = k GUI-пикселей (текст всё равно чёткий: шрифт берётся под итоговый размер). */
    public static Ui gui(DrawContext ctx, float k) {
        return new Ui(ctx, MinecraftClient.getInstance(), k);
    }

    private static Identifier tex(String name) {
        return Identifier.of(ArbuzikClient.MOD_ID, "textures/gui/" + name + ".png");
    }

    // ---------------------------------------------------------------- матрица

    public Matrix3x2fStack m() {
        return ctx.getMatrices();
    }

    /** Начать рисование в дизайн-пикселях. Обязательно закрыть {@link #end()}. */
    public void begin() {
        m().pushMatrix();
        m().scale(1f / gui, 1f / gui);
        m().translate(ox, oy);
        m().scale(ls, ls);
    }

    public void end() {
        m().popMatrix();
    }

    public void push() {
        m().pushMatrix();
    }

    public void pop() {
        m().popMatrix();
    }

    public void translate(float x, float y) {
        m().translate(x, y);
    }

    /** Масштаб вокруг точки (cx, cy). */
    public void scaleAt(float s, float cx, float cy) {
        m().translate(cx, cy);
        m().scale(s, s);
        m().translate(-cx, -cy);
    }

    public float alpha() {
        return alpha;
    }

    public void setAlpha(float a) {
        alpha = Math.max(0f, Math.min(1f, a));
    }

    /** Мышь в дизайн-пикселях. */
    public float mx(double mouseX) {
        return (float) ((mouseX * gui - ox) / ls);
    }

    public float my(double mouseY) {
        return (float) ((mouseY * gui - oy) / ls);
    }

    /** Дизайн-координаты → GUI-координаты Minecraft (для 3D-моделей, которые не учитывают матрицу). */
    public int toGuiX(float x) {
        return Math.round((ox + x * ls) / gui);
    }

    public int toGuiY(float y) {
        return Math.round((oy + y * ls) / gui);
    }

    // ---------------------------------------------------------------- цвет

    public int col(int argb) {
        return Colors.mulAlpha(argb, alpha);
    }

    // ---------------------------------------------------------------- фигуры

    public void rect(float x, float y, float w, float h, int color) {
        int c = col(color);
        if ((c >>> 24) == 0) return;
        ctx.fill(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h), c);
    }

    public void gradientV(float x, float y, float w, float h, int top, int bottom) {
        ctx.fillGradient(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h), col(top), col(bottom));
    }

    /** Скруглённый прямоугольник (9-slice). */
    public void round(float x, float y, float w, float h, float r, int color) {
        int c = col(color);
        if ((c >>> 24) == 0 || w <= 0 || h <= 0) return;
        r = Math.max(1f, Math.min(r, Math.min(w, h) / 2f));
        nine(RR, 130, 64, x, y, w, h, r, c);
    }

    /** Скруглённая рамка + заливка: сначала рамка цветом border, затем заливка внутри. */
    public void panel(float x, float y, float w, float h, float r, int fill, int border, float bw) {
        if (border != 0 && bw > 0) {
            round(x, y, w, h, r, border);
            round(x + bw, y + bw, w - bw * 2, h - bw * 2, Math.max(1, r - bw), fill);
        } else {
            round(x, y, w, h, r, fill);
        }
    }

    /** Мягкая тень/свечение вокруг прямоугольника. spread — насколько расплывается наружу. */
    public void shadow(float x, float y, float w, float h, float spread, int color) {
        int c = col(color);
        if ((c >>> 24) == 0) return;
        // В текстуре тени: 48 px размытия снаружи формы и 48 px угла формы → угол 9-slice 96 px.
        float corner = spread * 2f;
        nine(SHADOW, 194, 96, x - spread, y - spread, w + spread * 2, h + spread * 2, corner, c);
    }

    /** Вертикальный градиент со скруглением: верх, середина (fillGradient) и низ. */
    public void gradientRound(float x, float y, float w, float h, float r, int top, int bottom) {
        r = Math.max(1f, Math.min(r, Math.min(w, h) / 2f));
        int ct = col(top), cb = col(bottom);
        quad(RR, 130, x, y, r, r, 0, 0, 64, 64, ct);
        quad(RR, 130, x + r, y, w - r * 2, r, 64, 0, 2, 64, ct);
        quad(RR, 130, x + w - r, y, r, r, 66, 0, 64, 64, ct);
        push();
        m().translate(x, y + r);
        float hh = h - r * 2;
        if (hh > 0) {
            m().scale(w / 64f, hh / 64f);
            ctx.fillGradient(0, 0, 64, 64, ct, cb);
        }
        pop();
        quad(RR, 130, x, y + h - r, r, r, 0, 66, 64, 64, cb);
        quad(RR, 130, x + r, y + h - r, w - r * 2, r, 64, 66, 2, 64, cb);
        quad(RR, 130, x + w - r, y + h - r, r, r, 66, 66, 64, 64, cb);
    }

    /** Горизонтальный градиент со скруглением: полосы-срезы 9-slice, каждая своего цвета. */
    public void roundGradientH(float x, float y, float w, float h, float r, int left, int right) {
        r = Math.max(1f, Math.min(r, Math.min(w, h) / 2f));
        float mid = w - r * 2;
        // полосы не шире ~3 физических пикселей — без «ступенек» градиента
        int strips = Math.max(1, Math.min(200, Math.round(mid * ls / 3f)));
        // левый край
        quad(RR, 130, x, y, r, r, 0, 0, 64, 64, col(left));
        quad(RR, 130, x, y + r, r, h - r * 2, 0, 64, 64, 2, col(left));
        quad(RR, 130, x, y + h - r, r, r, 0, 66, 64, 64, col(left));
        // правый край
        quad(RR, 130, x + w - r, y, r, r, 66, 0, 64, 64, col(right));
        quad(RR, 130, x + w - r, y + r, r, h - r * 2, 66, 64, 64, 2, col(right));
        quad(RR, 130, x + w - r, y + h - r, r, r, 66, 66, 64, 64, col(right));
        // середина
        for (int i = 0; i < strips; i++) {
            float sx = x + r + mid * i / strips;
            float ex = x + r + mid * (i + 1) / strips;
            int c = col(Colors.lerp(left, right, (i + 0.5f) / strips));
            quad(RR, 130, sx, y, ex - sx, r, 64, 0, 2, 64, c);
            quad(RR, 130, sx, y + r, ex - sx, h - r * 2, 64, 64, 2, 2, c);
            quad(RR, 130, sx, y + h - r, ex - sx, r, 64, 66, 2, 64, c);
        }
    }

    public void circle(float cx, float cy, float radius, int color) {
        image(CIRCLE, cx - radius, cy - radius, radius * 2, radius * 2, color);
    }

    public void ring(float cx, float cy, float radius, int color) {
        image(RING, cx - radius, cy - radius, radius * 2, radius * 2, color);
    }

    public void glow(float cx, float cy, float rx, float ry, int color) {
        image(GLOW, cx - rx, cy - ry, rx * 2, ry * 2, color);
    }

    /** Картинка целиком (квадратная текстура 64/128/256 — размер берётся автоматически). */
    public void image(Identifier id, float x, float y, float w, float h, int color) {
        int c = col(color);
        if ((c >>> 24) == 0) return;
        // UV 0..1: размер текстуры для drawTexture не важен, если регион = вся текстура.
        quad(id, 1, x, y, w, h, 0, 0, 1, 1, c);
    }

    /** Картинка с поворотом вокруг центра. */
    public void imageRotated(Identifier id, float cx, float cy, float size, float angle, int color) {
        push();
        m().translate(cx, cy);
        m().rotate(angle);
        image(id, -size / 2, -size / 2, size, size, color);
        pop();
    }

    private void nine(Identifier id, int texSize, int corner, float x, float y, float w, float h, float r, int c) {
        float cw = Math.min(r, w / 2), ch = Math.min(r, h / 2);
        int mid = texSize - corner * 2;
        float[] xs = {x, x + cw, x + w - cw, x + w};
        float[] ys = {y, y + ch, y + h - ch, y + h};
        int[] us = {0, corner, corner + mid, texSize};
        for (int j = 0; j < 3; j++) {
            for (int i = 0; i < 3; i++) {
                float qw = xs[i + 1] - xs[i], qh = ys[j + 1] - ys[j];
                if (qw <= 0 || qh <= 0) continue;
                quad(id, texSize, xs[i], ys[j], qw, qh, us[i], us[j], us[i + 1] - us[i], us[j + 1] - us[j], c);
            }
        }
    }

    /**
     * Текстурированный четырёхугольник с дробными координатами: целые координаты drawTexture
     * масштабируем через матрицу, чтобы края не «прыгали» на анимациях.
     */
    private void quad(Identifier id, int texSize, float x, float y, float w, float h, float u, float v, float rw, float rh, int c) {
        if (w <= 0 || h <= 0) return;
        push();
        m().translate(x, y);
        m().scale(w / 64f, h / 64f);
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, 0, 0, u, v, 64, 64, (int) rw, (int) rh, texSize, texSize, c);
        pop();
    }

    // ---------------------------------------------------------------- текст

    private int fontIndex(float sizePx) {
        int best = 0;
        float bestD = Float.MAX_VALUE;
        for (int i = 0; i < FONT_SIZES.length; i++) {
            float d = Math.abs(FONT_SIZES[i] - sizePx);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    /**
     * Текст: y — вертикальный центр строки (по высоте заглавных), align: 0 — слева, 0.5 — центр, 1 — справа.
     */
    public void text(String s, float x, float cy, Font font, float size, int color, float align) {
        int c = col(color);
        if ((c >>> 24) < 6 || s.isEmpty()) return;
        int i = fontIndex(size * ls);
        float fontPx = FONT_SIZES[i];
        // Глиф шрифта размера fontPx занимает fontPx GUI-единиц. Хотим size дизайн-пикселей.
        float k = size / fontPx;
        Text t = Text.literal(s).setStyle(font == Font.DISPLAY ? UNBOUNDED[i] : NUNITO[i]);
        float wDesign = mc.textRenderer.getWidth(t) * k;
        float baseline = cy + font.capHeight * size / 2f;
        push();
        m().translate(x - wDesign * align, baseline);
        m().scale(k, k);
        // Базовая линия TTF-глифов Minecraft — на 7 единиц ниже точки рисования.
        ctx.drawText(mc.textRenderer, t, 0, -7, c, false);
        pop();
    }

    public float measure(String s, Font font, float size) {
        int i = fontIndex(size * ls);
        Text t = Text.literal(s).setStyle(font == Font.DISPLAY ? UNBOUNDED[i] : NUNITO[i]);
        return mc.textRenderer.getWidth(t) * size / FONT_SIZES[i];
    }

    // ---------------------------------------------------------------- предметы

    /** Иконка предмета размером size дизайн-пикселей. */
    public void item(ItemStack stack, float x, float y, float size) {
        if (stack.isEmpty() || alpha < 0.35f) return;
        push();
        m().translate(x, y);
        m().scale(size / 16f, size / 16f);
        ctx.drawItem(stack, 0, 0);
        pop();
    }
}
