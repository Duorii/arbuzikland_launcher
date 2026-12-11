package fun.arbuzikland.client.hud;

import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.ClientConfig.HudElem;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.cursor.StandardCursors;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Редактор HUD (Esc → «Свой HUD»): элементы перетаскиваются мышью, у выбранного — панель:
 * показывать/скрыть, размер 50–200 %, прозрачность фона, сброс. Всё сохраняется в config/arbuzik-client.json.
 */
public class HudEditorScreen extends Screen {
    private final Screen parent;
    private HudLayout.Element selected = HudLayout.MONEY;
    private HudLayout.Element dragging;
    private float dragDX, dragDY;
    private String sliderDrag;
    /** Растягивание окна за край/угол: стороны (L, R, T, B), исходный прямоугольник и точка мыши. */
    private boolean rsL, rsR, rsT, rsB;
    private float[] rsStart;
    private double rsMX, rsMY;
    private static final float GRIP = 3.5f;
    private double openedAt = -1;

    private record Hit(String id, float x1, float y1, float x2, float y2, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Anim.Spring> hover = new HashMap<>();
    private final Map<HudLayout.Element, float[]> rects = new HashMap<>();
    private float[] panelRect = new float[4];
    private float[][] sliderRects = new float[2][];
    private int mx, my;

    /** Для скриншот-тестов: сразу выбрать элемент. */
    public HudEditorScreen select(HudLayout.Element e) {
        selected = e;
        return this;
    }

    public HudEditorScreen(Screen parent) {
        super(Text.literal("Свой HUD"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (openedAt < 0) openedAt = Anim.now();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        ClientConfig.save();
        client.setScreen(parent);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        // мир виден как есть, чтобы ставить элементы «по месту»
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        mx = mouseX;
        my = mouseY;
        hits.clear();
        float p = Anim.ease(Anim.progress(openedAt, 0, 0.25));
        float sw = width, sh = height;

        Ui ui = Ui.gui(ctx);
        ui.begin();
        ui.setAlpha(p);
        ui.rect(0, 0, sw, sh, 0x3317121F);
        for (float gx = 20; gx < sw; gx += 20) ui.rect(gx, 0, 0.5f, sh, 0x0EFFECDC);
        for (float gy = 20; gy < sh; gy += 20) ui.rect(0, gy, sw, 0.5f, 0x0EFFECDC);
        if (dragging != null) {
            ui.rect(sw / 2 - 0.25f, 0, 0.5f, sh, Colors.alpha(Colors.LAMP, 0.35f));
            ui.rect(0, sh / 2 - 0.25f, sw, 0.5f, Colors.alpha(Colors.LAMP, 0.35f));
        }
        ui.end();

        // элементы (скрытые — полупрозрачные)
        for (HudLayout.Element e : HudLayout.ALL) {
            HudElem c = ClientConfig.hud(e.id);
            float[] r = HudLayout.draw(e, client, ctx, true, (c.visible ? 1f : 0.35f) * p);
            rects.put(e, r);
        }

        ui = Ui.gui(ctx);
        ui.begin();
        ui.setAlpha(p);
        for (HudLayout.Element e : HudLayout.ALL) {
            float[] r = rects.get(e);
            boolean sel = e == selected, hv = inside(r, mx, my);
            float h = hov("el_" + e.id, hv || sel);
            int col = sel ? Colors.LAMP : Colors.lerp(0x55FFECDC, Colors.LAMP_SOFT, h);
            outline(ui, r[0] - 2, r[1] - 2, r[2] + 4, r[3] + 4, col, sel ? 1f : 0.6f);
            if (!sel && !hv) continue; // подпись — только у выбранного и под курсором, без каши
            String t = e.title + (ClientConfig.hud(e.id).visible ? "" : " · скрыт");
            float tw = ui.measure(t, Font.TEXT, 6) + 10;
            float ty = r[1] > 14 ? r[1] - 13 : r[1] + r[3] + 3;
            ui.panel(r[0] - 2, ty, tw, 10, 5, sel ? 0xF02A2016 : 0xE0191420, Colors.alpha(col, 0.7f), 0.5f);
            ui.text(t, r[0] + 3, ty + 5, Font.TEXT, 6, sel ? Colors.LAMP_SOFT : Colors.SNOW, 0);
        }

        // ручки у выбранного окна: тяни за края и углы, как окно в Windows
        float[] sr = rects.get(selected);
        if (sr != null) {
            float x1 = sr[0] - 2, y1 = sr[1] - 2, x2 = sr[0] + sr[2] + 2, y2 = sr[1] + sr[3] + 2;
            float[][] grips = {{x1, y1}, {x2, y1}, {x1, y2}, {x2, y2}, {(x1 + x2) / 2, y1}, {(x1 + x2) / 2, y2}, {x1, (y1 + y2) / 2}, {x2, (y1 + y2) / 2}};
            for (int i = 0; i < grips.length; i++) {
                float gs = i < 4 ? 4.5f : 3.5f;
                ui.round(grips[i][0] - gs / 2 - 0.6f, grips[i][1] - gs / 2 - 0.6f, gs + 1.2f, gs + 1.2f, 1.4f, 0xCC120D18);
                ui.round(grips[i][0] - gs / 2, grips[i][1] - gs / 2, gs, gs, 1, Colors.LAMP);
            }
            if (rsStart != null) {
                HudElem sc = ClientConfig.hud(selected.id);
                String dim = Math.round(sr[2]) + " × " + Math.round(sr[3]);
                float dw = ui.measure(dim, Font.TEXT, 6) + 10;
                float dy = sr[1] + sr[3] + 5;
                ui.panel(sr[0] + sr[2] / 2 - dw / 2, dy, dw, 10, 5, 0xF02A2016, Colors.alpha(Colors.LAMP, 0.7f), 0.5f);
                ui.text(dim, sr[0] + sr[2] / 2, dy + 5, Font.TEXT, 6, Colors.LAMP_SOFT, 0.5f);
            }
        }
        // курсор: стрелки растягивания у краёв, «перемещение» над окном
        boolean[] f = rsStart != null ? new boolean[]{rsL, rsR, rsT, rsB} : edgeAt(mx, my);
        if (f != null && (f[0] || f[1]) && (f[2] || f[3])) ctx.setCursor(StandardCursors.RESIZE_ALL);
        else if (f != null && (f[0] || f[1])) ctx.setCursor(StandardCursors.RESIZE_EW);
        else if (f != null && (f[2] || f[3])) ctx.setCursor(StandardCursors.RESIZE_NS);
        else if (dragging != null) ctx.setCursor(StandardCursors.RESIZE_ALL);
        else {
            for (HudLayout.Element e : HudLayout.ALL) {
                if (inside(rects.get(e), mx, my)) {
                    ctx.setCursor(StandardCursors.POINTING_HAND);
                    break;
                }
            }
        }

        drawPanel(ui, sw, sh);

        // подсказка — со стороны панели, обращённой к центру экрана
        String hint = "Тяни окна мышью  ·  края и углы — размер  ·  Esc — сохранить";
        float hw = ui.measure(hint, Font.TEXT, 6) + 18;
        boolean panelTop = panelRect[1] < sh / 2;
        float hy = panelTop ? panelRect[3] + 5 : panelRect[1] - 19;
        ui.panel(sw / 2 - hw / 2, hy, hw, 14, 7, 0xE6151019, Colors.alpha(0xFFB58CD8, 0.35f), 0.6f);
        ui.text(hint, sw / 2, hy + 7, Font.TEXT, 6, Colors.MUTED, 0.5f);
        ui.setAlpha(1);
        ui.end();
    }

    private void drawPanel(Ui ui, float sw, float sh) {
        HudElem c = ClientConfig.hud(selected.id);
        float w = 210, h = 104;
        float[] r = rects.get(selected);
        boolean bottom = r == null || r[1] + r[3] / 2 < sh / 2;
        float x = sw / 2 - w / 2, y = bottom ? sh - h - 56 : 26;
        panelRect = new float[]{x, y, x + w, y + h};
        ui.shadow(x, y + 4, w, h, 14, 0xAA060210);
        ui.panel(x, y, w, h, 9, 0xF2151019, Colors.alpha(0xFFB58CD8, 0.35f), 0.75f);
        ui.glow(x + 40, y, 90, 26, Colors.alpha(Colors.MELON, 0.12f));
        ui.text(selected.title, x + 10, y + 11, Font.DISPLAY, 7.5f, Colors.SNOW, 0);

        // переключатели элементов
        float bx = x + w - 10;
        for (int i = HudLayout.ALL.size() - 1; i >= 0; i--) {
            HudLayout.Element e = HudLayout.ALL.get(i);
            float bw = 9;
            bx -= bw;
            boolean on = e == selected;
            ui.circle(bx + 4.5f, y + 11, on ? 3.2f : 2.4f, on ? Colors.LAMP : 0x66FFECDC);
            HudLayout.Element fe = e;
            hit("pick_" + e.id, bx, y + 5, bw, 12, () -> selected = fe);
        }

        // показывать
        float ry = y + 25;
        ui.text("Показывать", x + 10, ry + 6, Font.TEXT, 7, Colors.MUTED, 0);
        float tw = 26, th = 13, tx = x + w - 10 - tw;
        float on = hov("toggle_" + selected.id, c.visible);
        ui.round(tx, ry, tw, th, 6.5f, Colors.lerp(0xFF3A3346, Colors.RIND_DEEP, on));
        ui.circle(tx + 6.5f + (tw - 13) * on, ry + 6.5f, 5, 0xFFFFF6EC);
        hit("toggle", tx, ry, tw, th, () -> {
            c.visible = !c.visible;
            ClientConfig.save();
        });

        // размер и фон
        ry += 19;
        sliderRects[0] = slider(ui, x + 10, ry, w - 20, "Размер", Math.round(c.scale * 100) + "%", (c.scale - HudLayout.MIN_SCALE) / (2f - HudLayout.MIN_SCALE));
        ry += 19;
        sliderRects[1] = slider(ui, x + 10, ry, w - 20, "Фон", Math.round(c.bg * 100) + "%", c.bg);

        // кнопки
        ry += 20;
        button(ui, "reset", x + 10, ry, 70, 14, "Сбросить", false, () -> {
            c.fx = -1;
            c.fy = -1;
            c.scale = 1;
            c.bg = 1;
            c.ew = 0;
            c.eh = 0;
            c.visible = true;
            ClientConfig.save();
        });
        button(ui, "done", x + w - 10 - 70, ry, 70, 14, "Готово", true, this::close);
    }

    private float[] slider(Ui ui, float x, float y, float w, String label, String value, float v) {
        v = Math.max(0, Math.min(1, v));
        ui.text(label, x, y + 3, Font.TEXT, 6.5f, Colors.MUTED, 0);
        ui.text(value, x + w, y + 3, Font.DISPLAY, 6, Colors.LAMP_SOFT, 1);
        float ty = y + 10;
        ui.round(x, ty, w, 3, 1.5f, 0x33FFECDC);
        ui.roundGradientH(x, ty, Math.max(3, w * v), 3, 1.5f, Colors.MELON, Colors.LAMP);
        ui.glow(x + w * v, ty + 1.5f, 8, 6, Colors.alpha(Colors.LAMP, 0.5f));
        ui.circle(x + w * v, ty + 1.5f, 3.4f, 0xFFFFF6EC);
        return new float[]{x, ty - 4, x + w, ty + 7};
    }

    private void button(Ui ui, String id, float x, float y, float w, float h, String label, boolean primary, Runnable action) {
        float hv = hov(id, inside(new float[]{x, y, w, h}, mx, my));
        if (primary) {
            ui.shadow(x, y + 2, w, h, 6, Colors.alpha(Colors.MELON, 0.3f + 0.2f * hv));
            ui.roundGradientH(x, y, w, h, 7, Colors.MELON, Colors.LAMP);
        } else {
            ui.panel(x, y, w, h, 7, Colors.lerp(0xFF221B30, 0xFF2E2440, hv), Colors.alpha(Colors.LAMP, 0.15f + 0.4f * hv), 0.6f);
        }
        ui.text(label, x + w / 2, y + h / 2, Font.TEXT, 7, primary ? 0xFFFFFFFF : Colors.SNOW, 0.5f);
        hit(id, x, y, w, h, action);
    }

    private static void outline(Ui ui, float x, float y, float w, float h, int col, float t) {
        ui.rect(x, y, w, t, col);
        ui.rect(x, y + h - t, w, t, col);
        ui.rect(x, y, t, h, col);
        ui.rect(x + w - t, y, t, h, col);
    }

    private void hit(String id, float x, float y, float w, float h, Runnable action) {
        hits.add(new Hit(id, x, y, x + w, y + h, action));
    }

    private float hov(String id, boolean on) {
        Anim.Spring s = hover.computeIfAbsent(id, k -> new Anim.Spring(on ? 1 : 0));
        if (!ClientConfig.get().animations) {
            s.snap(on ? 1 : 0);
            return s.value;
        }
        return s.update(on ? 1 : 0);
    }

    private static boolean inside(float[] r, double x, double y) {
        return r != null && x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3];
    }

    private static boolean insideAbs(float[] r, double x, double y) {
        return r != null && x >= r[0] && x < r[2] && y >= r[1] && y < r[3];
    }

    // ================================================================= ввод

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() != 0) return super.mouseClicked(click, doubled);
        double x = click.x(), y = click.y();
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (x >= h.x1 && x < h.x2 && y >= h.y1 && y < h.y2) {
                client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                h.action.run();
                return true;
            }
        }
        if (insideAbs(sliderRects[0], x, y)) {
            sliderDrag = "scale";
            applySlider(x);
            return true;
        }
        if (insideAbs(sliderRects[1], x, y)) {
            sliderDrag = "bg";
            applySlider(x);
            return true;
        }
        if (insideAbs(panelRect, x, y)) return true;
        boolean[] edge = edgeAt(x, y);
        if (edge != null) {
            rsL = edge[0];
            rsR = edge[1];
            rsT = edge[2];
            rsB = edge[3];
            rsStart = rects.get(selected).clone();
            rsMX = x;
            rsMY = y;
            return true;
        }
        for (int i = HudLayout.ALL.size() - 1; i >= 0; i--) {
            HudLayout.Element e = HudLayout.ALL.get(i);
            float[] r = rects.get(e);
            if (inside(r, x, y)) {
                selected = e;
                dragging = e;
                dragDX = (float) x - r[0];
                dragDY = (float) y - r[1];
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (sliderDrag != null) {
            applySlider(click.x());
            return true;
        }
        if (rsStart != null) {
            resize(click.x(), click.y());
            return true;
        }
        if (dragging != null) {
            float[] r = rects.get(dragging);
            HudElem c = ClientConfig.hud(dragging.id);
            float nx = (float) click.x() - dragDX, ny = (float) click.y() - dragDY;
            // примагничивание к краям и центру
            float w = r[2], h = r[3];
            if (Math.abs(nx + w / 2 - width / 2f) < 4) nx = width / 2f - w / 2;
            if (Math.abs(ny + h / 2 - height / 2f) < 4) ny = height / 2f - h / 2;
            if (nx < 4) nx = Math.max(0, nx < 2 ? 0 : nx);
            c.fx = width - w <= 0 ? 0 : Math.max(0, Math.min(1, nx / (width - w)));
            c.fy = height - h <= 0 ? 0 : Math.max(0, Math.min(1, ny / (height - h)));
            return true;
        }
        return super.mouseDragged(click, offsetX, offsetY);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (dragging != null || sliderDrag != null || rsStart != null) {
            rsStart = null;
            dragging = null;
            sliderDrag = null;
            ClientConfig.save();
            return true;
        }
        return super.mouseReleased(click);
    }

    /** Какие стороны выбранного окна под мышью (L, R, T, B) или null — не у края. */
    private boolean[] edgeAt(double x, double y) {
        float[] r = rects.get(selected);
        if (r == null || dragging != null) return null;
        float x1 = r[0] - 2, y1 = r[1] - 2, x2 = r[0] + r[2] + 2, y2 = r[1] + r[3] + 2;
        if (x < x1 - GRIP || x > x2 + GRIP || y < y1 - GRIP || y > y2 + GRIP) return null;
        boolean l = Math.abs(x - x1) <= GRIP, rr = Math.abs(x - x2) <= GRIP;
        boolean t = Math.abs(y - y1) <= GRIP, b = Math.abs(y - y2) <= GRIP;
        if (!(l || rr || t || b)) return null;
        return new boolean[]{l, rr, t, b};
    }

    /** Растягивание: окно не меньше своего содержимого и не вылезает за экран; позиция пересчитывается в доли. */
    private void resize(double x, double y) {
        float[] r0 = rsStart;
        HudElem c = ClientConfig.hud(selected.id);
        float s = r0[4], minW = r0[5] * s, minH = r0[6] * s;
        float dx = (float) (x - rsMX), dy = (float) (y - rsMY);
        float nx = r0[0], ny = r0[1], nw = r0[2], nh = r0[3];
        if (rsR) nw = Math.max(minW, Math.min(width - r0[0], r0[2] + dx));
        if (rsL) {
            nw = Math.max(minW, Math.min(r0[0] + r0[2], r0[2] - dx));
            nx = r0[0] + r0[2] - nw;
        }
        if (rsB) nh = Math.max(minH, Math.min(height - r0[1], r0[3] + dy));
        if (rsT) {
            nh = Math.max(minH, Math.min(r0[1] + r0[3], r0[3] - dy));
            ny = r0[1] + r0[3] - nh;
        }
        c.ew = Math.round((nw / s - r0[7]) * 2) / 2f;
        c.eh = Math.round((nh / s - r0[8]) * 2) / 2f;
        c.fx = width - nw <= 0 ? 0 : Math.max(0, Math.min(1, nx / (width - nw)));
        c.fy = height - nh <= 0 ? 0 : Math.max(0, Math.min(1, ny / (height - nh)));
    }

    private void applySlider(double x) {
        float[] r = "scale".equals(sliderDrag) ? sliderRects[0] : sliderRects[1];
        if (r == null) return;
        float v = (float) Math.max(0, Math.min(1, (x - r[0]) / (r[2] - r[0])));
        HudElem c = ClientConfig.hud(selected.id);
        if ("scale".equals(sliderDrag)) c.scale = Math.round((HudLayout.MIN_SCALE + (2f - HudLayout.MIN_SCALE) * v) * 20) / 20f;
        else c.bg = Math.round(v * 20) / 20f;
    }
}
