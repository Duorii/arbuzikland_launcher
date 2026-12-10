package fun.arbuzikland.client.hud;

import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.ClientConfig.HudElem;
import fun.arbuzikland.client.data.HudState;
import fun.arbuzikland.client.data.ServerState;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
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
 * Перемещаемые элементы HUD: монеты и ломтики, координаты с пингом, скорборд.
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
            if (HudState.coins != null || preview) w += pillW(ui, coins()) + 4;
            if (HudState.slices != null || preview) w += pillW(ui, slices()) + 4;
            return new float[]{Math.max(0, w - 4), 17};
        }

        void draw(Ui ui, MinecraftClient mc, float bg, boolean preview) {
            float x = 0;
            if (HudState.coins != null || preview) x += pill(ui, x, 0, null, coins(), Colors.LAMP, 0xFF2A2016, bg) + 4;
            if (HudState.slices != null || preview) pill(ui, x, 0, SLICE, slices(), Colors.MELON, 0xFF2C1820, bg);
        }

        float[] defaultPos(float sw, float sh, float w, float h) {
            return new float[]{6, 6};
        }
    };

    public static final Element COORDS = new Element("coords", "Координаты, пинг и FPS") {
        boolean hasContent(MinecraftClient mc) {
            return true;
        }

        float[] size(Ui ui, MinecraftClient mc, boolean preview) {
            return new float[]{coordsW(ui, mc), 13};
        }

        void draw(Ui ui, MinecraftClient mc, float bg, boolean preview) {
            coords(ui, mc, bg);
        }

        float[] defaultPos(float sw, float sh, float w, float h) {
            boolean money = HudState.coins != null || HudState.slices != null;
            return new float[]{6, money ? 26 : 6};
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

    public static final List<Element> ALL = List.of(MONEY, COORDS, SCOREBOARD);

    private static final ItemStack SLICE = new ItemStack(Items.MELON_SLICE);
    private static final Anim.Counter coinCounter = new Anim.Counter(0.8), sliceCounter = new Anim.Counter(0.8);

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

    private static float pillW(Ui ui, String value) {
        return 22 + ui.measure(value, Font.DISPLAY, 8.5f) + 8;
    }

    /** Плашка «иконка + число». Возвращает ширину. */
    private static float pill(Ui ui, float x, float y, ItemStack icon, String value, int accent, int fill, float bg) {
        float h = 17;
        float w = pillW(ui, value);
        if (bg > 0.01f) {
            ui.shadow(x, y + 2, w, h, 6, Colors.alpha(0xFF060210, 0.4f * bg));
            ui.panel(x, y, w, h, 6, Colors.alpha(fill, 0.86f * bg), Colors.alpha(accent, 0.55f * bg), 0.75f);
            ui.gradientRound(x + 0.75f, y + 0.75f, w - 1.5f, h / 2f, 5, Colors.alpha(accent, 0.16f * bg), Colors.alpha(accent, 0f));
        }
        ui.glow(x + 10, y + h / 2, 10, 8, Colors.alpha(accent, 0.30f));
        if (icon != null) {
            ui.item(icon, x + 3, y + 1.5f, 14);
        } else {
            // монетка: золотой круг с ободком и бликом
            float ccx = x + 10, ccy = y + h / 2;
            ui.circle(ccx, ccy + 0.6f, 5.6f, 0xFF8A5A12);
            ui.circle(ccx, ccy, 5.6f, 0xFFFFC44D);
            ui.circle(ccx, ccy, 4.1f, 0xFFE89A2C);
            ui.circle(ccx, ccy, 3.1f, 0xFFFFB83D);
            ui.circle(ccx - 1.6f, ccy - 1.8f, 1.1f, 0xCCFFF3C4);
        }
        ui.text(value, x + 21, y + h / 2, Font.DISPLAY, 8.5f, Colors.SNOW, 0);
        return w;
    }

    private static String[] coordParts(MinecraftClient mc) {
        BlockPos p = mc.player == null ? BlockPos.ORIGIN : mc.player.getBlockPos();
        return new String[]{"X", " " + p.getX(), "   Y", " " + p.getY(), "   Z", " " + p.getZ()};
    }

    private static String pingText(MinecraftClient mc) {
        int ping = ping(mc);
        return ping >= 0 ? ping + " мс" : "";
    }

    private static float coordsW(Ui ui, MinecraftClient mc) {
        float w = 8;
        for (String s : coordParts(mc)) w += ui.measure(s, Font.TEXT, 7f);
        String pt = pingText(mc);
        if (!pt.isEmpty()) w += 12 + ui.measure(pt, Font.TEXT, 7f);
        w += 12 + ui.measure(fpsText(mc), Font.TEXT, 7f);
        return w + 6;
    }

    private static void coords(Ui ui, MinecraftClient mc, float bg) {
        String[] parts = coordParts(mc);
        int[] colors = {Colors.MELON, Colors.SNOW, Colors.RIND, Colors.SNOW, Colors.FROST, Colors.SNOW};
        float size = 7f, w = coordsW(ui, mc), h = 13;
        if (bg > 0.01f) {
            ui.shadow(0, 2, w, h, 5, Colors.alpha(0xFF060210, 0.33f * bg));
            ui.panel(0, 0, w, h, 5, Colors.alpha(0xFF19141F, 0.84f * bg), Colors.alpha(0xFFFFECDC, 0.18f * bg), 0.75f);
        }
        float cx = 7;
        for (int i = 0; i < parts.length; i++) {
            ui.text(parts[i], cx, h / 2, Font.TEXT, size, colors[i], 0);
            cx += ui.measure(parts[i], Font.TEXT, size);
        }
        String pt = pingText(mc);
        if (!pt.isEmpty()) {
            int ping = ping(mc);
            cx += 5;
            ui.circle(cx + 1, h / 2, 1.3f, Colors.DIM);
            cx += 6;
            int pc = ping < 80 ? Colors.RIND : ping < 180 ? Colors.LAMP : Colors.MELON;
            ui.text(pt, cx, h / 2, Font.TEXT, size, pc, 0);
            cx += ui.measure(pt, Font.TEXT, size);
        }
        int fps = mc.getCurrentFps();
        cx += 5;
        ui.circle(cx + 1, h / 2, 1.3f, Colors.DIM);
        cx += 6;
        int fc = fps >= 60 ? Colors.RIND : fps >= 30 ? Colors.LAMP : Colors.MELON;
        ui.text(fpsText(mc), cx, h / 2, Font.TEXT, size, fc, 0);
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
