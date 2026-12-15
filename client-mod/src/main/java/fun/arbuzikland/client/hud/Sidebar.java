package fun.arbuzikland.client.hud;

import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.HudState;
import fun.arbuzikland.client.data.ServerState;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Theme;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;

/**
 * Скорборд в стиле TAB: тёмная панель с неоновым контуром цвета темы, листья по углам,
 * пиксельный логотип и три раздела: «Профиль» (ранг, убийства, смерти, баланс — монеты и ломтики),
 * «Сервер» (онлайн, сезон, до вайпа) и «Наш сайт». Режима игры нет — он один.
 * Рисуется, когда сервер прислал arbuzik:hud (тогда плагин прячет ванильный sidebar); на других серверах — ванильный.
 */
public final class Sidebar {
    private Sidebar() {}

    private static final ItemStack SLICE = new ItemStack(Items.MELON_SLICE);
    private static final Identifier I_USER = Ui.icon("user"), I_SERVER = Ui.icon("melon"), I_GLOBE = Ui.icon("globe");

    static final float W = 112, HEAD = 5, SEC = 11, ROW = 9, GAP = 4, PAD = 6;
    /** Текущие размеры: окно можно растянуть в редакторе HUD — ширина сдвигает значения, высота раздвигает строки. */
    private static float cw = W, crow = ROW, csec = SEC;
    /** Насколько скорборд можно сжать меньше содержимого в редакторе HUD. */
    static final float SHRINK_W = 20, SHRINK_H = 26;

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
        return new float[]{W, HEAD + (SEC + 5 * ROW) + GAP + (SEC + 3 * ROW) + GAP + (SEC + ROW) + PAD};
    }

    static void draw(Ui ui, MinecraftClient mc, float bg, float w, float h) {
        float extra = Math.max(-SHRINK_H, h - size()[1]) / 12f;
        cw = w;
        crow = ROW + extra;
        csec = SEC + extra;
        int acc = Theme.current().accent;
        double t = Anim.now();
        boolean anim = ClientConfig.get().animations;
        if (bg > 0.01f) {
            ui.shadow(0, 3, w, h, 10, Colors.alpha(0xFF060210, 0.4f * bg));
            ui.roundV(0, 0, w, h, 7, Colors.alpha(0xFF181220, 0.90f * bg), Colors.alpha(0xFF0E0B14, 0.92f * bg));
            ui.outline(-1, -1, w + 2, h + 2, 8, 1.3f, Colors.alpha(acc, 0.14f * bg));
            ui.outlineV(0, 0, w, h, 7, 0.8f, Colors.alpha(acc, 0.95f * bg), Colors.alpha(acc, 0.5f * bg));
            ui.glow(w / 2, 4, 50, 16, Colors.alpha(acc, 0.10f * bg));
            float sway = anim ? (float) Math.sin(t * 1.4) * 0.07f : 0;
            TabPanel.leaves(ui, 3, h - 3, 15, -1.9f - sway, false, bg);
            TabPanel.leaves(ui, w - 3, 3, 15, 0.3f + sway, true, bg);
        }
        // при прозрачном фоне тексту нужна тень, чтобы читался на небе и снегу
        float sh = (1 - Math.min(1, bg)) * 0.75f;

        float y = HEAD;
        // Профиль
        y = section(ui, I_USER, "Профиль", y, acc, 5, sh);
        String rankText = ServerState.rank == null ? "—" : ServerState.rank;
        if (Ui.rankBadgeAspect(ServerState.rankIcon) > 0) {
            // ранг картинкой-плашкой справа
            label(ui, "Ранг", y, sh);
            ui.rankBadge(ServerState.rankIcon, cw - PAD + 1, y + crow / 2, 9, 1);
            y += crow;
        } else {
            y = row(ui, "Ранг", rankText, ServerState.rankColor, y, sh);
        }
        y = row(ui, "Убийств", Integer.toString(HudState.seasonKills), Colors.RIND, y, sh);
        y = row(ui, "Смертей", Integer.toString(HudState.seasonDeaths), Colors.MELON, y, sh);
        // баланс в монетах, под ним — ломтики
        String coins = HudState.coins == null ? "—" : ArbuzHud.fmt(HudState.coins);
        String slices = HudState.slices == null ? "—" : ArbuzHud.fmt(HudState.slices);
        y = money(ui, "Баланс", coins, Colors.LAMP, null, y, sh);
        y = money(ui, "Ломтики", slices, 0xFFFF8FB0, SLICE, y, sh);
        y += GAP;

        // Сервер
        y = section(ui, I_SERVER, "Сервер", y, Colors.RIND, 3, sh);
        int online = mc.getNetworkHandler() == null ? 1 : TabPanel.entries(mc).size();
        y = row(ui, "Онлайн", Integer.toString(online), Colors.RIND, y, sh);
        y = row(ui, "Сезон", ServerState.season > 0 ? Integer.toString(ServerState.season) : "—", Colors.SNOW, y, sh);
        y = row(ui, "До вайпа", wipe(), Colors.LAMP_SOFT, y, sh);
        y += GAP;

        // Наш сайт
        y = section(ui, I_GLOBE, "Наш сайт", y, Colors.FROST, 1, sh);
        text(ui, "arbuzikland.fun", PAD + 6, y + crow / 2, Font.DISPLAY, 5.8f, Colors.RIND, 0, sh);
        float ew = ui.measure("arbuzikland.fun", Font.DISPLAY, 5.8f);
        ui.imageRotated(Ui.CHEVRON, PAD + 6 + ew + 5, y + crow / 2, 6, 0, Colors.alpha(Colors.RIND, 0.8f));
    }

    /** Заголовок раздела: иконка в цветном кружке, название, слева — вертикальная полоска на rows строк. */
    private static float section(Ui ui, Identifier icon, String title, float y, int color, int rows, float sh) {
        ui.circle(PAD + 3.5f, y + csec / 2, 4.2f, Colors.alpha(color, 0.22f));
        ui.image(icon, PAD, y + csec / 2 - 3.5f, 7, 7, color);
        text(ui, title, PAD + 10, y + csec / 2, Font.DISPLAY, 6, color, 0, sh);
        ui.roundGradientH(PAD + 10 + ui.measure(title, Font.DISPLAY, 6) + 4, y + csec / 2 - 0.3f, 30, 0.6f, 0.3f, Colors.alpha(color, 0.5f), Colors.alpha(color, 0));
        float barTop = y + csec, barH = rows * crow - 2;
        ui.gradientV(PAD + 3, barTop, 1, barH, Colors.alpha(color, 0.7f), Colors.alpha(color, 0.05f));
        return y + csec;
    }

    /** Строка с суммой и значком валюты справа (монетка или долька). */
    private static float money(Ui ui, String label, String value, int color, ItemStack icon, float y, float sh) {
        label(ui, label, y, sh);
        float rx = cw - PAD - 7;
        if (icon != null) ui.item(icon, rx, y + crow / 2 - 3.5f, 7);
        else ui.image(Ui.COIN, rx + 0.5f, y + crow / 2 - 3, 6, 6, 0xFFFFFFFF);
        text(ui, value, rx - 2, y + crow / 2, Font.DISPLAY, 5.6f, color, 1, sh);
        return y + crow;
    }

    private static void label(Ui ui, String s, float y, float sh) {
        text(ui, s, PAD + 8, y + crow / 2, Font.TEXT, 6.2f, sh > 0.2f ? Colors.SNOW : Colors.MUTED, 0, sh);
    }

    private static float row(Ui ui, String label, String value, int color, float y, float sh) {
        label(ui, label, y, sh);
        text(ui, value, cw - PAD, y + crow / 2, Font.DISPLAY, 5.6f, color, 1, sh);
        return y + crow;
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
