package fun.arbuzikland.client.hud;

import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.HudState;
import fun.arbuzikland.client.data.ServerState;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/**
 * Скорборд — в той же форме, что TAB: полупрозрачная панель, строки с картинками
 * (ранг, убийства, смерти, онлайн, до вайпа, FPS) и подвал с сайтом.
 * Монет, ломтиков, координат и пинга тут нет — они уже в HUD слева сверху.
 * Рисуется, когда сервер прислал arbuzik:hud (тогда плагин прячет ванильный sidebar); на других серверах — ванильный.
 */
public final class Sidebar {
    private Sidebar() {}

    private static final ItemStack I_RANK = new ItemStack(Items.NAME_TAG);
    private static final ItemStack I_KILLS = new ItemStack(Items.IRON_SWORD);
    private static final ItemStack I_DEATHS = new ItemStack(Items.SKELETON_SKULL);
    private static final ItemStack I_ONLINE = new ItemStack(Items.CAKE);
    private static final ItemStack I_WIPE = new ItemStack(Items.CLOCK);
    private static final ItemStack I_FPS = new ItemStack(Items.GLOWSTONE_DUST);

    static final float W = 116, ROW = 12, HEAD = 22, FOOT = 15, ROWS = 6;

    public static void render(DrawContext ctx, RenderTickCounter tick, HudElement orig) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!HudState.received) {
            orig.render(ctx, tick);
            return;
        }
        if (mc.player == null || mc.getNetworkHandler() == null || mc.getDebugHud().shouldShowDebugHud()
                || TabPanel.visible() || mc.currentScreen instanceof HudEditorScreen) return;
        if (!ClientConfig.hud(HudLayout.SCOREBOARD.id).visible) return;
        HudLayout.draw(HudLayout.SCOREBOARD, mc, ctx, false, 1);
    }

    static float[] size() {
        return new float[]{W, HEAD + 4 + ROWS * ROW + 4 + FOOT};
    }

    static void draw(Ui ui, MinecraftClient mc, float bg) {
        int online = mc.getNetworkHandler() == null ? 1 : mc.getNetworkHandler().getListedPlayerListEntries().size();
        int fps = mc.getCurrentFps();
        Object[][] rows = {
                {I_RANK, "Ранг", ServerState.rank, ServerState.rankColor},
                {I_KILLS, "Убийства", Integer.toString(HudState.seasonKills), Colors.MELON},
                {I_DEATHS, "Смерти", Integer.toString(HudState.seasonDeaths), Colors.MUTED},
                {I_ONLINE, "Онлайн", online + (HudState.maxPlayers > 0 ? " из " + HudState.maxPlayers : ""), Colors.RIND},
                {I_WIPE, "До вайпа", wipe(), Colors.LAMP_SOFT},
                {I_FPS, "FPS", Integer.toString(fps), fps >= 60 ? Colors.RIND : fps >= 30 ? Colors.LAMP : Colors.MELON},
        };
        float[] sz = size();
        float w = sz[0], h = sz[1];
        if (bg > 0.01f) {
            ui.shadow(0, 3, w, h, 10, Colors.alpha(0xFF060210, 0.33f * bg));
            ui.panel(0, 0, w, h, 7, Colors.alpha(0xFF120E18, 0.55f * bg), Colors.alpha(0xFFB58CD8, 0.28f * bg), 0.6f);
            ui.glow(24, 4, 60, 20, Colors.alpha(Colors.MELON, 0.10f * bg));
        }
        ui.image(Ui.LOGO, 5, 3, 16, 16, 0xFFFFFFFF);
        // при прозрачном фоне подкладываем тень под текст, чтобы читался на небе и снегу
        float sh = (1 - Math.min(1, bg)) * 0.75f;
        text(ui, "Arbuzik", 24, 11, Font.DISPLAY, 7.5f, Colors.SNOW, 0, sh);
        float aw = ui.measure("Arbuzik ", Font.DISPLAY, 7.5f);
        text(ui, "Land", 24 + aw, 11, Font.DISPLAY, 7.5f, Colors.MELON, 0, sh);
        ui.roundGradientH(6, HEAD - 0.5f, w - 12, 0.6f, 0.3f, Colors.alpha(Colors.MELON, 0.7f), Colors.alpha(Colors.LAMP, 0.5f));

        float ry = HEAD + 4;
        for (int i = 0; i < rows.length; i++) {
            if (i % 2 == 0 && bg > 0.01f) ui.round(4, ry + 0.5f, w - 8, ROW - 1, 3, Colors.alpha(0xFFFFECDC, 0.06f * bg));
            ui.item((ItemStack) rows[i][0], 6.5f, ry + 1.5f, 9);
            text(ui, (String) rows[i][1], 19, ry + ROW / 2, Font.TEXT, 6.2f, bg < 0.5f ? Colors.SNOW : Colors.MUTED, 0, sh);
            text(ui, (String) rows[i][2], w - 7, ry + ROW / 2, Font.DISPLAY, 5.8f, (Integer) rows[i][3], 1, sh);
            ry += ROW;
        }

        float fy = h - FOOT;
        ui.rect(6, fy, w - 12, 0.5f, Colors.alpha(0xFFB58CD8, 0.25f));
        String season = HudLayout.seasonText();
        String foot = season.isEmpty() ? "arbuzikland.fun" : season + "  ·  arbuzikland.fun";
        text(ui, foot, w / 2, fy + FOOT / 2 + 0.5f, Font.DISPLAY, 5.4f, Colors.LAMP, 0.5f, sh);
    }

    private static void text(Ui ui, String s, float x, float cy, Font f, float size, int col, float align, float shadow) {
        if (shadow > 0.02f) ui.text(s, x + 0.6f, cy + 0.6f, f, size, Colors.alpha(0xFF0A0610, shadow), align);
        ui.text(s, x, cy, f, size, col, align);
    }

    private static String wipe() {
        long at = ServerState.wipeAt;
        if (at <= 0) return "—";
        long min = Math.max(0, (at - System.currentTimeMillis()) / 60_000);
        long d = min / 1440, h = (min % 1440) / 60, m = min % 60;
        if (d > 0) return d + " д " + h + " ч";
        if (h > 0) return h + " ч " + m + " м";
        return m + " мин";
    }
}
