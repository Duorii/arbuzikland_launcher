package fun.arbuzikland.client.ui;

import fun.arbuzikland.client.ArbuzikClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.TextureSetup;
import org.joml.Matrix3x2f;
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
    public static final Identifier VIGNETTE = tex("vignette"), FLAKE = tex("flake"), MELON_ISO = tex("melon_iso");
    public static final Identifier PLAY = tex("play");
    public static final Identifier DIAMOND = tex("diamond");
    public static final Identifier SEED = tex("seed");
    public static final Identifier SPARK = tex("spark");
    public static final Identifier CHEVRON = tex("chevron");
    public static final Identifier CHECK = tex("check");
    public static final Identifier LOGO = tex("logo");
    /** Логотип сервера целиком: арбузный блок в шапке + «Arbuzik Land». Соотношение сторон BRAND_ASPECT. */
    public static final Identifier BRAND = tex("brand");
    public static final float BRAND_ASPECT = 1024f / 395f;
    public static final Identifier DASH_RING = tex("dashring");
    public static final Identifier STAR = tex("star4");
    /** Пиксельные спрайты (без размытия): листья, лоза, корона, монетка. */
    public static final Identifier LEAVES = tex("pix/leaves");
    public static final Identifier LEAVES_R = tex("pix/leaves_r");
    public static final Identifier VINE = tex("pix/vine");
    public static final Identifier VINE_R = tex("pix/vine_r");
    public static final Identifier CROWN = tex("pix/crown");
    public static final Identifier COIN = tex("pix/coin");
    public static final Identifier SNOWCAP = tex("pix/snowcap");
    public static final Identifier SNOWPATCH = tex("pix/snowpatch");

    /** Пиксельная цветная иконка 12×12 из textures/gui/pix/i_*.png. */
    public static Identifier pix(String name) {
        return tex("pix/i_" + name);
    }

    /** Слой цветной иконки статистики 64×64 из textures/gui/stat/ (нарезает tools/gen_stat_icons.py). */
    public static Identifier stat(String name) {
        return tex("stat/" + name);
    }

    /** Значки рангов и ролей (их рисует плагин рангов, лежат в textures/item/ranks/). */
    private static final java.util.Set<String> RANK_ICONS = java.util.Set.of("sprout", "sword", "shield", "scroll", "rune",
            "youtube", "tiktok", "twitch", "admin", "moder", "helper");

    /** Имя значка ранга, если такая картинка есть в моде, иначе null. */
    public static String rankIconName(String name) {
        return name != null && RANK_ICONS.contains(name) ? name : null;
    }

    /** Картинка значка ранга/роли или null, если имя неизвестно. */
    public static Identifier rankIcon(String name) {
        return rankIconName(name) == null ? null
                : Identifier.of("arbuzik", "textures/item/ranks/emblem_" + name + ".png");
    }

    private static final java.util.Map<String, Float> BADGE_ASPECT = new java.util.concurrent.ConcurrentHashMap<>();

    /** Плашка ранга/роли «значок + название» (рисует плагин рангов) или null. */
    public static Identifier rankBadge(String name) {
        return rankIconName(name) == null ? null
                : Identifier.of("arbuzik", "textures/font/ranks/badge_" + name + ".png");
    }

    /** Ширина плашки к высоте (картинки разной ширины); 0 — картинки нет. */
    public static float rankBadgeAspect(String name) {
        Identifier id = rankBadge(name);
        if (id == null) return 0;
        return BADGE_ASPECT.computeIfAbsent(name, n -> {
            var res = net.minecraft.client.MinecraftClient.getInstance().getResourceManager().getResource(id);
            if (res.isEmpty()) return 0f;
            try (var in = res.get().getInputStream(); var img = net.minecraft.client.texture.NativeImage.read(in)) {
                return img.getWidth() / (float) img.getHeight();
            } catch (Exception e) {
                return 0f;
            }
        });
    }

    /** Нарисовать плашку ранга высотой h; возвращает её ширину (0 — нет картинки). */
    public float rankBadge(String name, float x, float cy, float h, float align) {
        float a = rankBadgeAspect(name);
        if (a <= 0) return 0;
        float w = h * a;
        Identifier live = fun.arbuzikland.client.render.RankBadgeAnim.texture(name);
        image(live != null ? live : rankBadge(name), x - w * align, cy - h / 2, w, h, 0xFFFFFFFF);
        return w;
    }

    /** Рисованная иконка из textures/gui/icon/ (белая, красится цветом). */
    public static Identifier icon(String name) {
        return tex("icon/" + name);
    }
    private static final int[] LINE_STROKES = {2, 3, 4, 6, 8, 12};
    private static final Identifier[] LINES = new Identifier[LINE_STROKES.length];

    static {
        for (int i = 0; i < LINE_STROKES.length; i++) LINES[i] = tex("rrline" + LINE_STROKES[i]);
    }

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
        // левый край
        quad(RR, 130, x, y, r, r, 0, 0, 64, 64, col(left));
        quad(RR, 130, x, y + r, r, h - r * 2, 0, 64, 64, 2, col(left));
        quad(RR, 130, x, y + h - r, r, r, 0, 66, 64, 64, col(left));
        // правый край
        quad(RR, 130, x + w - r, y, r, r, 66, 0, 64, 64, col(right));
        quad(RR, 130, x + w - r, y + r, r, h - r * 2, 66, 64, 64, 2, col(right));
        quad(RR, 130, x + w - r, y + h - r, r, r, 66, 66, 64, 64, col(right));
        // середина: градиент слева направо одним квадом на ряд
        if (mid > 0) {
            int cl = col(left), cr = col(right);
            quadG(RR, 130, x + r, y, mid, r, 64, 0, 2, 64, cl, cl, cr, cr);
            quadG(RR, 130, x + r, y + r, mid, h - r * 2, 64, 64, 2, 2, cl, cl, cr, cr);
            quadG(RR, 130, x + r, y + h - r, mid, r, 64, 66, 2, 64, cl, cl, cr, cr);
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
    /** Квад текстуры с цветом в углах (tl, bl, br, tr) — градиент одним квадом. Цвета уже с учётом прозрачности. */
    private void quadG(Identifier id, int texSize, float x, float y, float w, float h, float u, float v, float rw, float rh,
                       int tl, int bl, int br, int tr) {
        if (w <= 0 || h <= 0) return;
        if (((tl | bl | br | tr) >>> 24) == 0) return;
        AbstractTexture tex = mc.getTextureManager().getTexture(id);
        Matrix3x2f pose = new Matrix3x2f(m());
        ScreenRect scissor = ctx.scissorStack.peekLast();
        int bx = (int) Math.floor(x), by = (int) Math.floor(y);
        ScreenRect b = new ScreenRect(bx, by, (int) Math.ceil(x + w) - bx, (int) Math.ceil(y + h) - by).transformEachVertex(pose);
        if (scissor != null) b = scissor.intersection(b);
        if (b == null) return;
        ctx.state.addSimpleElement(new GradQuad(RenderPipelines.GUI_TEXTURED, TextureSetup.of(tex.getGlTextureView(), tex.getSampler()), pose,
                x, y, x + w, y + h, u / texSize, v / texSize, (u + rw) / texSize, (v + rh) / texSize, tl, bl, br, tr, scissor, b));
    }

    private void quad(Identifier id, int texSize, float x, float y, float w, float h, float u, float v, float rw, float rh, int c) {
        if (w <= 0 || h <= 0) return;
        push();
        m().translate(x, y);
        m().scale(w / 64f, h / 64f);
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, id, 0, 0, u, v, 64, 64, (int) rw, (int) rh, texSize, texSize, c);
        pop();
    }


    // ---------------------------------------------------------------- контуры и стекло

    /** Текстура контура, толщина которой при радиусе r ближе всего к bw (толщина = stroke * r / 64). */
    private static Identifier lineTex(float r, float bw) {
        float want = bw * 64f / Math.max(1f, r);
        int best = 0;
        for (int i = 1; i < LINE_STROKES.length; i++) {
            if (Math.abs(LINE_STROKES[i] - want) < Math.abs(LINE_STROKES[best] - want)) best = i;
        }
        return LINES[best];
    }

    /** Только контур скруглённого прямоугольника (внутри прозрачно). */
    public void outline(float x, float y, float w, float h, float r, float bw, int color) {
        outlineV(x, y, w, h, r, bw, color, color);
    }

    /** Контур с вертикальным градиентом: сверху top, снизу bottom (свет «сверху», как у стекла). */
    public void outlineV(float x, float y, float w, float h, float r, float bw, int top, int bottom) {
        if (w <= 0 || h <= 0) return;
        r = Math.max(1f, Math.min(r, Math.min(w, h) / 2f));
        nineV(lineTex(r, bw), x, y, w, h, r, top, bottom);
    }

    /** Заливка со скруглением и вертикальным градиентом (без «ступенек»: середина режется на полосы). */
    public void roundV(float x, float y, float w, float h, float r, int top, int bottom) {
        if (w <= 0 || h <= 0) return;
        r = Math.max(1f, Math.min(r, Math.min(w, h) / 2f));
        nineV(RR, x, y, w, h, r, top, bottom);
    }

    /** 9-slice текстуры 130×130 (угол 64) с цветом, плавно меняющимся сверху вниз. */
    private void nineV(Identifier id, float x, float y, float w, float h, float r, int top, int bottom) {
        int ct = col(top), cb = col(bottom);
        if ((ct >>> 24) == 0 && (cb >>> 24) == 0) return;
        float cw = Math.min(r, w / 2), ch = Math.min(r, h / 2);
        float midW = w - cw * 2, midH = h - ch * 2;
        // верхний ряд
        quad(id, 130, x, y, cw, ch, 0, 0, 64, 64, ct);
        quad(id, 130, x + cw, y, midW, ch, 64, 0, 2, 64, ct);
        quad(id, 130, x + w - cw, y, cw, ch, 66, 0, 64, 64, ct);
        // середина полосами
        if (midH > 0) {
            float my = y + ch;
            quadG(id, 130, x, my, cw, midH, 0, 64, 64, 2, ct, cb, cb, ct);
            quadG(id, 130, x + cw, my, midW, midH, 64, 64, 2, 2, ct, cb, cb, ct);
            quadG(id, 130, x + w - cw, my, cw, midH, 66, 64, 64, 2, ct, cb, cb, ct);
        }
        // нижний ряд
        quad(id, 130, x, y + h - ch, cw, ch, 0, 66, 64, 64, cb);
        quad(id, 130, x + cw, y + h - ch, midW, ch, 64, 66, 2, 64, cb);
        quad(id, 130, x + w - cw, y + h - ch, cw, ch, 66, 66, 64, 64, cb);
    }

    /** Тонкая линия-разделитель, гаснущая к краям. */
    public void hairline(float x, float y, float w, float h, int color) {
        int clear = color & 0x00FFFFFF;
        roundGradientH(x, y, w / 2, h, Math.min(h / 2, 0.5f), clear, color);
        roundGradientH(x + w / 2, y, w / 2, h, Math.min(h / 2, 0.5f), color, clear);
    }

    /** Вертикальная линия-разделитель, гаснущая к концам. */
    public void hairlineV(float x, float y, float w, float h, int color) {
        int clear = color & 0x00FFFFFF;
        gradientV(x, y, w, h / 2, clear, color);
        gradientV(x, y + h / 2, w, h / 2, color, clear);
    }

    /**
     * Стеклянная панель: тень, полупрозрачная заливка с градиентом, внутренний блик по верхней кромке
     * и цветной контур, который светится сверху и гаснет книзу.
     */
    public void glass(float x, float y, float w, float h, float r, int tint, int edge, float edgeAlpha) {
        glass(x, y, w, h, r, tint, edge, edge, edgeAlpha);
    }

    /** Как {@link #glass}, но контур переливается от edge сверху к edgeBottom снизу. */
    public void glass(float x, float y, float w, float h, float r, int tint, int edge, int edgeBottom, float edgeAlpha) {
        shadow(x, y + 16, w, h, 40, 0x8C060210);
        roundV(x, y, w, h, r, Colors.lerp(Colors.alpha(tint, 0.88f), 0xD0FFFFFF, 0.035f), Colors.alpha(Colors.lerp(tint, 0xFF0B0812, 0.45f), 0.94f));
        outlineV(x + 1.5f, y + 1.5f, w - 3, h - 3, r - 1.5f, 1.2f, 0x24FFFFFF, 0x00FFFFFF);
        if (edgeBottom == edge) outlineV(x, y, w, h, r, 1.6f, Colors.alpha(edge, edgeAlpha), Colors.alpha(edge, edgeAlpha * 0.22f));
        else outlineV(x, y, w, h, r, 1.8f, Colors.alpha(edge, Math.min(1, edgeAlpha * 1.3f)), Colors.alpha(edgeBottom, Math.min(1, edgeAlpha * 1.2f)));
    }

    /** Снежная шапка у правого верхнего угла плашки шириной w (новогоднее оформление). */
    public void snowCap(float x, float y, float w, float r) {
        float cw = Math.min(130, Math.max(44, w * 0.4f));
        float chh = cw * 9 / 32f;
        float cx = x + w - cw - Math.max(4, r * 0.35f);
        // низ шапки (7-й ряд спрайта) ложится на верхнюю кромку плашки
        image(SNOWCAP, cx, y + 2.5f - chh * 7 / 9f, cw, chh, 0xFFFFFFFF);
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

    /**
     * Пиксельный текст шрифтом Minecraft: px — размер пикселя шрифта (округляется до целых физических пикселей),
     * тёмная обводка с тенью вниз и два тона (top — верхняя половина букв, bottom — нижняя). y — верх строки.
     * Возвращает ширину.
     */
    public float pixel(String s, float x, float y, float px, int top, int bottom, float align) {
        float k = Math.max(1, Math.round(px * ls)) / ls;
        Text t = Text.literal(s);
        int tw = mc.textRenderer.getWidth(t);
        float w = tw * k;
        int out = col(0xFF1A0F1E);
        push();
        translate(x - w * align, y);
        m().scale(k, k);
        if ((out >>> 24) > 8) {
            for (int dy = 1; dy <= 2; dy++) {
                for (int dx = -1; dx <= 1; dx++) ctx.drawText(mc.textRenderer, t, dx, dy, out, false);
            }
            ctx.drawText(mc.textRenderer, t, -1, 0, out, false);
            ctx.drawText(mc.textRenderer, t, 1, 0, out, false);
            ctx.drawText(mc.textRenderer, t, 0, -1, out, false);
        }
        ctx.drawText(mc.textRenderer, t, 0, 0, col(bottom), false);
        ctx.enableScissor(-2, -2, tw + 2, 4);
        ctx.drawText(mc.textRenderer, t, 0, 0, col(top), false);
        ctx.disableScissor();
        pop();
        return w;
    }

    /** Ширина пиксельного текста (как вернёт {@link #pixel}). */
    public float pixelWidth(String s, float px) {
        float k = Math.max(1, Math.round(px * ls)) / ls;
        return mc.textRenderer.getWidth(s) * k;
    }

    /** Высота строки пиксельного текста (8 пикселей шрифта). */
    public float pixelHeight(float px) {
        return 8 * Math.max(1, Math.round(px * ls)) / ls;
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
