package fun.arbuzikland.client.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;

/**
 * Скриншоты плашек чата на настоящем сервере (ArbuzikLand_Chat + ArbuzikLand_PvP): приветствие при входе,
 * «+ ник» / «− ник» и карточки PvP. Клиент с модом подключается к ARBUZIK_WELCOME_SERVER; скрипт снаружи
 * делает клиента оператором и заводит бота, который заходит и выходит. Без переменной тест ничего не делает.
 */
public class WelcomeScreenshots implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        String addr = System.getenv("ARBUZIK_WELCOME_SERVER");
        if (addr == null) return;
        ctx.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(4);
            mc.options.getMenuBackgroundBlurriness().setValue(0);
            mc.options.getChatDelay().setValue(0.0);
        });
        ctx.getInput().resizeWindow(1920, 1080);
        ctx.runOnClient(mc -> ConnectScreen.connect(new TitleScreen(), mc, ServerAddress.parse(addr),
                new ServerInfo("Arbuzik Land", addr, ServerInfo.ServerType.OTHER), false, null));
        ctx.waitFor(mc -> mc.world != null && mc.player != null && mc.currentScreen == null, 20 * 60);

        // 1. приветствие и карточка «Защита новичка»
        waitReal(ctx, 8);
        shot(ctx, "welcome");
        // 2. бот заходит и выходит (его заводит скрипт снаружи)
        waitReal(ctx, 14);
        shot(ctx, "join-quit");
        // 3. снять защиту новичка: /pvp on два раза → «PvP ON»
        command(ctx, "pvp on");
        waitReal(ctx, 1);
        command(ctx, "pvp on");
        waitReal(ctx, 2);
        shot(ctx, "pvp-on");
        // 4. /pvp off → «PvP OFF» (клиент оператор — без отката)
        command(ctx, "pvp off");
        waitReal(ctx, 2);
        command(ctx, "pvp");
        waitReal(ctx, 2);
        shot(ctx, "pvp-off");

        ctx.runOnClient(mc -> mc.disconnect(new TitleScreen(), false));
        ctx.waitFor(mc -> mc.world == null, 20 * 30);
    }

    private static void command(ClientGameTestContext ctx, String cmd) {
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand(cmd));
    }

    private static void shot(ClientGameTestContext ctx, String name) {
        ctx.takeScreenshot(name);
        ctx.setScreen(() -> new ChatScreen("", false));
        waitReal(ctx, 0.5);
        ctx.takeScreenshot(name + "-open");
        ctx.setScreen(() -> null);
    }

    private static void waitReal(ClientGameTestContext ctx, double seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) ctx.waitTick();
    }
}
