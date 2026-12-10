package fun.arbuzikland.client.hud;

import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.HudState;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.GameMode;

/**
 * Арбузный HUD поверх ванильного (через Fabric HudElementRegistry, без миксинов):
 * слева сверху — плашки монет и ломтиков, под ними координаты с пингом;
 * снизу — хотбар со скруглёнными ячейками, тонкая полоска опыта. Сердца и еда остаются ванильными.
 * Монеты и ломтики приходят от сервера (arbuzik:hud) и только показываются.
 */
public final class ArbuzHud {
    private ArbuzHud() {}

    private static final ItemStack SLICE = new ItemStack(Items.MELON_SLICE);

    private static final Anim.Spring selSpring = new Anim.Spring(0, 520, 34);
    private static final Anim.Spring xpSpring = new Anim.Spring(0, 160, 22);
    private static final Anim.Counter coinCounter = new Anim.Counter(0.8), sliceCounter = new Anim.Counter(0.8);
    private static boolean selInit;

    public static void register() {
        Identifier top = Identifier.of(ArbuzikClient.MOD_ID, "top_left");
        HudElementRegistry.attachElementAfter(VanillaHudElements.MISC_OVERLAYS, top, ArbuzHud::renderTopLeft);
        HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, orig -> (ctx, t) -> renderHotbar(ctx, t, orig));
        HudElementRegistry.replaceElement(VanillaHudElements.INFO_BAR, orig -> (ctx, t) -> renderInfoBar(ctx, t, orig));
        HudElementRegistry.replaceElement(VanillaHudElements.EXPERIENCE_LEVEL, orig -> (ctx, t) -> {
            if (!ownXpBar()) orig.render(ctx, t);
        });
        HudElementRegistry.replaceElement(VanillaHudElements.SCOREBOARD, orig -> (ctx, t) -> Sidebar.render(ctx, t, orig));
        HudElementRegistry.replaceElement(VanillaHudElements.PLAYER_LIST, orig -> TabPanel::render);
    }

    private static boolean animated() {
        return ClientConfig.get().animations;
    }

    private static boolean debugOpen(MinecraftClient mc) {
        return mc.getDebugHud().shouldShowDebugHud();
    }

    // ================================================================= слева сверху

    private static void renderTopLeft(DrawContext ctx, RenderTickCounter tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || debugOpen(mc) || TabPanel.visible()) return;
        Ui ui = Ui.gui(ctx);
        ui.begin();
        float x = 6, y = 6;
        float rowH = 0;
        if (HudState.coins != null) {
            double v = animated() ? coinCounter.get(HudState.coins) : HudState.coins;
            float w = pill(ui, x, y, null, fmt(Math.round(v)), Colors.LAMP, 0xFF2A2016);
            x += w + 4;
            rowH = 17;
        }
        if (HudState.slices != null) {
            double v = animated() ? sliceCounter.get(HudState.slices) : HudState.slices;
            pill(ui, x, y, SLICE, fmt(Math.round(v)), Colors.MELON, 0xFF2C1820);
            rowH = 17;
        }
        if (rowH > 0) y += rowH + 3;
        coords(ui, 6, y, mc);
        ui.end();
    }

    /** Плашка «иконка + число». Возвращает ширину. */
    private static float pill(Ui ui, float x, float y, ItemStack icon, String value, int accent, int fill) {
        float h = 17;
        float tw = ui.measure(value, Font.DISPLAY, 8.5f);
        float w = 22 + tw + 8;
        ui.shadow(x, y + 2, w, h, 6, 0x66060210);
        ui.panel(x, y, w, h, 6, Colors.alpha(fill, 0.86f), Colors.alpha(accent, 0.55f), 0.75f);
        ui.gradientRound(x + 0.75f, y + 0.75f, w - 1.5f, h / 2f, 5, Colors.alpha(accent, 0.16f), Colors.alpha(accent, 0f));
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

    private static void coords(Ui ui, float x, float y, MinecraftClient mc) {
        BlockPos p = mc.player.getBlockPos();
        String[] parts = {"X", " " + p.getX(), "   Y", " " + p.getY(), "   Z", " " + p.getZ()};
        int[] colors = {Colors.MELON, Colors.SNOW, Colors.RIND, Colors.SNOW, Colors.FROST, Colors.SNOW};
        int ping = ping(mc);
        String pingText = ping >= 0 ? ping + " мс" : "";
        float size = 7f;
        float w = 8;
        for (String s : parts) w += ui.measure(s, Font.TEXT, size);
        if (!pingText.isEmpty()) w += 12 + ui.measure(pingText, Font.TEXT, size);
        w += 6;
        float h = 13;
        ui.shadow(x, y + 2, w, h, 5, 0x55060210);
        ui.panel(x, y, w, h, 5, 0xD619141F, Colors.LINE_2, 0.75f);
        float cx = x + 7;
        for (int i = 0; i < parts.length; i++) {
            ui.text(parts[i], cx, y + h / 2, Font.TEXT, size, colors[i], 0);
            cx += ui.measure(parts[i], Font.TEXT, size);
        }
        if (!pingText.isEmpty()) {
            cx += 5;
            ui.circle(cx + 1, y + h / 2, 1.3f, Colors.DIM);
            cx += 6;
            int pc = ping < 80 ? Colors.RIND : ping < 180 ? Colors.LAMP : Colors.MELON;
            ui.text(pingText, cx, y + h / 2, Font.TEXT, size, pc, 0);
        }
    }

    private static int ping(MinecraftClient mc) {
        if (mc.getNetworkHandler() == null || mc.player == null) return -1;
        PlayerListEntry e = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return e == null ? -1 : e.getLatency();
    }

    // ================================================================= хотбар

    private static void renderHotbar(DrawContext ctx, RenderTickCounter tick, HudElement orig) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.interactionManager == null || mc.interactionManager.getCurrentGameMode() == GameMode.SPECTATOR
                || !(mc.getCameraEntity() instanceof PlayerEntity player)) {
            orig.render(ctx, tick);
            return;
        }
        int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
        float cx = sw / 2f;
        int sel = player.getInventory().getSelectedSlot();
        if (!selInit) {
            selSpring.snap(sel);
            selInit = true;
        }
        float s = animated() ? selSpring.update(sel) : sel;
        if (!animated()) selSpring.snap(sel);

        Ui ui = Ui.gui(ctx);
        ui.begin();
        float x0 = cx - 91, y = sh - 21;
        // подложка
        ui.shadow(x0 - 1, y + 1, 184, 21, 8, 0x77060210);
        ui.panel(x0 - 1.5f, y - 1.5f, 185, 23, 6, 0xC0130F1A, Colors.alpha(0xFFB58CD8, 0.22f), 0.75f);
        for (int i = 0; i < 9; i++) {
            float sx = x0 + i * 20 + 0.5f;
            boolean filled = !player.getInventory().getStack(i).isEmpty();
            ui.round(sx, y + 0.5f, 19, 19, 4.5f, filled ? 0xE6241C31 : 0xCC1C1626);
            ui.text(Integer.toString(i + 1), sx + 2.2f, y + 4, Font.TEXT, 4.6f, Colors.alpha(Colors.DIM, 0.85f), 0);
        }
        // выбранная ячейка — скользит пружиной
        float selX = x0 + s * 20 + 0.5f;
        ui.shadow(selX, y + 0.5f, 19, 19, 7, Colors.alpha(Colors.MELON, 0.55f));
        ui.round(selX - 1, y - 0.5f, 21, 21, 5.5f, Colors.MELON);
        ui.round(selX + 0.25f, y + 0.75f, 18.5f, 18.5f, 4.5f, 0xFF2E2140);
        ui.gradientRound(selX + 0.25f, y + 0.75f, 18.5f, 9, 4.5f, Colors.alpha(Colors.LAMP, 0.22f), Colors.alpha(Colors.LAMP, 0f));
        ui.text(Integer.toString(sel + 1), selX + 2.2f, y + 4, Font.TEXT, 4.6f, Colors.LAMP_SOFT, 0);
        ui.end();

        // предметы — ванильным способом, как в InGameHud
        int seed = 1;
        for (int i = 0; i < 9; i++) {
            item(ctx, mc, player, player.getInventory().getStack(i), (int) (cx - 90 + i * 20 + 2), sh - 19, tick, seed++);
        }
        ItemStack off = player.getOffHandStack();
        if (!off.isEmpty()) {
            boolean left = player.getMainArm().getOpposite() == Arm.LEFT;
            float ox = left ? x0 - 26 : x0 + 182 + 4;
            Ui u2 = Ui.gui(ctx);
            u2.begin();
            u2.panel(ox, y - 1.5f, 23, 23, 6, 0xC0130F1A, Colors.alpha(0xFFB58CD8, 0.22f), 0.75f);
            u2.end();
            item(ctx, mc, player, off, (int) (ox + 3.5f), sh - 19, tick, seed);
        }
    }

    private static void item(DrawContext ctx, MinecraftClient mc, PlayerEntity player, ItemStack stack, int x, int y, RenderTickCounter tick, int seed) {
        if (stack.isEmpty()) return;
        float f = stack.getBobbingAnimationTime() - tick.getTickProgress(false);
        if (f > 0) {
            float g = 1 + f / 5f;
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(x + 8, y + 12);
            ctx.getMatrices().scale(1 / g, (g + 1) / 2f);
            ctx.getMatrices().translate(-(x + 8), -(y + 12));
        }
        ctx.drawItem(player, stack, x, y, seed);
        if (f > 0) ctx.getMatrices().popMatrix();
        ctx.drawStackOverlay(mc.textRenderer, stack, x, y);
    }

    // ================================================================= опыт

    /** Своя полоска опыта рисуется, когда ванильная показала бы опыт (не прыжок лошади и не локатор игроков). */
    private static boolean ownXpBar() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.interactionManager == null) return false;
        if (!mc.interactionManager.hasExperienceBar()) return false;
        if (mc.player.getJumpingMount() != null) return false;
        return !mc.player.networkHandler.getWaypointHandler().hasWaypoint();
    }

    private static void renderInfoBar(DrawContext ctx, RenderTickCounter tick, HudElement orig) {
        if (!ownXpBar()) {
            orig.render(ctx, tick);
            return;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        int sw = ctx.getScaledWindowWidth(), sh = ctx.getScaledWindowHeight();
        float progress = mc.player.experienceProgress;
        float p = animated() ? xpSpring.update(progress) : progress;
        if (!animated()) xpSpring.snap(progress);
        if (p > progress + 0.5f) xpSpring.snap(progress); // новый уровень — без отката назад
        Ui ui = Ui.gui(ctx);
        ui.begin();
        float x = sw / 2f - 91, y = sh - 27.5f, w = 182, h = 3;
        ui.round(x, y, w, h, 1.5f, 0xB0130F1A);
        ui.round(x + 0.25f, y + 0.25f, w - 0.5f, h - 0.5f, 1.25f, 0x40B58CD8);
        float fw = Math.max(h, (w - 0.5f) * MathHelper.clamp(p, 0, 1));
        if (p > 0.002f) {
            ui.shadow(x, y, fw, h, 3, Colors.alpha(Colors.RIND, 0.35f));
            ui.roundGradientH(x + 0.25f, y + 0.25f, fw, h - 0.5f, 1.25f, Colors.RIND_DEEP, Colors.RIND);
        }
        int lvl = mc.player.experienceLevel;
        if (lvl > 0) {
            String s = Integer.toString(lvl);
            float tw = ui.measure(s, Font.DISPLAY, 6.5f) + 8;
            ui.panel(sw / 2f - tw / 2, y - 4.5f, tw, 10, 5, 0xF0161220, Colors.alpha(Colors.RIND, 0.7f), 0.75f);
            ui.text(s, sw / 2f, y + 0.5f, Font.DISPLAY, 6.5f, Colors.RIND, 0.5f);
        }
        ui.end();
    }

    // ================================================================= формат

    static String fmt(long n) {
        String s = Long.toString(Math.abs(n));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) b.append(' ');
            b.append(s.charAt(i));
        }
        return (n < 0 ? "-" : "") + b;
    }
}
