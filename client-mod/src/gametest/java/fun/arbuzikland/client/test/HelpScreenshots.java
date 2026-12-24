package fun.arbuzikland.client.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Скриншоты окон /menu, /help и /recept плагина ArbuzikLand_Menu на настоящем сервере (ARBUZIK_HELP_SERVER=адрес).
 * ARBUZIK_MENU_ONLY=1 — снять только /menu.
 * Заодно проверяет, что сервер открыл именно наши окна, а клики по вкладкам и стрелкам работают.
 */
public class HelpScreenshots implements FabricClientGameTest {
    private static final int SCALE = 4;
    private ClientGameTestContext ctx;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String addr = System.getenv("ARBUZIK_HELP_SERVER");
        if (addr == null) return;
        this.ctx = ctx;
        ctx.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(4);
            mc.options.getMenuBackgroundBlurriness().setValue(0);
            mc.options.pauseOnLostFocus = false;
            mc.options.language = "ru_ru";
            mc.getLanguageManager().setLanguage("ru_ru");
            mc.reloadResources();
        });
        ctx.waitTicks(200);
        ctx.runOnClient(mc -> ConnectScreen.connect(new TitleScreen(), mc, ServerAddress.parse(addr),
                new ServerInfo("Arbuzik Land", addr, ServerInfo.ServerType.OTHER), false, null));
        ctx.waitFor(mc -> mc.world != null && mc.player != null && mc.currentScreen == null, 20 * 90);
        ctx.getInput().resizeWindow(1920, 1080);
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> {
            mc.options.getGuiScale().setValue(SCALE);
            mc.onResolutionChanged();
        });
        sleep(4);

        menu();
        if (System.getenv("ARBUZIK_MENU_ONLY") == null) help();
        ctx.runOnClient(mc -> {
            mc.world.disconnect(Text.literal("Готово"));
            mc.disconnect(new TitleScreen(), false);
        });
        ctx.waitFor(mc -> mc.world == null);
    }

    private void menu() {
        command("menu", "Навигация");
        shot("menu", -1);
        shot("menu-hover", 13);
        shot("menu-hover-label", 40);
        // карточка нажимается целиком: щёлкаем по подписи, а не по значку
        click(40);
        ctx.waitFor(mc -> !(mc.currentScreen instanceof HandledScreen<?> s && plain(s.getTitle()).contains("Навигация")), 20 * 5);
        command("menu", "Навигация");
        click(49);
        ctx.waitFor(mc -> mc.currentScreen == null, 20 * 5);
    }

    private void help() {
        command("help", "Помощь · Главное");
        shot("main", -1);
        shot("main-hover", 11);
        for (int tab = 1; tab < 8; tab++) {
            click(tab);
            waitTitle("Помощь · ");
            shot("tab" + tab, -1);
        }
        shot("ranks-locked", 21);
        command("help sethome", "Помощь · Дома");
        click(50);
        waitTitle("2/2");
        shot("home-page2", -1);
        command("recept", "Рецепт привата");
        shot("recept", -1);
        shot("recept-result", 15);
        shot("recept-ingredient", 1);
        shot("recept-pick", 39);
    }

    private void command(String cmd, String title) {
        ctx.runOnClient(mc -> {
            mc.player.closeHandledScreen();
            mc.player.networkHandler.sendChatCommand(cmd);
        });
        waitTitle(title);
    }

    private void waitTitle(String part) {
        ctx.waitFor(mc -> mc.currentScreen instanceof HandledScreen<?> s && plain(s.getTitle()).contains(part), 20 * 10);
        sleep(0.4);
    }

    /** Заголовок без «букв» фона и сдвигов. */
    private static String plain(Text t) {
        return t.getString().replaceAll("[\\uE000-\\uF8FF]", "");
    }

    private void shot(String name, int slot) {
        ctx.runOnClient(mc -> {
            mc.getToastManager().clear();
            mc.inGameHud.getChatHud().clear(false);
        });
        move(slot);
        sleep(0.5);
        ctx.takeScreenshot("help-" + name);
    }

    private void click(int slot) {
        move(slot);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        sleep(0.6);
    }

    private void move(int slot) {
        if (slot < 0) {
            ctx.getInput().setCursorPos(1900, 1060);
            return;
        }
        int left = (1920 / SCALE - 176) / 2;
        int top = (1080 / SCALE - 222) / 2;
        ctx.getInput().setCursorPos((left + 16 + slot % 9 * 18) * SCALE, (top + 26 + slot / 9 * 18) * SCALE);
        ctx.waitTick();
    }

    private void sleep(double seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) ctx.waitTick();
    }
}
