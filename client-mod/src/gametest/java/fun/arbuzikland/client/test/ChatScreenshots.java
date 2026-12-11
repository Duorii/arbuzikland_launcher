package fun.arbuzikland.client.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;

/**
 * Скриншоты чата плагина ArbuzikLand_Chat на настоящем сервере: клиент с модом подключается к
 * ARBUZIK_CHAT_SERVER (например localhost:25566 — Purpur с плагином), а скрипт снаружи (боты + консоль)
 * пишет в чат и шлёт уведомления. Без переменной окружения тест ничего не делает.
 */
public class ChatScreenshots implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        String addr = System.getenv("ARBUZIK_CHAT_SERVER");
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
        // скрипт снаружи ждёт строку в логе сервера и отправляет сообщения; здесь просто ждём их
        int[] shots = {Integer.parseInt(System.getenv().getOrDefault("ARBUZIK_CHAT_SHOTS", "2"))};
        for (int i = 1; i <= shots[0]; i++) {
            waitReal(ctx, Double.parseDouble(System.getenv().getOrDefault("ARBUZIK_CHAT_WAIT", "25")));
            ctx.takeScreenshot("chat-" + i);
            ctx.setScreen(() -> new ChatScreen("", false));
            waitReal(ctx, 0.5);
            ctx.takeScreenshot("chat-" + i + "-open");
            ctx.setScreen(() -> null);
        }
        ctx.runOnClient(mc -> mc.disconnect(new TitleScreen(), false));
        ctx.waitFor(mc -> mc.world == null, 20 * 30);
    }

    private static void waitReal(ClientGameTestContext ctx, double seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) ctx.waitTick();
    }
}
