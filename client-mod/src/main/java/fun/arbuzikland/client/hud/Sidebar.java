package fun.arbuzikland.client.hud;

import fun.arbuzikland.client.data.HudState;
import fun.arbuzikland.client.data.ServerState;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.RenderTickCounter;

/**
 * Скорборд справа — в той же форме, что TAB: полупрозрачная панель с шапкой, строками «название — значение»
 * и подвалом с сайтом. Рисуется, когда сервер прислал arbuzik:hud (тогда плагин прячет ванильный sidebar);
 * на других серверах остаётся ванильный.
 */
public final class Sidebar {
    private Sidebar() {}

    public static void render(DrawContext ctx, RenderTickCounter tick, HudElement orig) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!HudState.received) {
            orig.render(ctx, tick);
            return;
        }
        if (mc.player == null || mc.getNetworkHandler() == null || mc.getDebugHud().shouldShowDebugHud() || TabPanel.visible()) return;

        String rank = ServerState.rank;
        String[][] rows = {
                {"Ранг", rank},
                {"Монеты", HudState.coins == null ? "—" : ArbuzHud.fmt(HudState.coins)},
                {"Ломтики", HudState.slices == null ? "—" : ArbuzHud.fmt(HudState.slices)},
                {"Убийства", HudState.todayKills + " / " + HudState.todayDeaths},
                {"Онлайн", mc.getNetworkHandler().getListedPlayerListEntries().size()
                        + (HudState.maxPlayers > 0 ? " из " + HudState.maxPlayers : "")},
                {"Пинг", ping(mc)},
                {"До вайпа", wipe()},
        };
        int[] colors = {ServerState.rankColor, Colors.LAMP, Colors.MELON, Colors.SNOW, Colors.RIND, pingColor(mc), Colors.LAMP_SOFT};

        Ui ui = Ui.gui(ctx);
        ui.begin();
        float w = 116, rowH = 11, headH = 22, footH = 15;
        float h = headH + 4 + rows.length * rowH + 4 + footH;
        float x = ctx.getScaledWindowWidth() - w - 4, y = ctx.getScaledWindowHeight() / 2f - h / 2 - 10;

        ui.shadow(x, y + 3, w, h, 10, 0x55060210);
        ui.panel(x, y, w, h, 7, 0x8C120E18, Colors.alpha(0xFFB58CD8, 0.28f), 0.6f);
        ui.glow(x + 24, y + 4, 60, 20, Colors.alpha(Colors.MELON, 0.10f));
        ui.image(Ui.LOGO, x + 6, y + 4, 14, 14, 0xFFFFFFFF);
        ui.text("Arbuzik", x + 24, y + 11, Font.DISPLAY, 7.5f, Colors.SNOW, 0);
        float aw = ui.measure("Arbuzik ", Font.DISPLAY, 7.5f);
        ui.text("Land", x + 24 + aw, y + 11, Font.DISPLAY, 7.5f, Colors.MELON, 0);
        ui.roundGradientH(x + 6, y + headH - 0.5f, w - 12, 0.6f, 0.3f, Colors.alpha(Colors.MELON, 0.7f), Colors.alpha(Colors.LAMP, 0.5f));

        float ry = y + headH + 4;
        for (int i = 0; i < rows.length; i++) {
            if (i % 2 == 0) ui.round(x + 4, ry + 0.5f, w - 8, rowH - 1, 3, 0x10FFECDC);
            ui.circle(x + 9, ry + rowH / 2, 1.2f, Colors.alpha(colors[i], 0.9f));
            ui.text(rows[i][0], x + 13, ry + rowH / 2, Font.TEXT, 6.2f, Colors.MUTED, 0);
            ui.text(rows[i][1], x + w - 7, ry + rowH / 2, Font.DISPLAY, 5.8f, colors[i], 1);
            ry += rowH;
        }

        float fy = y + h - footH;
        ui.rect(x + 6, fy, w - 12, 0.5f, Colors.alpha(0xFFB58CD8, 0.25f));
        String foot = ServerState.season > 0 ? "сезон " + ServerState.season + "  ·  arbuzikland.fun" : "arbuzikland.fun";
        ui.text(foot, x + w / 2, fy + footH / 2 + 0.5f, Font.DISPLAY, 5.4f, Colors.LAMP, 0.5f);
        ui.end();
    }

    private static int latency(MinecraftClient mc) {
        PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return e == null ? -1 : e.getLatency();
    }

    private static String ping(MinecraftClient mc) {
        int l = latency(mc);
        return l < 0 ? "—" : l + " мс";
    }

    private static int pingColor(MinecraftClient mc) {
        int l = latency(mc);
        return l < 0 ? Colors.DIM : l < 80 ? Colors.RIND : l < 150 ? Colors.LAMP_SOFT : l < 300 ? Colors.LAMP : Colors.MELON;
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
