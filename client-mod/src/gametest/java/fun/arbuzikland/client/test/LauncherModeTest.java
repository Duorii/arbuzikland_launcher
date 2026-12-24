package fun.arbuzikland.client.test;

import fun.arbuzikland.client.data.LauncherMode;
import fun.arbuzikland.client.screen.ServerScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.realms.gui.screen.RealmsMainScreen;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import java.util.function.Supplier;

/**
 * Игра из нашего лаунчера: ни главного меню, ни одиночки, ни чужих серверов, только ServerScreen с одной кнопкой.
 * Нужен настоящий сервер ARBUZIK_LOCK_TEST_SERVER, который кикает игрока через несколько секунд после первого входа
 * (это делает скрипт снаружи). Без переменной тест ничего не делает.
 */
public class LauncherModeTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        String addr = System.getenv("ARBUZIK_LOCK_TEST_SERVER");
        if (addr == null) return;
        ctx.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(4);
            mc.options.getMenuBackgroundBlurriness().setValue(0);
        });
        ctx.getInput().resizeWindow(1920, 1080);

        // 1. всё, что ведёт мимо сервера, превращается в наш экран
        ctx.runOnClient(mc -> LauncherMode.override(addr));
        replaced(ctx, "главное меню", TitleScreen::new);
        replaced(ctx, "закрытие экрана без мира", () -> null);
        replaced(ctx, "список серверов", () -> new MultiplayerScreen(null));
        replaced(ctx, "список миров", () -> new SelectWorldScreen(null));
        replaced(ctx, "Realms", () -> new RealmsMainScreen(null));
        waitReal(ctx, 1);
        ctx.takeScreenshot("server-start");

        // 2. чужой адрес не подключается
        ctx.runOnClient(mc -> ConnectScreen.connect(new TitleScreen(), mc, ServerAddress.parse("example.com"),
                new ServerInfo("Чужой", "example.com", ServerInfo.ServerType.OTHER), false, null));
        check(ctx.computeOnClient(mc -> mc.currentScreen instanceof ServerScreen), "подключение к чужому серверу не остановлено");

        // 3. сервер выключен
        ctx.runOnClient(mc -> {
            LauncherMode.override("localhost:1");
            mc.setScreen(new TitleScreen());
        });
        Screen before = ctx.computeOnClient(mc -> mc.currentScreen);
        clickButton(ctx);
        ctx.waitFor(mc -> mc.currentScreen instanceof ServerScreen && mc.currentScreen != before, 20 * 60);
        ctx.runOnClient(mc -> LauncherMode.override(addr));
        waitReal(ctx, 1);
        ctx.takeScreenshot("server-offline");

        // 4. кнопка подключает, сервер кикает, кнопка подключает снова
        clickButton(ctx);
        ctx.waitFor(mc -> mc.world != null && mc.player != null, 20 * 120);
        ctx.waitFor(mc -> mc.world == null && mc.currentScreen instanceof ServerScreen, 20 * 120);
        waitReal(ctx, 1);
        ctx.takeScreenshot("server-kicked");
        waitReal(ctx, 4); // Paper не пускает чаще раза в 4 секунды
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        ctx.waitFor(mc -> mc.world != null && mc.player != null && mc.currentScreen == null, 20 * 120);
        waitReal(ctx, 1);
        ctx.takeScreenshot("server-joined");
        ctx.runOnClient(mc -> mc.disconnect(Text.literal("Выход")));
        check(ctx.computeOnClient(mc -> mc.currentScreen instanceof ServerScreen), "после выхода с сервера не наш экран");

        // 5. длинная причина с цветами, маленькое окно
        Text ban = Text.literal("Ты забанен на Arbuzik Land\n\n").formatted(Formatting.RED, Formatting.BOLD)
                .append(Text.literal("Причина: гриф чужого привата и кража арбузов в особо крупных размерах, повторно, после предупреждения.\n"
                        + "Срок: 7 дней\nМодератор: _ontopia_\n\n").styled(s -> s.withBold(false).withColor(Formatting.WHITE)))
                .append(Text.literal("Не согласен? Напиши в поддержку на сайте").styled(s -> s.withBold(false).withColor(Formatting.YELLOW)));
        disconnected(ctx, ban);
        ctx.takeScreenshot("server-ban");
        ctx.getInput().resizeWindow(854, 480);
        waitReal(ctx, 0.5);
        ctx.takeScreenshot("server-ban-small");
        disconnected(ctx, Text.literal("Очень длинная причина. ".repeat(120)));
        ctx.takeScreenshot("server-huge");
        ctx.getInput().resizeWindow(1920, 1080);

        // 6. в чужом лаунчере всё как обычно
        ctx.runOnClient(mc -> {
            LauncherMode.override(null);
            mc.setScreen(new SelectWorldScreen(null));
        });
        // миров ещё нет, поэтому игра сразу предлагает создать новый
        check(ctx.computeOnClient(mc -> mc.currentScreen instanceof SelectWorldScreen || mc.currentScreen instanceof CreateWorldScreen),
                "без нашего лаунчера пропал список миров");
        ctx.runOnClient(mc -> mc.setScreen(new MultiplayerScreen(new TitleScreen())));
        check(ctx.computeOnClient(mc -> mc.currentScreen instanceof MultiplayerScreen), "без нашего лаунчера пропал список серверов");
        ctx.runOnClient(mc -> mc.setScreen(new TitleScreen()));
        check(ctx.computeOnClient(mc -> mc.currentScreen instanceof TitleScreen), "без нашего лаунчера пропало главное меню");
    }

    private static void replaced(ClientGameTestContext ctx, String what, Supplier<Screen> screen) {
        ctx.runOnClient(mc -> mc.setScreen(screen.get()));
        check(ctx.computeOnClient(mc -> mc.currentScreen instanceof ServerScreen), what + ": открылось вместо нашего экрана");
    }

    private static void disconnected(ClientGameTestContext ctx, Text reason) {
        ctx.runOnClient(mc -> mc.setScreen(new DisconnectedScreen(null, Text.translatable("disconnect.lost"), reason)));
        waitReal(ctx, 1);
    }

    private static void clickButton(ClientGameTestContext ctx) {
        waitReal(ctx, 1);
        double[] c = ctx.computeOnClient(mc -> {
            float[] b = ((ServerScreen) mc.currentScreen).buttonCenter();
            double k = mc.getWindow().getScaleFactor();
            return new double[]{b[0] * k, b[1] * k};
        });
        ctx.getInput().setCursorPos(c[0], c[1]);
        waitReal(ctx, 0.3);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    private static void check(boolean ok, String error) {
        if (!ok) throw new AssertionError(error);
    }

    private static void waitReal(ClientGameTestContext ctx, double seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) ctx.waitTick();
    }
}
