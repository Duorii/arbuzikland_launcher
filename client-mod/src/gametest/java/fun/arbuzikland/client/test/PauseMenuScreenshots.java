package fun.arbuzikland.client.test;

import fun.arbuzikland.client.data.ServerState;
import fun.arbuzikland.client.screen.PauseScreen;
import fun.arbuzikland.client.ui.Anim;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import org.lwjgl.glfw.GLFW;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screen.GameMenuScreen;

import java.util.List;

/**
 * Запускает настоящий Minecraft, открывает меню паузы и сохраняет скриншоты
 * (build/run/clientGameTest/screenshots). В CI идёт под Xvfb.
 *
 * Скриншот «demo» — с примерными данными сервера (задания, награда, вайп), чтобы видеть
 * заполненный вид, пока серверного плагина нет. В игре такие данные пришлёт сервер.
 */
public class PauseMenuScreenshots implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            ctx.getInput().resizeWindow(1920, 1080);
            sp.getServer().runCommand("time set 13000");
            sp.getServer().runCommand("item replace entity @a armor.head with minecraft:iron_helmet");
            sp.getServer().runCommand("item replace entity @a armor.chest with minecraft:diamond_chestplate");
            sp.getServer().runCommand("item replace entity @a armor.feet with minecraft:golden_boots");
            sp.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:melon_slice");
            ctx.waitTicks(40);
            ctx.runOnClient(mc -> mc.getToastManager().clear());

            // 1. Пустое состояние: сервер ещё ничего не прислал
            ctx.setScreen(() -> new GameMenuScreen(true)); // миксин подменит на арбузное меню
            ctx.waitForScreen(PauseScreen.class);
            waitReal(ctx, 0.25);
            ctx.takeScreenshot("pause-opening");
            waitReal(ctx, 1.6);
            ctx.takeScreenshot("pause-empty");

            // 2. С данными (как пришлёт серверный плагин)
            ctx.runOnClient(mc -> {
                long now = System.currentTimeMillis();
                ServerState.season = 12;
                ServerState.wipeAt = now + 13L * 86_400_000L + 23L * 3_600_000L;
                ServerState.seasonStartAt = now - 17L * 86_400_000L;
                ServerState.voteOpen = true;
                ServerState.quests = List.of(
                        new ServerState.Quest("Собери 32 арбуза", 21, 32, "minecraft:melon_slice"),
                        new ServerState.Quest("Поймай 5 рыб", 5, 5, "minecraft:cod"),
                        new ServerState.Quest("Слепи снеговика", 0, 1, "minecraft:carved_pumpkin"));
                ServerState.reward = new ServerState.Reward("Ежедневный подарок", now + 22L * 3_600_000L + 37L * 60_000L, "minecraft:emerald");
                mc.setScreen(null);
            });
            ctx.waitTicks(2);
            ctx.setScreen(() -> new GameMenuScreen(true));
            ctx.waitForScreen(PauseScreen.class);
            waitReal(ctx, 1.8);
            ctx.takeScreenshot("pause-demo");

            // 3. Наведение на пункт меню и диалог выхода
            ctx.getInput().setCursorPos(300, 420);
            waitReal(ctx, 0.6);
            ctx.takeScreenshot("pause-hover");
            ctx.runOnClient(mc -> ((PauseScreen) mc.currentScreen).showExitDialog());
            waitReal(ctx, 0.8);
            ctx.takeScreenshot("pause-exit-dialog");
            ctx.runOnClient(mc -> mc.setScreen(null));
            ctx.waitTicks(2);

            // 4. Видео анимаций: подменённые часы, ровно 30 кадров в секунду
            recordVideo(ctx);
        }
    }

    private static final double FPS = 30;
    private static int frame = 0;

    private static void recordVideo(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.getToastManager().clear());
        ctx.getInput().setCursorPos(1000, 700);
        Anim.fakeClock = 100;
        ctx.setScreen(() -> new GameMenuScreen(true));
        ctx.waitForScreen(PauseScreen.class);
        frames(ctx, 1.5);                                   // появление
        float[] ys = {384, 454, 524, 594, 664, 734};
        for (float y : ys) {                                // пробегаем мышкой по меню
            ctx.getInput().setCursorPos(300, y);
            frames(ctx, 0.22);
        }
        ctx.getInput().setCursorPos(320, 288);              // «Продолжить»
        frames(ctx, 1.4);
        ctx.getInput().setCursorPos(1185, 405);             // слот брони
        frames(ctx, 0.5);
        ctx.getInput().setCursorPos(1600, 210);             // плитка статистики
        frames(ctx, 0.5);
        ctx.getInput().setCursorPos(320, 864);              // «Выход»
        frames(ctx, 0.4);
        ctx.getInput().pressMouse(0);
        frames(ctx, 1.0);                                   // диалог выхода
        ctx.getInput().setCursorPos(960, 619);
        frames(ctx, 0.5);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);      // закрыть диалог
        frames(ctx, 0.6);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);      // вернуться в игру
        frames(ctx, 0.4);
        Anim.fakeClock = -1;
    }

    private static void frames(ClientGameTestContext ctx, double seconds) {
        int n = (int) Math.round(seconds * FPS);
        for (int i = 0; i < n; i++) {
            Anim.fakeClock += 1.0 / FPS;
            ctx.waitTick();
            ctx.takeScreenshot(TestScreenshotOptions.of(String.format("video_f%04d", frame++)).disableCounterPrefix());
        }
    }

    /** Ждать реальное время (анимации идут по часам, а не по тикам). */
    private static void waitReal(ClientGameTestContext ctx, double seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) ctx.waitTick();
    }
}
