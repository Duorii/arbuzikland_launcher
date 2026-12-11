package fun.arbuzikland.client.hud;

import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.ClientConfig.HudElem;
import fun.arbuzikland.client.data.HudState;
import fun.arbuzikland.client.data.ServerState;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Theme;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/**
 * Перемещаемые элементы HUD: монеты и ломтики, координаты, пинг, FPS, скорборд.
 * Каждый можно скрыть, передвинуть, увеличить/уменьшить и сделать фон прозрачнее (Esc → «Свой HUD»).
 */
public final class HudLayout {
    private HudLayout() {}

    /** Наименьший масштаб окна в редакторе («Размер»). */
    public static final float MIN_SCALE = 0.3f;

    public abstract static class Element {
        public final String id, title;

        Element(String id, String title) {
            this.id = id;
            this.title = title;
        }

        /** Есть что показать (без данных сервера плашки монет нет). В редакторе показываем всегда. */
        abstract boolean hasContent(MinecraftClient mc);

        /** Наименьший размер (по содержимому) в единицах при масштабе 1. */
        abstract float[] size(Ui ui, MinecraftClient mc, boolean preview);

        /**
         * Рисует с левого верхнего угла (0, 0) в окне w×h (не меньше {@link #size}: окно можно растянуть
         * в редакторе за края и углы); bg — непрозрачность фона.
         */
        abstract void draw(Ui ui, MinecraftClient mc, float bg, boolean preview, float w, float h);

        /** На сколько окно можно сжать меньше содержимого (ширина, высота): строки встают плотнее. */
        float[] shrink() {
            return new float[]{0, 0};
        }

        /** Место по умолчанию (GUI-пиксели) для размера w×h на экране sw×sh. */
        abstract float[] defaultPos(float sw, float sh, float w, float h);
    }

    public static final Element MONEY = new Element("money", "Монеты и ломтики") {
        boolean hasContent(MinecraftClient mc) {
            return HudState.coins != null || HudState.slices != null;
        }

        float[] size(Ui ui, MinecraftClient mc, boolean preview) {
            float w = 0;
            if (HudState.coins != null || preview) w += pillW(ui, "Монеты", coins()) + 4;
            if (HudState.slices != null || preview) w += pillW(ui, "Ломтики", slices()) + 4;
            return new float[]{Math.max(0, w - 4), PILL_H};
        }

        void draw(Ui ui, MinecraftClient mc, float bg, boolean preview, float w, float h) {
            boolean c = HudState.coins != null || preview, sl = HudState.slices != null || preview;
            int n = (c ? 1 : 0) + (sl ? 1 : 0);
            float extra = n == 0 ? 0 : (w - size(ui, mc, preview)[0]) / n;
            float x = 0;
            if (c) x += pill(ui, x, null, "Монеты", coins(), Colors.LAMP, 0xFF2A2016, bg, extra, h) + 4;
            if (sl) pill(ui, x, SLICE, "Ломтики", slices(), 0xFFFF6F8E, 0xFF2C1820, bg, extra, h);
        }

        float[] defaultPos(float sw, float sh, float w, float h) {
            return new float[]{6, 6};
        }
    };

    public static final Element COORDS = new Element("coords", "Координаты") {
        boolean hasContent(MinecraftClient mc) {
            return true;
        }

        float[] size(Ui ui, MinecraftClient mc, boolean preview) {
            return new float[]{coordsW(ui, mc), CHIP_H};
        }

        void draw(Ui ui, MinecraftClient mc, float bg, boolean preview, float w, float h) {
            coords(ui, mc, bg, w, h);
        }

        float[] defaultPos(float sw, float sh, float w, float h) {
            boolean money = HudState.coins != null || HudState.slices != null;
            return new float[]{6, money ? 6 + PILL_H + 4 : 6};
        }
    };

    public static final Element PING = new Element("ping", "Пинг") {
        boolean hasContent(MinecraftClient mc) {
            return ping(mc) >= 0;
        }

        float[] size(Ui ui, MinecraftClient mc, boolean preview) {
            return new float[]{chipW(ui, pingText(mc)), CHIP_H};
        }

        void draw(Ui ui, MinecraftClient mc, float bg, boolean preview, float w, float h) {
            int ping = ping(mc);
            int pc = ping < 80 ? Colors.RIND : ping < 180 ? Colors.LAMP : Colors.MELON;
            plate(ui, w, h, bg, pc);
            float ox = (w - chipW(ui, pingText(mc))) / 2;
            TabPanel.pingBars(ui, ox + 5, h / 2 + 3.5f, ping);
            ui.text(pingText(mc), ox + 19, h / 2, Font.TEXT, 7f, Colors.SNOW, 0);
        }

        float[] defaultPos(float sw, float sh, float w, float h) {
            return COORDS.defaultPos(sw, sh, w, h);
        }
    };

    public static final Element FPS = new Element("fps", "FPS") {
        boolean hasContent(MinecraftClient mc) {
            return true;
        }

        float[] size(Ui ui, MinecraftClient mc, boolean preview) {
            int fps = mc.getCurrentFps();
            return new float[]{12 + ui.measure(Integer.toString(fps), Font.DISPLAY, 6.6f) + 2.5f + ui.measure("FPS", Font.TEXT, 6.6f), CHIP_H};
        }

        void draw(Ui ui, MinecraftClient mc, float bg, boolean preview, float w, float h) {
            int fps = mc.getCurrentFps();
            int fc = fps >= 60 ? Colors.RIND : fps >= 30 ? Colors.LAMP : Colors.MELON;
            plate(ui, w, h, bg, fc);
            float ox = (w - size(ui, mc, preview)[0]) / 2;
            String num = Integer.toString(fps);
            ui.text(num, ox + 6, h / 2, Font.DISPLAY, 6.6f, fc, 0);
            ui.text("FPS", ox + 6 + ui.measure(num, Font.DISPLAY, 6.6f) + 2.5f, h / 2, Font.TEXT, 6.6f, Colors.MUTED, 0);
        }

        float[] defaultPos(float sw, float sh, float w, float h) {
            return COORDS.defaultPos(sw, sh, w, h);
        }
    };

    public static final Element SCOREBOARD = new Element("scoreboard", "Скорборд") {
        boolean hasContent(MinecraftClient mc) {
            return HudState.received;
        }

        float[] shrink() {
            return new float[]{Sidebar.SHRINK_W, Sidebar.SHRINK_H};
        }

        float[] size(Ui ui, MinecraftClient mc, boolean preview) {
            return Sidebar.size();
        }

        void draw(Ui ui, MinecraftClient mc, float bg, boolean preview, float w, float h) {
            Sidebar.draw(ui, mc, bg, w, h);
        }

        float[] defaultPos(float sw, float sh, float w, float h) {
            return new float[]{sw - w - 4, sh / 2f - h / 2 - 10};
        }
    };

    public static final List<Element> ALL = List.of(MONEY, COORDS, PING, FPS, SCOREBOARD);

    private static final ItemStack SLICE = new ItemStack(Items.MELON_SLICE);
    private static final Anim.Counter coinCounter = new Anim.Counter(0.8), sliceCounter = new Anim.Counter(0.8);
    static final float PILL_H = 20, CHIP_H = 14;



    // ================================================================= размещение

    /** Прямоугольник элемента на экране в GUI-пикселях: x, y, w, h, scale. */
    public static float[] rect(Element e, MinecraftClient mc, DrawContext ctx, boolean preview) {
        HudElem c = ClientConfig.hud(e.id);
        float s = Math.max(MIN_SCALE, Math.min(2f, c.scale));
        float[] sz = e.size(Ui.gui(ctx, s), mc, preview);
        float[] sk = e.shrink();
        float w = (sz[0] + Math.max(-sk[0], c.ew)) * s, h = (sz[1] + Math.max(-sk[1], c.eh)) * s;
        float sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
        float x, y;
        if (c.fx < 0 || c.fy < 0) {
            float[] d = e.defaultPos(sw, sh, w, h);
            x = d[0];
            y = d[1];
            // пинг и FPS по умолчанию встают в ряд справа от предыдущего окошка
            Element prev = e == PING ? COORDS : e == FPS ? PING : null;
            while (prev != null && !(ClientConfig.hud(prev.id).visible && (preview || prev.hasContent(mc)))) {
                prev = prev == PING ? COORDS : null;
            }
            if (prev != null) {
                float[] pr = rect(prev, mc, ctx, preview);
                HudElem pc = ClientConfig.hud(prev.id);
                if (pc.fx < 0 || pc.fy < 0 || prev != COORDS) {
                    x = pr[0] + pr[2] + 3;
                    y = pr[1] + (pr[3] - h) / 2;
                }
            }
        } else {
            x = c.fx * Math.max(0, sw - w);
            y = c.fy * Math.max(0, sh - h);
        }
        x = Math.max(0, Math.min(sw - w, x));
        y = Math.max(0, Math.min(sh - h, y));
        return new float[]{x, y, w, h, s, sz[0] - sk[0], sz[1] - sk[1], sz[0], sz[1]};
    }

    /** Рисует элемент на своём месте. alpha — общая прозрачность (в редакторе скрытые полупрозрачные). */
    public static float[] draw(Element e, MinecraftClient mc, DrawContext ctx, boolean preview, float alpha) {
        HudElem c = ClientConfig.hud(e.id);
        float[] r = rect(e, mc, ctx, preview);
        float s = r[4];
        Ui ui = Ui.gui(ctx, s);
        ui.begin();
        ui.setAlpha(alpha);
        ui.push();
        ui.translate(r[0] / s, r[1] / s);
        e.draw(ui, mc, Math.max(0, Math.min(1, c.bg)), preview, r[2] / s, r[3] / s);
        ui.pop();
        ui.setAlpha(1);
        ui.end();
        return r;
    }

    /** Обычный HUD: все видимые элементы с данными (кроме редактора — там он рисует сам). */
    public static void renderAll(DrawContext ctx, MinecraftClient mc) {
        if (mc.currentScreen instanceof HudEditorScreen) return;
        for (Element e : ALL) {
            if (e == SCOREBOARD) continue; // скорборд рисуется на месте ванильного (Sidebar)
            if (!ClientConfig.hud(e.id).visible || !e.hasContent(mc)) continue;
            draw(e, mc, ctx, false, 1);
        }
    }

    // ================================================================= рисование плашек

    private static String coins() {
        double v = ClientConfig.get().animations && HudState.coins != null ? coinCounter.get(HudState.coins) : (HudState.coins == null ? 0 : HudState.coins);
        return ArbuzHud.fmt(Math.round(v));
    }

    private static String slices() {
        double v = ClientConfig.get().animations && HudState.slices != null ? sliceCounter.get(HudState.slices) : (HudState.slices == null ? 0 : HudState.slices);
        return ArbuzHud.fmt(Math.round(v));
    }

    private static float pillW(Ui ui, String caption, String value) {
        return 24 + Math.max(ui.measure(value, Font.DISPLAY, 7.5f), ui.measure(caption, Font.TEXT, 5f)) + 8;
    }

    /**
     * Плашка валюты: значок в цветном кружке (монетка или долька), подпись и число,
     * неоновый контур цвета валюты, блик по верху. Возвращает ширину.
     */
    private static float pill(Ui ui, float x, ItemStack icon, String caption, String value, int accent, int fill, float bg, float extra, float h) {
        float w = pillW(ui, caption, value) + Math.max(0, extra);
        if (bg > 0.01f) {
            ui.shadow(x, 2, w, h, 6, Colors.alpha(0xFF060210, 0.45f * bg));
            ui.roundV(x, 0, w, h, 7, Colors.alpha(Colors.lerp(fill, 0xFF000000, 0.1f), 0.92f * bg), Colors.alpha(Colors.lerp(fill, 0xFF000000, 0.45f), 0.92f * bg));
            ui.outlineV(x, 0, w, h, 7, 0.8f, Colors.alpha(accent, 0.85f * bg), Colors.alpha(accent, 0.3f * bg));
            ui.outlineV(x + 1, 1, w - 2, h - 2, 6, 0.5f, Colors.alpha(0xFFFFFFFF, 0.14f * bg), 0x00FFFFFF);
        }
        // значок в кружке
        float cx = x + 10.5f, cy = h / 2;
        ui.glow(cx, cy, 11, 10, Colors.alpha(accent, 0.30f));
        ui.circle(cx, cy, 7.2f, Colors.alpha(Colors.lerp(accent, 0xFF000000, 0.55f), 0.95f));
        ui.ring(cx, cy, 7.2f, Colors.alpha(accent, 0.7f));
        if (icon != null) {
            ui.item(icon, cx - 5.5f, cy - 5.5f, 11);
        } else {
            ui.image(Ui.COIN, cx - 4.5f, cy - 4.5f, 9, 9, 0xFFFFFFFF);
        }
        ui.text(caption, x + 21, h / 2 - 4, Font.TEXT, 5f, Colors.alpha(Colors.lerp(accent, 0xFFFFFFFF, 0.45f), 0.85f), 0);
        ui.text(value, x + 21, h / 2 + 3.4f, Font.DISPLAY, 7.5f, Colors.SNOW, 0);
        return w;
    }

    /** Подложка маленького окошка: тёмное стекло, контур цвета accent сверху, блик. */
    private static void plate(Ui ui, float w, float h, float bg, int accent) {
        if (bg > 0.01f) {
            ui.shadow(0, 2, w, h, 5, Colors.alpha(0xFF060210, 0.38f * bg));
            ui.roundV(0, 0, w, h, 5, Colors.alpha(0xFF1D1726, 0.9f * bg), Colors.alpha(0xFF110D17, 0.9f * bg));
            ui.outlineV(0, 0, w, h, 5, 0.7f, Colors.alpha(accent, 0.6f * bg), Colors.alpha(accent, 0.12f * bg));
        }
    }

    private static String[] coordParts(MinecraftClient mc) {
        BlockPos p = mc.player == null ? BlockPos.ORIGIN : mc.player.getBlockPos();
        return new String[]{"X", " " + p.getX(), "   Y", " " + p.getY(), "   Z", " " + p.getZ()};
    }

    private static String pingText(MinecraftClient mc) {
        int ping = ping(mc);
        return (ping >= 0 ? ping : 0) + " мс";
    }

    private static float coordsW(Ui ui, MinecraftClient mc) {
        String[] parts = coordParts(mc);
        float w = 3;
        for (int i = 1; i < parts.length; i += 2) w += segW(ui, parts[i].trim()) + 2;
        return w + 1;
    }

    private static float segW(Ui ui, String v) {
        return 5 + ui.measure("X", Font.DISPLAY, 5.4f) + 3 + Math.max(ui.measure(v, Font.TEXT, 7f), 10) + 5;
    }

    /**
     * Координаты: три «клавиши» X / Y / Z — буква цвета оси со свечением, число,
     * снизу полоска того же цвета, как подсветка клавиатуры.
     */
    private static void coords(Ui ui, MinecraftClient mc, float bg, float w, float h) {
        String[] parts = coordParts(mc);
        int[] colors = {Colors.MELON, Colors.RIND, Colors.FROST};
        String[] axes = {"X", "Y", "Z"};
        plate(ui, w, h, bg, Theme.current().accent);
        float extra = Math.max(0, w - coordsW(ui, mc)) / 3;
        float cx = 3;
        for (int i = 0; i < 3; i++) {
            String v = parts[i * 2 + 1].trim();
            float sw = segW(ui, v) + extra;
            int c = colors[i];
            ui.round(cx, 2.5f, sw, h - 5, 3, Colors.alpha(c, 0.10f * Math.max(0.4f, bg)));
            ui.round(cx + 3, h - 3.6f, sw - 6, 1.1f, 0.55f, Colors.alpha(c, 0.85f));
            ui.glow(cx + 6, h / 2 - 0.5f, 5, 5, Colors.alpha(c, 0.25f));
            ui.text(axes[i], cx + 4, h / 2 - 0.5f, Font.DISPLAY, 5.4f, c, 0);
            ui.text(v, cx + 5 + ui.measure("X", Font.DISPLAY, 5.4f) + 3, h / 2 - 0.5f, Font.TEXT, 7f, Colors.SNOW, 0);
            cx += sw + 2;
        }
    }

    private static float chipW(Ui ui, String text) {
        return 19 + ui.measure(text, Font.TEXT, 7f) + 6;
    }

    private static String fpsText(MinecraftClient mc) {
        return mc.getCurrentFps() + " FPS";
    }

    static int ping(MinecraftClient mc) {
        if (mc.getNetworkHandler() == null || mc.player == null) return -1;
        PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return e == null ? -1 : e.getLatency();
    }

    static String seasonText() {
        return ServerState.season > 0 ? "сезон " + ServerState.season : "";
    }
}
