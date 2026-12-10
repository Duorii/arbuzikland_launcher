package fun.arbuzikland.client.hud;

import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.HudState;
import fun.arbuzikland.client.data.ServerState;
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

import java.time.Instant;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;

/**
 * Меню TAB одной панелью: слева игроки онлайн (голова, ник, ранг, пинг),
 * справа карточки «Самые опасные», «Твой день», «Друзья онлайн».
 * Ранги, убийства и друзья — из arbuzik:hud (плагин ArbuzikLand_Hud); без них карточки честно пустые.
 */
public final class TabPanel {
    private TabPanel() {}

    private static final ItemStack SWORD = new ItemStack(Items.IRON_SWORD);
    private static final ItemStack DAY = new ItemStack(Items.SWEET_BERRIES);
    private static final ItemStack FRIEND = new ItemStack(Items.MELON_SLICE);

    private static double openedAt = -1;

    /** Открыт ли TAB прямо сейчас (HUD прячет плашки слева сверху, чтобы не мешали). */
    public static boolean visible() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.options != null && mc.options.playerListKey.isPressed();
    }
    private static double closedAt = -1;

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
        if (pressed) p = animated() ? Anim.clamp01((float) ((now - openedAt) / 0.22)) : 1;
        else if (closedAt >= 0 && animated()) p = 1 - Anim.clamp01((float) ((now - closedAt) / 0.14));
        else p = 0;
        if (p <= 0.001f) return;

        ctx.createNewRootLayer();
        // макет 500×290, ужимаем под окно: сверху отступ, снизу хотбар с сердцами остаются видны
        float gsw = ctx.getScaledWindowWidth(), gsh = ctx.getScaledWindowHeight();
        float k = Math.min(1.25f, Math.min((gsw - 16) / 500f, (gsh - 10 - 52) / 290f));
        Ui ui = Ui.gui(ctx, k);
        ui.begin();
        float sw = gsw / k;
        float w = 500, h = 290;
        float x = (sw - w) / 2, y = 10 / k;
        float e = Anim.ease(p);
        ui.setAlpha(e);
        ui.push();
        ui.translate(0, -8 * (1 - e));
        ui.scaleAt(0.97f + 0.03f * (pressed && animated() ? Anim.spring(p) : e), x + w / 2, y);

        ui.shadow(x, y + 6, w, h, 22, 0xAA060210);
        ui.panel(x, y, w, h, 12, 0xF0151019, Colors.alpha(0xFFB58CD8, 0.25f), 0.75f);
        ui.glow(x + 60, y, 160, 50, Colors.alpha(Colors.MELON, 0.10f));
        ui.glow(x + w - 40, y + h, 160, 60, Colors.alpha(Colors.LAMP, 0.07f));

        // шапка: логотип, название, онлайн
        List<PlayerListEntry> list = mc.getNetworkHandler().getListedPlayerListEntries().stream()
                .sorted(Comparator.<PlayerListEntry>comparingInt(en -> {
                    HudState.PlayerInfo pi = HudState.player(name(en));
                    return pi == null ? 0 : -pi.order();
                }).thenComparing(en -> name(en).toLowerCase()))
                .toList();
        ui.image(Ui.LOGO, x + 12, y + 9, 20, 20, 0xFFFFFFFF);
        ui.text("Arbuzik", x + 38, y + 19, Font.DISPLAY, 11, Colors.SNOW, 0);
        float aw = ui.measure("Arbuzik ", Font.DISPLAY, 11);
        ui.text("Land", x + 38 + aw, y + 19, Font.DISPLAY, 11, Colors.LAMP, 0);
        String online = list.size() + " " + plural(list.size(), "игрок", "игрока", "игроков") + " в сети";
        float ow = ui.measure(online, Font.TEXT, 7) + 18;
        ui.panel(x + w - 12 - ow, y + 11, ow, 16, 8, 0xFF1D2A22, Colors.alpha(Colors.RIND, 0.45f), 0.75f);
        ui.circle(x + w - 12 - ow + 8, y + 19, 2, Colors.RIND);
        ui.text(online, x + w - 12 - ow + 13, y + 19, Font.TEXT, 7, Colors.RIND, 0);
        if (ServerState.season > 0) {
            String se = "сезон " + ServerState.season;
            float sew = ui.measure(se, Font.TEXT, 7) + 14;
            ui.round(x + w - 18 - ow - sew, y + 11, sew, 16, 8, Colors.alpha(Colors.LAMP, 0.14f));
            ui.text(se, x + w - 18 - ow - sew / 2, y + 19, Font.TEXT, 7, Colors.LAMP, 0.5f);
        }
        ui.rect(x + 12, y + 36, w - 24, 0.5f, Colors.LINE);

        // колонки
        float gap = 10, cy = y + 44, ch = h - 44 - 10;
        float rw = Math.min(190, w * 0.42f);
        float lw = w - 24 - gap - rw;
        drawPlayers(ui, mc, list, x + 12, cy, lw, ch);
        drawCards(ui, mc, x + 12 + lw + gap, cy, rw, ch);

        ui.pop();
        ui.setAlpha(1);
        ui.end();
    }

    private static String name(PlayerListEntry e) {
        return e.getProfile().name();
    }

    // ----------------------------------------------------------------- игроки

    private static void drawPlayers(Ui ui, MinecraftClient mc, List<PlayerListEntry> list, float x, float y, float w, float h) {
        ui.panel(x, y, w, h, 9, 0xFF1A1522, Colors.LINE_2, 0.75f);
        ui.text("Игроки", x + 10, y + 11, Font.DISPLAY, 8, Colors.SNOW, 0);
        float rowH = 15;
        int cols = w > 300 && list.size() > (int) ((h - 24) / rowH) ? 2 : 1;
        float colW = (w - 12 - (cols - 1) * 6) / cols;
        int perCol = Math.max(1, (int) ((h - 26) / rowH));
        int max = perCol * cols;
        String me = mc.player.getGameProfile().name();
        for (int i = 0; i < Math.min(list.size(), max); i++) {
            PlayerListEntry en = list.get(i);
            if (i == max - 1 && list.size() > max) {
                float rx = x + 6 + (i / perCol) * (colW + 6), ry = y + 22 + (i % perCol) * rowH;
                ui.text("и ещё " + (list.size() - max + 1), rx + 6, ry + rowH / 2, Font.TEXT, 7, Colors.DIM, 0);
                break;
            }
            float rx = x + 6 + (i / perCol) * (colW + 6), ry = y + 22 + (i % perCol) * rowH;
            String n = name(en);
            boolean isMe = n.equals(me);
            HudState.PlayerInfo pi = HudState.player(n);
            if (isMe) ui.round(rx, ry + 0.5f, colW, rowH - 1, 5, Colors.alpha(Colors.LAMP, 0.10f));
            else if (i % 2 == 0) ui.round(rx, ry + 0.5f, colW, rowH - 1, 5, 0x0AFFECDC);
            // голова (вне матрицы Ui — переводим в координаты GUI)
            int hx = Math.round(rx + 4), hy = Math.round(ry + 3.5f);
            PlayerSkinDrawer.draw(ui.ctx, en.getSkinTextures(), hx, hy, 8);
            float tx = rx + 16;
            int nameColor = isMe ? Colors.LAMP_SOFT : Colors.SNOW;
            ui.text(n, tx, ry + rowH / 2, Font.TEXT, 7, nameColor, 0);
            float nx = tx + ui.measure(n, Font.TEXT, 7) + 4;
            if (pi != null && pi.friend()) {
                ui.item(FRIEND, nx, ry + 3.5f, 8);
                nx += 10;
            }
            // пинг справа, ранг перед ним
            int lat = en.getLatency();
            float px = rx + colW - 6;
            int bars = lat < 0 ? 0 : lat < 80 ? 4 : lat < 150 ? 3 : lat < 300 ? 2 : 1;
            int pc = bars >= 4 ? Colors.RIND : bars == 3 ? Colors.LAMP_SOFT : bars == 2 ? Colors.LAMP : Colors.MELON;
            for (int b = 0; b < 4; b++) {
                float bh = 2 + b * 1.4f;
                ui.round(px - 12 + b * 3, ry + rowH / 2 + 3.2f - bh, 2, bh, 0.8f, b < bars ? pc : 0x33FFECDC);
            }
            if (pi != null && pi.rank() != null) {
                float rkw = ui.measure(pi.rank(), Font.TEXT, 6) + 8;
                float rkx = px - 18 - rkw;
                if (rkx > nx) {
                    ui.panel(rkx, ry + 3, rkw, rowH - 6, 4.5f, Colors.lerp(0xFF1C1628, pi.rankColor(), 0.2f), Colors.alpha(pi.rankColor(), 0.6f), 0.5f);
                    ui.text(pi.rank(), rkx + rkw / 2, ry + rowH / 2, Font.TEXT, 6, Colors.lerp(pi.rankColor(), 0xFFFFFFFF, 0.3f), 0.5f);
                }
            }
        }
    }

    // ----------------------------------------------------------------- карточки

    private static void drawCards(Ui ui, MinecraftClient mc, float x, float y, float w, float h) {
        float g = 6;
        float h1 = (h - 2 * g) * 0.31f, h2 = (h - 2 * g) * 0.38f, h3 = h - 2 * g - h1 - h2;

        // Самые опасные
        cardHead(ui, x, y, w, h1, SWORD, Colors.MELON, "Самые опасные", "Убийства за сегодня");
        String chip = "до " + resetClock();
        float cw = ui.measure(chip, Font.TEXT, 6) + 10;
        ui.panel(x + w - 8 - cw, y + 8, cw, 11, 5.5f, 0xFF1F1A28, Colors.LINE_2, 0.5f);
        ui.text(chip, x + w - 8 - cw / 2, y + 13.5f, Font.TEXT, 6, Colors.MUTED, 0.5f);
        List<HudState.Danger> d = HudState.dangerous;
        if (d.isEmpty()) {
            ui.text("Сегодня пока тихо", x + w / 2, y + 30 + (h1 - 30) / 2, Font.TEXT, 7, Colors.DIM, 0.5f);
        } else {
            float ry = y + 30;
            for (int i = 0; i < d.size() && ry + 9 < y + h1 - 3; i++) {
                HudState.Danger dg = d.get(i);
                int pc = i == 0 ? Colors.LAMP : i == 1 ? 0xFFD7D2E0 : i == 2 ? 0xFFE0A070 : Colors.DIM;
                ui.text((i + 1) + ".", x + 10, ry + 4, Font.DISPLAY, 6, pc, 0);
                ui.text(dg.name(), x + 22, ry + 4, Font.TEXT, 7, Colors.SNOW, 0);
                ui.text(Integer.toString(dg.kills()), x + w - 10, ry + 4, Font.DISPLAY, 6.5f, Colors.MELON, 1);
                ry += 10;
            }
        }

        // Твой день
        float y2 = y + h1 + g;
        cardHead(ui, x, y2, w, h2, DAY, Colors.LAMP, "Твой день", "Сегодня · за сезон: " + HudState.seasonKills + "/" + HudState.seasonDeaths);
        int k = HudState.todayKills, de = HudState.todayDeaths;
        String kd = de == 0 ? (k == 0 ? "0.0" : String.format("%.1f", (double) k)) : String.format("%.1f", k / (double) de);
        kd = kd.replace(',', '.');
        String[] lbl = {"УБИЙСТВА", "СМЕРТИ", "K/D"};
        String[] val = {Integer.toString(k), Integer.toString(de), kd};
        float tg = 4, tw = (w - 16 - 2 * tg) / 3, ty = y2 + 30, th = h2 - 30 - 7;
        for (int i = 0; i < 3; i++) {
            float tx = x + 8 + i * (tw + tg);
            boolean accent = i == 2;
            ui.panel(tx, ty, tw, th, 6, accent ? 0xFF2A2140 : 0xFF1F1A28, accent ? Colors.alpha(0xFFB58CD8, 0.6f) : Colors.LINE_2, 0.6f);
            ui.text(lbl[i], tx + 6, ty + 8, Font.TEXT, 5.2f, Colors.MUTED, 0);
            ui.text(val[i], tx + 6, ty + th - 9, Font.DISPLAY, 10, accent ? 0xFFD9C2F5 : Colors.SNOW, 0);
        }

        // Друзья онлайн
        float y3 = y2 + h2 + g;
        List<HudState.Friend> fr = HudState.friends.stream().filter(HudState.Friend::online).toList();
        cardHead(ui, x, y3, w, h3, FRIEND, Colors.RIND, "Друзья онлайн", fr.size() + " в сети"
                + (HudState.friendRequests.isEmpty() ? "" : " · заявок: " + HudState.friendRequests.size()));
        if (fr.isEmpty()) {
            ui.text("Пригласи друга — вместе веселее", x + w / 2, y3 + 30 + (h3 - 30) / 2, Font.TEXT, 6.5f, Colors.DIM, 0.5f);
        } else {
            float fx = x + 10, fy = y3 + 31;
            for (HudState.Friend f : fr) {
                float fw = ui.measure(f.name(), Font.TEXT, 6.5f) + 14;
                if (fx + fw > x + w - 8) {
                    fx = x + 10;
                    fy += 13;
                    if (fy + 11 > y3 + h3 - 3) break;
                }
                ui.panel(fx, fy, fw, 11, 5.5f, 0xFF1D2A22, Colors.alpha(Colors.RIND, 0.4f), 0.5f);
                ui.circle(fx + 5, fy + 5.5f, 1.6f, Colors.RIND);
                ui.text(f.name(), fx + 9, fy + 5.5f, Font.TEXT, 6.5f, Colors.SNOW, 0);
                fx += fw + 4;
            }
        }
    }

    private static void cardHead(Ui ui, float x, float y, float w, float h, ItemStack icon, int accent, String title, String sub) {
        ui.panel(x, y, w, h, 9, 0xFF1A1522, Colors.LINE_2, 0.75f);
        ui.panel(x + 8, y + 7, 17, 17, 5, Colors.lerp(0xFF1C1628, accent, 0.2f), Colors.alpha(accent, 0.5f), 0.6f);
        ui.item(icon, x + 9.5f, y + 8.5f, 14);
        ui.text(title, x + 31, y + 12, Font.DISPLAY, 7.5f, Colors.SNOW, 0);
        ui.text(sub, x + 31, y + 21, Font.TEXT, 5.8f, Colors.MUTED, 0);
    }

    /** Когда обнулится «сегодня»: из todayResetAt, иначе полночь по местному времени. */
    private static String resetClock() {
        long at = HudState.todayResetAt;
        if (at <= 0) return "00:00";
        var t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault());
        return String.format("%02d:%02d", t.getHour(), t.getMinute());
    }

    private static String plural(long n, String one, String few, String many) {
        long a = Math.abs(n) % 100, b = a % 10;
        if (a > 10 && a < 20) return many;
        if (b == 1) return one;
        if (b >= 2 && b <= 4) return few;
        return many;
    }
}
