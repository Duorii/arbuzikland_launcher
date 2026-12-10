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

    public abstract static class Element {
        public final String id, title;

        Element(String id, String title) {
            this.id = id;
            this.title = title;
        }

        /** Есть что показать (без данных сервера плашки монет нет). В редакторе показываем всегда. */
        abstract boolean hasContent(MinecraftClient mc);

        /** Размер в единицах при масштабе 1. */
        abstract float[] size(Ui ui, MinecraftClient mc, boolean preview);

        /** Рисует с левого верхнего угла (0, 0); bg — непрозрачность фона. */
        abstract void draw(Ui ui, MinecraftClient mc, float bg, boolean preview);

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

        void draw(Ui ui, MinecraftClient mc, float bg, boolean preview) {
            float x = 0;
            if (HudState.coins != null || preview) {
                x += pill(ui, x, null, "Монеты", coins(), Colors.LAMP, 0xFF2A2016, bg, coinDelta) + 4;
            }
            if (HudState.slices != null || preview) {
                pill(ui, x, SLICE, "Ломтики", slices(), 0xFFFF6F8E, 0xFF2C1820, bg, sliceDelta);
            }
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

        void draw(Ui ui, MinecraftClient mc, float bg, boolean preview) {
            coords(ui, mc, bg);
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

        void draw(Ui ui, MinecraftClient mc, float bg, boolean preview) {
            int ping = ping(mc);
            int pc = ping < 80 ? Colors.RIND : ping < 180 ? Colors.LAMP : Colors.MELON;
            float w = chipW(ui, pingText(mc));
            plate(ui, w, CHIP_H, bg, pc);
            TabPanel.pingBars(ui, 5, CHIP_H / 2 + 3.5f, ping);
            ui.text(pingText(mc), 19, CHIP_H / 2, Font.TEXT, 7f, Colors.SNOW, 0);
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
            return new float[]{chipW(ui, fpsText(mc)), CHIP_H};
        }

        void draw(Ui ui, MinecraftClient mc, float bg, boolean preview) {
            int fps = mc.getCurrentFps();
            int fc = fps >= 60 ? Colors.RIND : fps >= 30 ? Colors.LAMP : Colors.MELON;
            float w = chipW(ui, fpsText(mc));
            plate(ui, w, CHIP_H, bg, fc);
            fpsGraph(ui, 5, CHIP_H / 2 + 3.5f, fps);
            ui.text(fpsText(mc), 19, CHIP_H / 2, Font.TEXT, 7f, Colors.SNOW, 0);
        }

        float[] defaultPos(float sw, float sh, float w, float h) {
            return COORDS.defaultPos(sw, sh, w, h);
        }
    };

    public static final Element SCOREBOARD = new Element("scoreboard", "Скорборд") {
        boolean hasContent(MinecraftClient mc) {
            return HudState.received;
        }

        float[] size(Ui ui, MinecraftClient mc, boolean preview) {
            return Sidebar.size();
        }

        void draw(Ui ui, MinecraftClient mc, float bg, boolean preview) {
            Sidebar.draw(ui, mc, bg);
        }

        float[] defaultPos(float sw, float sh, float w, float h) {
            return new float[]{sw - w - 4, sh / 2f - h / 2 - 10};
        }
    };

    public static final List<Element> ALL = List.of(MONEY, COORDS, PING, FPS, SCOREBOARD);

    private static final ItemStack SLICE = new ItemStack(Items.MELON_SLICE);
    private static final Anim.Counter coinCounter = new Anim.Counter(0.8), sliceCounter = new Anim.Counter(0.8);
    static final float PILL_H = 20, CHIP_H = 14;

    /** «+N» над плашкой, когда монет или ломтиков стало больше: всплывает и тает. */
    static final class Delta {
        Long last;
        long amount;
        double at = -10;

        void track(Long v) {
            if (v != null && last != null && v > last) {
                amount = (Anim.now() - at < 1.4 ? amount : 0) + (v - last);
                at = Anim.now();
            }
            if (v != null) last = v;
        }
    }

    static final Delta coinDelta = new Delta(), sliceDelta = new Delta();
    private static final float[] fpsHist = new float[12];
    private static double fpsAt = 0;

    // ================================================================= размещение

    /** Прямоугольник элемента на экране в GUI-пикселях: x, y, w, h, scale. */
    public static float[] rect(Element e, MinecraftClient mc, DrawContext ctx, boolean preview) {
        HudElem c = ClientConfig.hud(e.id);
        float s = Math.max(0.5f, Math.min(2f, c.scale));
        float[] sz = e.size(Ui.gui(ctx, s), mc, preview);
        float w = sz[0] * s, h = sz[1] * s;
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
        return new float[]{x, y, w, h, s};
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
        e.draw(ui, mc, Math.max(0, Math.min(1, c.bg)), preview);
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
     * неоновый контур цвета валюты, блик по верху, «+N» при пополнении. Возвращает ширину.
     */
    private static float pill(Ui ui, float x, ItemStack icon, String caption, String value, int accent, int fill, float bg, Delta delta) {
        float h = PILL_H, w = pillW(ui, caption, value);
        delta.track(icon == null ? HudState.coins : HudState.slices);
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
        ui.text(caption, x + 21, 6, Font.TEXT, 5f, Colors.alpha(Colors.lerp(accent, 0xFFFFFFFF, 0.45f), 0.85f), 0);
        ui.text(value, x + 21, 13.4f, Font.DISPLAY, 7.5f, Colors.SNOW, 0);
        // «+N» всплывает справа над плашкой
        double age = Anim.now() - delta.at;
        if (age < 1.4 && ClientConfig.get().animations) {
            float a = (float) (age < 0.15 ? age / 0.15 : 1 - Math.max(0, (age - 0.8) / 0.6));
            float rise = Anim.ease((float) Math.min(1, age / 1.0)) * 2.5f;
            ui.text("+" + ArbuzHud.fmt(delta.amount), x + w - 5, 6.5f - rise, Font.DISPLAY, 6f, Colors.alpha(Colors.lerp(accent, 0xFFFFFFFF, 0.2f), a), 1);
        }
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
        float w = 4;
        for (int i = 1; i < parts.length; i += 2) w += 9 + ui.measure(parts[i].trim(), Font.TEXT, 7f) + 5;
        return w + 1;
    }

    /** Координаты: три буквы X/Y/Z в цветных квадратиках (цвета осей) и числа. */
    private static void coords(Ui ui, MinecraftClient mc, float bg) {
        String[] parts = coordParts(mc);
        int[] colors = {Colors.MELON, Colors.RIND, Colors.FROST};
        String[] axes = {"X", "Y", "Z"};
        float h = CHIP_H, w = coordsW(ui, mc);
        plate(ui, w, h, bg, Theme.current().accent);
        float cx = 4;
        for (int i = 0; i < 3; i++) {
            ui.round(cx, h / 2 - 3.6f, 7.2f, 7.2f, 2, colors[i]);
            ui.text(axes[i], cx + 3.6f, h / 2, Font.DISPLAY, 4.6f, 0xFF15101C, 0.5f);
            cx += 9;
            String v = parts[i * 2 + 1].trim();
            ui.text(v, cx, h / 2, Font.TEXT, 7f, Colors.SNOW, 0);
            cx += ui.measure(v, Font.TEXT, 7f) + 5;
        }
    }

    private static float chipW(Ui ui, String text) {
        return 19 + ui.measure(text, Font.TEXT, 7f) + 6;
    }

    /** Мини-график FPS за последние секунды (12 столбиков, нижний край по bottom). Ширина 11. */
    private static void fpsGraph(Ui ui, float x, float bottom, int fps) {
        double now = Anim.now();
        if (now - fpsAt > 0.4) {
            System.arraycopy(fpsHist, 1, fpsHist, 0, fpsHist.length - 1);
            fpsHist[fpsHist.length - 1] = fps;
            fpsAt = now;
        }
        for (int i = 0; i < fpsHist.length; i++) {
            float f = fpsHist[i];
            float bh = 1 + 6 * Math.min(1, f / 120f);
            int c = f >= 60 ? Colors.RIND : f >= 30 ? Colors.LAMP : Colors.MELON;
            ui.rect(x + i * 0.95f, bottom - bh, 0.7f, bh, Colors.alpha(c, 0.45f + 0.55f * i / (fpsHist.length - 1)));
        }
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
