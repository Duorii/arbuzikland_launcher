package fun.arbuzikland.client.hud;

import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.HudState;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;

/**
 * Меню TAB — одна полупрозрачная таблица:
 * шапка (логотип, название, «Онлайн: X из Y | TPS | время»), две колонки игроков
 * (бейдж ранга, голова, ник, пинг цветом) и подвал с девизами сервера.
 * Ранги — из arbuzik:hud (плагин ArbuzikLand_Hud), без них у всех «Игрок».
 */
public final class TabPanel {
    private TabPanel() {}

    private static final ItemStack FRIEND = new ItemStack(Items.MELON_SLICE);
    private static final int DEFAULT_RANK_COLOR = 0xFF9A8CA4;

    private static double openedAt = -1;
    private static double closedAt = -1;

    /** Открыт ли TAB прямо сейчас (HUD прячет плашки слева сверху, чтобы не мешали). */
    public static boolean visible() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.options != null && mc.options.playerListKey.isPressed();
    }

    private static boolean animated() {
        return ClientConfig.get().animations;
    }

    public static void render(DrawContext ctx, RenderTickCounter tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.getNetworkHandler() == null) return;
        boolean pressed = mc.options.playerListKey.isPressed();
        double now = Anim.now();
        if (pressed && openedAt < 0) {
            openedAt = now;
            closedAt = -1;
        } else if (!pressed && openedAt >= 0) {
            openedAt = -1;
            closedAt = now;
        }
        float p;
        if (pressed) p = animated() ? Anim.clamp01((float) ((now - openedAt) / 0.2)) : 1;
        else if (closedAt >= 0 && animated()) p = 1 - Anim.clamp01((float) ((now - closedAt) / 0.12));
        else p = 0;
        if (p <= 0.001f) return;

        List<PlayerListEntry> list = mc.getNetworkHandler().getListedPlayerListEntries().stream()
                .sorted(Comparator.<PlayerListEntry>comparingInt(en -> {
                    HudState.PlayerInfo pi = HudState.player(name(en));
                    return pi == null ? 0 : -pi.order();
                }).thenComparing(en -> name(en).toLowerCase()))
                .toList();

        // макет: ширина 400, высота по числу строк; ужимаем под окно
        float rowH = 13, colGap = 8;
        int rows = Math.max(4, Math.min(16, (list.size() + 1) / 2));
        float headH = 34, footH = 30;
        float w = 400, h = headH + 8 + rows * rowH + 8 + footH;
        float gsw = ctx.getScaledWindowWidth(), gsh = ctx.getScaledWindowHeight();
        float k = Math.min(1.3f, Math.min((gsw - 16) / w, (gsh - 14 - 52) / h));

        ctx.createNewRootLayer();
        Ui ui = Ui.gui(ctx, k);
        ui.begin();
        float sw = gsw / k;
        float x = (sw - w) / 2, y = 10 / k;
        float e = Anim.ease(p);
        ui.setAlpha(e);
        ui.push();
        ui.translate(0, -6 * (1 - e));

        // корпус: полупрозрачная сливовая ночь, тонкая рамка, свечение сверху
        ui.shadow(x, y + 5, w, h, 16, 0x88060210);
        ui.panel(x, y, w, h, 9, 0xB8120E18, Colors.alpha(0xFFB58CD8, 0.30f), 0.75f);
        ui.glow(x + 70, y + 4, 140, 34, Colors.alpha(Colors.MELON, 0.12f));
        ui.glow(x + w - 60, y + 4, 140, 34, Colors.alpha(Colors.LAMP, 0.08f));

        // шапка
        ui.image(Ui.LOGO, x + 9, y + 7, 20, 20, 0xFFFFFFFF);
        ui.text("Arbuzik", x + 35, y + 14, Font.DISPLAY, 10, Colors.SNOW, 0);
        float aw = ui.measure("Arbuzik ", Font.DISPLAY, 10);
        ui.text("Land", x + 35 + aw, y + 14, Font.DISPLAY, 10, Colors.MELON, 0);
        ui.text("Бесплатное выживание с 2023", x + 35, y + 25, Font.TEXT, 6, Colors.MUTED, 0);

        String online = "Онлайн: " + list.size() + (HudState.maxPlayers > 0 ? " из " + HudState.maxPlayers : "");
        String tps = "TPS: " + (HudState.tps >= 0 ? String.format("%.1f", Math.min(20, HudState.tps)).replace(',', '.') : "—");
        LocalTime t = LocalTime.now();
        String clock = String.format("%02d:%02d", t.getHour(), t.getMinute());
        float fs = 6.5f, sep = 9;
        float iw = ui.measure(online, Font.TEXT, fs) + ui.measure(tps, Font.TEXT, fs) + ui.measure(clock, Font.TEXT, fs) + sep * 2 + 16;
        float ix = x + w - 9 - iw, iy = y + 9, ih = 16;
        ui.panel(ix, iy, iw, ih, 5, 0x9A1C1626, Colors.alpha(0xFFB58CD8, 0.30f), 0.6f);
        float tx = ix + 8;
        ui.text(online, tx, iy + ih / 2, Font.TEXT, fs, Colors.SNOW, 0);
        tx += ui.measure(online, Font.TEXT, fs);
        ui.rect(tx + sep / 2, iy + 4, 0.5f, ih - 8, Colors.alpha(0xFFB58CD8, 0.5f));
        tx += sep;
        int tpsCol = HudState.tps < 0 ? Colors.MUTED : HudState.tps >= 18 ? Colors.RIND : HudState.tps >= 15 ? Colors.LAMP : Colors.MELON;
        ui.text(tps, tx, iy + ih / 2, Font.TEXT, fs, tpsCol, 0);
        tx += ui.measure(tps, Font.TEXT, fs);
        ui.rect(tx + sep / 2, iy + 4, 0.5f, ih - 8, Colors.alpha(0xFFB58CD8, 0.5f));
        tx += sep;
        ui.text(clock, tx, iy + ih / 2, Font.TEXT, fs, Colors.LAMP_SOFT, 0);
        ui.roundGradientH(x + 9, y + headH - 0.5f, w - 18, 0.75f, 0.375f, Colors.alpha(Colors.MELON, 0.7f), Colors.alpha(Colors.LAMP, 0.5f));

        // две колонки игроков
        float colW = (w - 18 - colGap) / 2;
        float ly = y + headH + 8;
        String me = mc.player.getGameProfile().name();
        int max = rows * 2;
        for (int i = 0; i < Math.min(list.size(), max); i++) {
            int col = i / rows, row = i % rows;
            float rx = x + 9 + col * (colW + colGap), ry = ly + row * rowH;
            if (i == max - 1 && list.size() > max) {
                ui.text("и ещё " + (list.size() - max + 1) + "…", rx + 6, ry + rowH / 2, Font.TEXT, 6.5f, Colors.DIM, 0);
                break;
            }
            row(ui, list.get(i), rx, ry, colW, rowH, me);
        }
        ui.rect(x + 9 + colW + colGap / 2, ly, 0.5f, rows * rowH, Colors.alpha(0xFFB58CD8, 0.18f));

        // подвал
        float fy = y + h - footH;
        ui.roundGradientH(x + 9, fy, w - 18, 0.75f, 0.375f, Colors.alpha(Colors.LAMP, 0.4f), Colors.alpha(Colors.MELON, 0.6f));
        String[] mottos = {"Честное выживание", "Вайп каждый месяц", "Донат не влияет на игру"};
        float total = 0;
        for (String m : mottos) total += ui.measure(m, Font.TEXT, 6) + 18;
        float mx = x + w / 2 - total / 2 + 9;
        for (String m : mottos) {
            ui.circle(mx - 5, fy + 9, 1.3f, Colors.RIND);
            ui.text(m, mx, fy + 9, Font.TEXT, 6, Colors.MUTED, 0);
            mx += ui.measure(m, Font.TEXT, 6) + 18;
        }
        String slogan = "ИГРАЙ  ·  ДРУЖИ  ·  РАСТИ";
        float slw = ui.measure(slogan, Font.DISPLAY, 6.5f);
        ui.round(x + w / 2 - slw / 2 - 30, fy + 21, 22, 0.75f, 0.375f, Colors.alpha(Colors.MELON, 0.6f));
        ui.round(x + w / 2 + slw / 2 + 8, fy + 21, 22, 0.75f, 0.375f, Colors.alpha(Colors.LAMP, 0.6f));
        ui.text(slogan, x + w / 2, fy + 21, Font.DISPLAY, 6.5f, Colors.LAMP, 0.5f);

        ui.pop();
        ui.setAlpha(1);
        ui.end();
    }

    private static void row(Ui ui, PlayerListEntry en, float rx, float ry, float colW, float rowH, String me) {
        String n = name(en);
        boolean isMe = n.equals(me);
        HudState.PlayerInfo pi = HudState.player(n);
        ui.round(rx, ry + 0.5f, colW, rowH - 1, 3.5f, isMe ? Colors.alpha(Colors.LAMP, 0.12f) : 0x12FFECDC);

        // бейдж ранга фиксированной ширины — ники выстраиваются в колонку
        String rank = pi != null && pi.rank() != null ? pi.rank() : "Игрок";
        int rc = pi != null && pi.rank() != null ? pi.rankColor() : DEFAULT_RANK_COLOR;
        float bw = 52, bh = rowH - 3.5f, bx = rx + 2, by = ry + 1.75f;
        ui.round(bx, by, bw, bh, 3, Colors.lerp(0xFF16111E, rc, 0.28f));
        ui.round(bx, by, 2, bh, 1, rc);
        String label = rank.toUpperCase();
        float ls = 5.4f;
        while (ls > 4.2f && ui.measure(label, Font.DISPLAY, ls) > bw - 8) ls -= 0.3f;
        ui.text(label, bx + 5, ry + rowH / 2, Font.DISPLAY, ls, Colors.lerp(rc, 0xFFFFFFFF, 0.35f), 0);

        // голова и ник
        float hx = bx + bw + 4;
        PlayerSkinDrawer.draw(ui.ctx, en.getSkinTextures(), Math.round(hx), Math.round(ry + 2.5f), 8);
        float nx = hx + 11;
        ui.text(n, nx, ry + rowH / 2, Font.TEXT, 6.8f, isMe ? Colors.LAMP_SOFT : Colors.SNOW, 0);
        if (pi != null && pi.friend()) {
            ui.item(FRIEND, nx + ui.measure(n, Font.TEXT, 6.8f) + 3, ry + 2.5f, 8);
        }

        // пинг числом, цветом
        int lat = en.getLatency();
        int pc = lat < 0 ? Colors.DIM : lat < 80 ? Colors.RIND : lat < 150 ? Colors.LAMP_SOFT : lat < 300 ? Colors.LAMP : Colors.MELON;
        ui.text(lat < 0 ? "—" : Integer.toString(lat), rx + colW - 4, ry + rowH / 2, Font.DISPLAY, 5.8f, pc, 1);
    }

    private static String name(PlayerListEntry e) {
        return e.getProfile().name();
    }
}
