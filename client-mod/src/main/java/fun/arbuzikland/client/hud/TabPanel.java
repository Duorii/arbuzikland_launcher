package fun.arbuzikland.client.hud;

import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.HudState;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Theme;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

import java.util.Comparator;
import java.util.List;

/**
 * Меню TAB в стиле сервера: тёмная панель с неоновой «коркой» (зелёный контур), листья по углам,
 * пиксельный логотип с долькой арбуза сверху, «Онлайн: X из Y», колонки игроков (голова, корона у лучшего,
 * ник цветом ранга, ранг, полоски пинга) и подвал «Спасибо, что играете на Arbuzik Land!».
 * Число колонок по онлайну: до 8 — одна, до 40 — две, дальше три. Ранги — из arbuzik:hud (плагин ArbuzikLand_Hud).
 */
public final class TabPanel {
    private TabPanel() {}

    private static final ItemStack SLICE = new ItemStack(Items.MELON_SLICE);
    private static final int PANEL_TOP = 0xF0131A19, PANEL_BOTTOM = 0xF20E0B14;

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
        if (pressed) p = animated() ? Anim.clamp01((float) ((now - openedAt) / 0.22)) : 1;
        else if (closedAt >= 0 && animated()) p = 1 - Anim.clamp01((float) ((now - closedAt) / 0.12));
        else p = 0;
        if (p <= 0.001f) return;
        double since = pressed && animated() ? now - openedAt : 10;

        List<PlayerListEntry> list = entries(mc).stream()
                .sorted(Comparator.<PlayerListEntry>comparingInt(en -> {
                    HudState.PlayerInfo pi = HudState.player(name(en));
                    return pi == null ? 0 : -pi.order();
                }).thenComparing(en -> name(en).toLowerCase()))
                .toList();

        int n = list.size();
        int cols = n <= 8 ? 1 : n <= 40 ? 2 : 3;
        float rowH = 15, colGap = 10, colW = 160, pad = 12;
        float gsw = ctx.getScaledWindowWidth(), gsh = ctx.getScaledWindowHeight();
        float w = cols * colW + (cols - 1) * colGap + pad * 2;
        if (cols == 1) w = Math.max(w, 200);
        float colW2 = cols == 1 ? w - pad * 2 : colW;

        // лучший игрок (наибольший order) получает корону
        int topOrder = 0;
        for (PlayerListEntry en : list) {
            HudState.PlayerInfo pi = HudState.player(name(en));
            if (pi != null) topOrder = Math.max(topOrder, pi.order());
        }

        float logoH = 60, headIn = 42, footH = 24;
        int rowsAll = Math.max(1, (n + cols - 1) / cols);
        // масштаб: не больше 1.25 и по ширине экрана; ужимаемся, чтобы влезли все строки, но не мельче 0.6
        float availH = gsh - 12 - 50;
        float k0 = Math.min(1.25f, (gsw - 16) / w);
        float hAll = headIn + rowsAll * rowH + 6 + footH + logoH / 2;
        float k = Math.max(Math.min(0.6f, k0), Math.min(k0, availH / hAll));
        int maxRows = Math.max(3, (int) ((availH / k - logoH / 2 - headIn - 6 - footH) / rowH));
        int rows = Math.min(rowsAll, maxRows);
        float h = headIn + rows * rowH + 6 + footH;

        ctx.createNewRootLayer();
        Ui ui = Ui.gui(ctx, k);
        ui.begin();
        float sw = gsw / k;
        float x = (sw - w) / 2, y = 8 / k + logoH / 2;
        float e = Anim.ease(p);
        double t = Anim.now();
        Theme th = Theme.current();
        int acc = th.accent;
        ui.setAlpha(e);
        ui.push();
        ui.scaleAt(0.965f + 0.035f * e, x + w / 2, y);
        ui.translate(0, -8 * (1 - e));

        // корпус: тёмная панель, неоновая зелёная «корка» с мягким свечением
        ui.shadow(x, y + 6, w, h, 18, 0x99060210);
        ui.roundV(x, y, w, h, 10, PANEL_TOP, PANEL_BOTTOM);
        float pulse = animated() ? 0.5f + 0.5f * (float) Math.sin(t * 2.2) : 0.6f;
        ui.outline(x - 2, y - 2, w + 4, h + 4, 12, 2.2f, Colors.alpha(Colors.RIND, 0.08f + 0.05f * pulse));
        ui.outline(x - 1, y - 1, w + 2, h + 2, 11, 1.4f, Colors.alpha(Colors.RIND, 0.16f + 0.06f * pulse));
        ui.outlineV(x, y, w, h, 10, 0.9f, Colors.alpha(Colors.RIND, 0.95f), Colors.alpha(Colors.RIND, 0.6f));
        ui.outlineV(x + 1.2f, y + 1.2f, w - 2.4f, h - 2.4f, 9, 0.6f, 0x22FFFFFF, 0x00FFFFFF);
        ui.glow(x + w / 2, y + 4, Math.min(160, w / 2), 30, Colors.alpha(acc, 0.10f));
        ui.glow(x + w / 2, y + h - 4, Math.min(160, w / 2), 24, Colors.alpha(Colors.RIND, 0.07f));

        // листья по углам и лоза у логотипа — чуть покачиваются
        float sway = animated() ? (float) Math.sin(t * 1.4) * 0.06f : 0;
        leaves(ui, x + 4, y + 4, 22, -0.3f + sway, false);
        leaves(ui, x + w - 4, y + 4, 22, 0.3f - sway, true);
        leaves(ui, x + 3, y + h - 3, 18, -1.9f - sway, false);
        leaves(ui, x + w - 3, y + h - 3, 18, 1.9f + sway, true);
        ui.image(Ui.VINE, x + w / 2 - 132, y - 5, 45, 12, 0xFFFFFFFF);
        ui.image(Ui.VINE_R, x + w / 2 + 132 - 45, y - 5, 45, 12, 0xFFFFFFFF);

        // снег падает по всей панели (за строками)
        if (animated() && ClientConfig.get().fxTabSnow) snow(ui, x + 3, y + 3, w - 6, h - 6, t);

        // логотип сервера над панелью (арбузный блок в шапке + «Arbuzik Land»), покачивается
        float bob = animated() ? (float) Math.sin(t * 2.0) * 1.2f : 0;
        float bw = 150, bh = bw / Ui.BRAND_ASPECT;
        float bx = x + w / 2 - bw / 2, by = y - bh * 0.62f + bob;
        ui.glow(x + w / 2, by + bh / 2, 90, 30, 0x88060210);
        ui.glow(bx + bw * 0.17f, by + bh * 0.6f, 26, 22, Colors.alpha(Colors.MELON, 0.25f));
        ui.image(Ui.BRAND, bx, by, bw, bh, 0xFFFFFFFF);

        // «● Онлайн: X из Y» с линиями по бокам
        String onl = "Онлайн: ";
        String cnt = Integer.toString(n);
        String max = HudState.maxPlayers > 0 ? " из " + HudState.maxPlayers : "";
        float fs = 7;
        float ow = ui.measure(onl, Font.TEXT, fs) + ui.measure(cnt, Font.DISPLAY, fs - 0.6f) + ui.measure(max, Font.TEXT, fs) + 10;
        float oy = y + headIn - 14, ox = x + w / 2 - ow / 2;
        float dot = animated() ? 0.5f + 0.5f * (float) Math.sin(t * 3.4) : 1;
        ui.glow(ox + 2.5f, oy, 6, 6, Colors.alpha(Colors.RIND, 0.25f + 0.3f * dot));
        ui.circle(ox + 2.5f, oy, 2.3f, Colors.RIND);
        float cx = ox + 10;
        ui.text(onl, cx, oy, Font.TEXT, fs, Colors.MUTED, 0);
        cx += ui.measure(onl, Font.TEXT, fs);
        ui.text(cnt, cx, oy, Font.DISPLAY, fs - 0.6f, Colors.RIND, 0);
        cx += ui.measure(cnt, Font.DISPLAY, fs - 0.6f);
        ui.text(max, cx, oy, Font.TEXT, fs, Colors.MUTED, 0);
        float lineW = Math.min(70, (w - ow) / 2 - 24);
        ui.roundGradientH(ox - 8 - lineW, oy - 0.4f, lineW, 0.8f, 0.4f, Colors.alpha(Colors.RIND, 0), Colors.alpha(Colors.RIND, 0.8f));
        ui.roundGradientH(ox + ow + 8, oy - 0.4f, lineW, 0.8f, 0.4f, Colors.alpha(Colors.RIND, 0.8f), Colors.alpha(Colors.RIND, 0));

        // колонки игроков; строки появляются лесенкой
        float ly0 = y + headIn;
        String me = mc.player.getGameProfile().name();
        int maxCells = rows * cols;
        boolean crownSlot = topOrder > 0;
        float a0 = ui.alpha();
        for (int i = 0; i < Math.min(n, maxCells); i++) {
            int col = i / rows, row = i % rows;
            float rx = x + pad + col * (colW2 + colGap), ry = ly0 + row * rowH;
            float rp = Anim.ease(Anim.clamp01((float) ((since - 0.04 - 0.018 * row - 0.04 * col) / 0.22)));
            ui.setAlpha(a0 * rp);
            ui.push();
            ui.translate(0, 4 * (1 - rp));
            if (i == maxCells - 1 && n > maxCells) {
                ui.round(rx, ry + 1, colW2, rowH - 2, 3.5f, 0x30000000);
                ui.text("и ещё " + (n - maxCells + 1) + "…", rx + colW2 / 2, ry + rowH / 2, Font.TEXT, 6.5f, Colors.DIM, 0.5f);
                ui.pop();
                break;
            }
            row(ui, list.get(i), rx, ry, colW2, rowH, me, topOrder, crownSlot, acc);
            ui.pop();
        }
        ui.setAlpha(a0);

        // подвал: «Спасибо, что играете на Arbuzik Land!» и дольки по краям
        float fy = y + h - footH / 2 - 1;
        String s1 = "Спасибо, что играете на ", s2 = "Arbuzik Land", s3 = "!";
        float f2 = 6.8f;
        float tw = ui.measure(s1, Font.TEXT, f2) + ui.measure(s2, Font.DISPLAY, f2 - 0.8f) + ui.measure(s3, Font.TEXT, f2);
        float fx = x + w / 2 - tw / 2;
        ui.text(s1, fx, fy, Font.TEXT, f2, Colors.SNOW, 0);
        fx += ui.measure(s1, Font.TEXT, f2);
        ui.text(s2, fx, fy, Font.DISPLAY, f2 - 0.8f, acc, 0);
        fx += ui.measure(s2, Font.DISPLAY, f2 - 0.8f);
        ui.text(s3, fx, fy, Font.TEXT, f2, Colors.SNOW, 0);
        float lw = Math.min(46, (w - tw) / 2 - 34);
        if (lw > 6) {
            ui.roundGradientH(x + w / 2 - tw / 2 - 8 - lw, fy - 0.4f, lw, 0.8f, 0.4f, Colors.alpha(Colors.RIND, 0), Colors.alpha(Colors.RIND, 0.7f));
            ui.roundGradientH(x + w / 2 + tw / 2 + 8, fy - 0.4f, lw, 0.8f, 0.4f, Colors.alpha(Colors.RIND, 0.7f), Colors.alpha(Colors.RIND, 0));
        }
        ui.hairline(x + 14, y + h - footH - 1, w - 28, 0.6f, Colors.alpha(Colors.RIND, 0.35f));

        ui.pop();
        ui.setAlpha(1);
        ui.end();
    }

    private static void row(Ui ui, PlayerListEntry en, float rx, float ry, float colW, float rowH, String me,
                            int topOrder, boolean crownSlot, int acc) {
        String n = name(en);
        boolean isMe = n.equals(me);
        HudState.PlayerInfo pi = HudState.player(n);
        float rh = rowH - 2, y0 = ry + 1, cy = ry + rowH / 2;
        ui.roundV(rx, y0, colW, rh, 3.5f, isMe ? Colors.lerp(0xFF262A2E, acc, 0.22f) : 0xFA262A2E, isMe ? Colors.lerp(0xFF1C1C24, acc, 0.12f) : 0xFA1C1C24);
        ui.outline(rx, y0, colW, rh, 3.5f, 0.5f, isMe ? Colors.alpha(acc, 0.55f) : 0x16FFFFFF);

        // голова игрока с тонкой рамкой
        float hx = rx + 3, hs = 9;
        ui.round(hx - 0.6f, cy - hs / 2 - 0.6f, hs + 1.2f, hs + 1.2f, 1.5f, 0x66000000);
        PlayerSkinDrawer.draw(ui.ctx, en.getSkinTextures(), Math.round(hx), Math.round(cy - hs / 2), Math.round(hs), Colors.alpha(0xFFFFFFFF, ui.alpha()));

        float nx = hx + hs + 4;
        boolean top = pi != null && topOrder > 0 && pi.order() == topOrder;
        if (crownSlot) {
            if (top) ui.image(Ui.CROWN, nx, cy - 3, 9, 6, 0xFFFFFFFF);
            nx += 12;
        }
        int nameCol = isMe ? Theme.current().soft
                : pi != null && pi.rank() != null ? Colors.lerp(pi.rankColor(), 0xFFFFFFFF, 0.3f) : Colors.SNOW;
        if (top) nameCol = Colors.lerp(Colors.RIND, 0xFFFFFFFF, 0.2f);
        ui.text(n, nx, cy, Font.TEXT, 7, nameCol, 0);
        float after = nx + ui.measure(n, Font.TEXT, 7) + 3;
        if (pi != null && pi.friend()) ui.item(SLICE, after, cy - 4, 8);

        // ранг мелко справа и полоски пинга
        float bx = rx + colW - 4 - 11;
        if (pi != null && pi.rank() != null) {
            String r = pi.rank().toUpperCase();
            float rs = 4.6f;
            float rw = ui.measure(r, Font.DISPLAY, rs);
            float bh = 8.5f, bw = bh * Ui.rankBadgeAspect(pi.rankIcon());
            if (bw > 0 && bx - bw - 4 > after + 6) {
                // рисованная плашка «значок + название»
                ui.rankBadge(pi.rankIcon(), bx - 3, cy, bh, 1);
            } else if (bx - rw - 4 > after + 10) {
                ui.text(r, bx - 4, cy, Font.DISPLAY, rs, Colors.alpha(Colors.lerp(pi.rankColor(), 0xFFFFFFFF, 0.25f), 0.85f), 1);
            }
        }
        pingBars(ui, bx, cy + 3.5f, en.getLatency());
    }

    /** Снежинки-пиксели: каждая падает со своей скоростью и покачивается, у краёв тает. */
    private static void snow(Ui ui, float x, float y, float w, float h, double t) {
        int count = Math.round(w * h / 1300f);
        for (int i = 0; i < count; i++) {
            float r1 = hash(i * 3 + 1), r2 = hash(i * 3 + 2), r3 = hash(i * 3 + 3);
            float speed = 9 + 14 * r3;
            float fy = (float) ((t * speed + r1 * h) % h);
            float fx = x + r2 * w + (float) Math.sin(t * (0.6 + r1) + i) * 4;
            if (fx < x + 1 || fx > x + w - 2) continue;
            float edge = Math.min(1, Math.min(fy, h - fy) / 12f);
            float sz = 0.8f + 1.0f * r3;
            ui.glow(fx, y + fy, sz * 2.2f, sz * 2.2f, Colors.alpha(0xFFF2F6FF, 0.18f * edge));
            ui.circle(fx, y + fy, sz, Colors.alpha(0xFFF2F6FF, (0.45f + 0.45f * r3) * edge));
        }
    }

    private static float hash(int n) {
        int x = n * 0x45d9f3b;
        x = ((x >>> 16) ^ x) * 0x45d9f3b;
        x = (x >>> 16) ^ x;
        return (x & 0xFFFF) / 65535f;
    }

    /** Пять полосок пинга, нижний край по y. Ширина 11. */
    static void pingBars(Ui ui, float x, float bottom, int lat) {
        int lit = lat < 0 ? 0 : lat < 60 ? 5 : lat < 120 ? 4 : lat < 200 ? 3 : lat < 400 ? 2 : 1;
        int c = lit >= 4 ? Colors.RIND : lit == 3 ? Colors.LAMP_SOFT : lit == 2 ? Colors.LAMP : Colors.MELON;
        for (int b = 0; b < 5; b++) {
            float bh = 2.2f + b * 1.2f;
            float bx = x + b * 2.2f;
            ui.round(bx, bottom - bh, 1.5f, bh, 0.5f, b < lit ? c : 0x38FFFFFF);
        }
    }

    /** Гроздь пиксельных листьев с центром в (cx, cy); mirror — отражение по горизонтали. */
    static void leaves(Ui ui, float cx, float cy, float size, float angle, boolean mirror) {
        leaves(ui, cx, cy, size, angle, mirror, 1);
    }

    static void leaves(Ui ui, float cx, float cy, float size, float angle, boolean mirror, float alpha) {
        ui.push();
        ui.translate(cx, cy);
        ui.m().rotate(angle);
        ui.image(mirror ? Ui.LEAVES_R : Ui.LEAVES, -size / 2, -size / 2, size, size, Colors.alpha(0xFFFFFFFF, alpha));
        ui.pop();
    }

    /** Только для скриншот-тестов: дополнительные «игроки» в списке. */
    public static volatile List<PlayerListEntry> demoEntries = null;

    static List<PlayerListEntry> entries(MinecraftClient mc) {
        List<PlayerListEntry> real = new java.util.ArrayList<>(mc.getNetworkHandler().getListedPlayerListEntries());
        if (demoEntries != null) real.addAll(demoEntries);
        return real;
    }

    private static String name(PlayerListEntry e) {
        return e.getProfile().name();
    }
}
