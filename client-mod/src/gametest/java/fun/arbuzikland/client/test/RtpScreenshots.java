package fun.arbuzikland.client.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.glfw.GLFW;

/**
 * Меню /rtp на настоящем сервере с ArbuzikLand_Rtp, BetterRTP и LuckPerms (ARBUZIK_RTP_SERVER=адрес): скриншоты и
 * проверка, что обычный телепорт переносит до 5000 блоков, а дальний без ранга закрыт. Нужны op при входе.
 */
public class RtpScreenshots implements FabricClientGameTest {
    private static final int NEAR = 20, FAR = 24, GO_NEAR = 47, GO_FAR = 51, INFO = 45;

    private ClientGameTestContext ctx;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String addr = System.getenv("ARBUZIK_RTP_SERVER");
        if (addr == null) return;
        this.ctx = ctx;
        ctx.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(4);
            mc.options.getMenuBackgroundBlurriness().setValue(0);
            mc.options.pauseOnLostFocus = false;
        });
        ctx.runOnClient(mc -> ConnectScreen.connect(new TitleScreen(), mc, ServerAddress.parse(addr),
                new ServerInfo("Arbuzik Land", addr, ServerInfo.ServerType.OTHER), false, null));
        ctx.waitFor(mc -> mc.world != null && mc.player != null && mc.currentScreen == null, 20 * 90);
        ctx.getInput().resizeWindow(1920, 1080);
        ctx.waitTicks(5);
        ctx.runOnClient(MinecraftClient::onResolutionChanged);
        sleep(3);
        String me = ctx.computeOnClient(mc -> mc.player.getName().getString());

        // админ видит оба портала; вместо него проверяем обычного игрока без ранга
        open();
        shot("ready", -1);
        check(lore(FAR).contains("прыгнуть"), "у админа дальний закрыт: " + lore(FAR));
        shot("far", FAR);
        shot("info", INFO);
        close();
        permission(me, "arbuzik.rtp.far", false);
        permission(me, "betterrtp.bypass.cooldown", false);
        permission(me, "betterrtp.bypass.delay", false);
        open();
        check(lore(FAR).contains("Воин"), "дальний открыт без ранга: " + lore(FAR));
        shot("locked", FAR);
        BlockPos home = pos();
        click(GO_FAR);
        click(FAR);
        check(ctx.computeOnClient(mc -> mc.currentScreen instanceof HandledScreen<?>), "закрытый портал закрыл окно");
        shot("near", NEAR);
        click(GO_NEAR);
        sleep(1.5);
        check(pos().equals(home), "перенесло без отсчёта");
        ctx.takeScreenshot("rtp-delay");
        waitJump(home);
        ctx.takeScreenshot("rtp-arrived");
        BlockPos at = pos();
        distance(at, 500, 5000);

        sleep(2);
        open();
        check(lore(NEAR).contains("остывает"), "нет отката: " + lore(NEAR));
        shot("wait", NEAR);
        close();

        // Воин
        permission(me, "arbuzik.rtp.far", true);
        permission(me, "betterrtp.bypass.cooldown", true);
        open();
        click(4 * 9 + 5);   // любое место портала — тоже кнопка
        waitJump(at);
        distance(pos(), 5000, 10000);

        ctx.runOnClient(mc -> {
            mc.world.disconnect(Text.literal("Готово"));
            mc.disconnect(new TitleScreen(), false);
        });
        ctx.waitFor(mc -> mc.world == null);
    }

    private BlockPos pos() {
        return ctx.computeOnClient(mc -> mc.player.getBlockPos());
    }

    private void waitJump(BlockPos from) {
        ctx.waitFor(mc -> mc.player != null && mc.player.getBlockPos().getSquaredDistance(from) > 100 * 100, 20 * 60);
        sleep(2);
    }

    /** Радиусы BetterRTP у квадрата считаются по дальней из двух осей. */
    private static void distance(BlockPos p, int min, int max) {
        int d = Math.max(Math.abs(p.getX()), Math.abs(p.getZ()));
        check(d >= min - 1 && d <= max + 1, "прилетели на " + d + " блоков, а ждали " + min + "–" + max);
    }

    private String lore(int slot) {
        return ctx.computeOnClient(mc -> {
            ItemStack it = mc.player.currentScreenHandler.getSlot(slot).getStack();
            StringBuilder s = new StringBuilder();
            it.getOrDefault(DataComponentTypes.LORE, LoreComponent.DEFAULT).lines().forEach(l -> s.append(l.getString()).append('\n'));
            return s.toString();
        });
    }

    private void open() {
        command("rtp");
        ctx.waitFor(mc -> mc.currentScreen instanceof HandledScreen<?> s && s.getTitle().getString().contains("Случайный телепорт"), 20 * 10);
        sleep(0.4);
    }

    private void close() {
        ctx.runOnClient(mc -> mc.player.closeHandledScreen());
        sleep(0.6);
    }

    private void command(String cmd) {
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand(cmd));
        sleep(0.25);
    }

    /** LuckPerms выполняет команды по одной: следующую сразу он отклонит. */
    private void permission(String who, String node, boolean value) {
        command("lp user " + who + " permission set " + node + " " + value);
        sleep(1);
    }

    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError("Телепорт: " + why);
    }

    private void click(int slot) {
        move(slot);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        sleep(0.35);
    }

    private void shot(String name, int slot) {
        ctx.runOnClient(mc -> {
            mc.getToastManager().clear();
            mc.inGameHud.getChatHud().clear(false);
        });
        move(slot);
        sleep(0.5);
        ctx.takeScreenshot("rtp-" + name);
    }

    /** Навести мышь на ячейку окна; -1 — убрать мышь в угол. */
    private void move(int slot) {
        double[] p = ctx.computeOnClient(mc -> {
            double k = mc.getWindow().getScaleFactor();
            int left = (mc.getWindow().getScaledWidth() - 176) / 2, top = (mc.getWindow().getScaledHeight() - 222) / 2;
            return slot < 0 ? new double[]{2, 2} : new double[]{(left + 16 + slot % 9 * 18) * k, (top + 26 + slot / 9 * 18) * k};
        });
        ctx.getInput().setCursorPos(p[0], p[1]);
        ctx.waitTick();
    }

    private void sleep(double seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) ctx.waitTick();
    }
}
