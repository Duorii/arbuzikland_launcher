package fun.arbuzikland.client.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.Element;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.screen.slot.Slot;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Скриншоты ArbuzikLand_Moderation на настоящем сервере: меню бана и мута, слежка /spec, окно проверки
 * на читы с вводом кода AnyDesk, признание и экран бана. Клиент подключается к ARBUZIK_MOD_SERVER;
 * команды консоли и боту пишутся в ARBUZIK_MOD_SIG (по строке), их выполняет скрипт снаружи.
 * Снаружи же игроку выдают op при входе, а бот «Kotik» стоит рядом.
 */
public class ModerationScreenshots implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private Path sig;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String addr = System.getenv("ARBUZIK_MOD_SERVER");
        if (addr == null) return;
        this.ctx = ctx;
        this.sig = Path.of(System.getenv().getOrDefault("ARBUZIK_MOD_SIG", "/tmp/mod-sig.txt"));
        ctx.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(6);
            mc.options.getMenuBackgroundBlurriness().setValue(0);
            mc.options.getChatDelay().setValue(0.0);
            mc.options.getGuiScale().setValue(3);
            mc.options.pauseOnLostFocus = false;
            mc.options.getCloudRenderMode().setValue(net.minecraft.client.option.CloudRenderMode.OFF);
            mc.options.language = "ru_ru";
            mc.getLanguageManager().setLanguage("ru_ru");
            mc.reloadResources();
        });
        ctx.waitTicks(200);
        ctx.getInput().resizeWindow(1280, 720);
        ctx.runOnClient(mc -> ConnectScreen.connect(new TitleScreen(), mc, ServerAddress.parse(addr),
                new ServerInfo("Arbuzik Land", addr, ServerInfo.ServerType.OTHER), false, null));
        ctx.waitFor(mc -> mc.world != null && mc.player != null && mc.currentScreen == null, 20 * 90);
        sleep(5); // op выдаётся снаружи
        clearChat();

        // --- модератор вызывает бота на проверку: панель в чате и переписка
        cmd("check Kotik");
        sleep(1.5);
        signal("botsay Я тут, а что случилось?");
        sleep(1.5);
        cmd("cs Kotik Привет! Обычная проверка. Скачай AnyDesk и пришли код из окна");
        sleep(1);
        signal("botcode 123 456 789");
        sleep(2);
        chatOpen();
        ctx.takeScreenshot("moderation-01-check-staff");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        cmd("check clean Kotik");
        sleep(1);

        // --- меню бана
        clearChat();
        cmd("ban Kotik");
        waitScreen();
        sleep(1);
        ctx.takeScreenshot("moderation-02-ban-rules");
        hover(12);
        sleep(0.6);
        ctx.takeScreenshot("moderation-03-ban-rule-hover");
        click(12, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        waitScreen();
        sleep(1);
        ctx.takeScreenshot("moderation-04-term");
        hover(49);
        sleep(0.6);
        ctx.takeScreenshot("moderation-05-term-confirm");
        hover(13);
        sleep(0.6);
        ctx.takeScreenshot("moderation-06-term-rule");
        escAll();

        // --- меню мута
        cmd("mute Kotik");
        waitScreen();
        sleep(1);
        hover(13);
        sleep(0.6);
        ctx.takeScreenshot("moderation-07-mute-rules");
        click(13, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        waitScreen();
        sleep(0.8);
        click(49, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        sleep(1.5);
        clearChatKeep();
        ctx.takeScreenshot("moderation-08-muted");
        escAll();

        // --- слежка
        clearChat();
        cmd("spec Kotik");
        sleep(3);
        ctx.takeScreenshot("moderation-09-spec");
        cmd("spec");
        sleep(2);
        ctx.takeScreenshot("moderation-10-spec-back");

        // --- теперь проверяют нас: окно проверки, код AnyDesk
        clearChat();
        signal("checkme");
        sleep(2.5);
        waitScreen();
        sleep(0.8);
        ctx.takeScreenshot("moderation-11-check-menu");
        hover(13);
        sleep(0.6);
        ctx.takeScreenshot("moderation-12-check-card");
        click(22, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        sleep(1.5);
        ctx.takeScreenshot("moderation-13-anydesk-dialog");
        focusField();
        ctx.getInput().typeChars("987 654 321");
        sleep(0.5);
        ctx.takeScreenshot("moderation-14-anydesk-typed");
        clickButton("Отправить код");
        waitScreen();
        sleep(1);
        hover(22);
        sleep(0.6);
        ctx.takeScreenshot("moderation-15-code-sent");
        signal("staffsay Вижу код, подключаюсь. Нажми «Принять»");
        sleep(1.5);
        hover(38);
        sleep(0.6);
        ctx.takeScreenshot("moderation-16-staff-message");
        signal("cleanme");
        sleep(2);
        ctx.takeScreenshot("moderation-17-check-passed");

        // --- признание
        signal("checkme");
        sleep(2.5);
        waitScreen();
        sleep(0.5);
        click(42, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        sleep(1.5);
        ctx.takeScreenshot("moderation-18-confess-dialog");
        clickButton("Да, признаюсь");
        sleep(4);
        ctx.takeScreenshot("moderation-19-ban-screen");
        signal("done");
    }

    // ---------------------------------------------------------------- окна Dialog: найти кнопку по тексту

    private List<ClickableWidget> widgets() {
        List<ClickableWidget> out = new ArrayList<>();
        ctx.runOnClient(mc -> {
            if (mc.currentScreen == null) return;
            collect(mc.currentScreen.children(), out);
        });
        return out;
    }

    private static void collect(List<? extends Element> els, List<ClickableWidget> out) {
        for (Element e : els) {
            if (e instanceof ClickableWidget w) out.add(w);
            if (e instanceof net.minecraft.client.gui.ParentElement p) collect(p.children(), out);
        }
    }

    private void clickButton(String text) {
        for (ClickableWidget w : widgets()) {
            if (w.getMessage().getString().contains(text)) {
                clickAt(w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0);
                return;
            }
        }
        throw new AssertionError("нет кнопки «" + text + "»");
    }

    private void focusField() {
        for (ClickableWidget w : widgets()) {
            if (w instanceof TextFieldWidget) {
                clickAt(w.getX() + 10, w.getY() + w.getHeight() / 2.0);
                ctx.runOnClient(mc -> ((TextFieldWidget) w).setText(""));
                return;
            }
        }
    }

    private void clickAt(double guiX, double guiY) {
        double[] sc = {1};
        ctx.runOnClient(mc -> sc[0] = mc.getWindow().getScaleFactor());
        ctx.getInput().setCursorPos(guiX * sc[0], guiY * sc[0]);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
    }

    // ---------------------------------------------------------------- как в PvpScreenshots

    private void chatOpen() {
        ctx.getInput().pressKey(GLFW.GLFW_KEY_T);
        sleep(0.6);
    }

    private void clearChat() {
        ctx.runOnClient(mc -> {
            mc.inGameHud.getChatHud().clear(false);
            mc.getToastManager().clear();
        });
    }

    private void clearChatKeep() {
        ctx.runOnClient(mc -> mc.getToastManager().clear());
    }

    private void signal(String s) {
        try {
            Files.writeString(sig, s + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void waitScreen() {
        ctx.waitFor(mc -> mc.currentScreen instanceof HandledScreen<?>, 20 * 15);
        ctx.waitTicks(3);
    }

    private void escAll() {
        for (int i = 0; i < 3; i++) {
            boolean[] open = {false};
            ctx.runOnClient(mc -> open[0] = mc.currentScreen != null);
            if (!open[0]) break;
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            sleep(0.5);
        }
    }

    private void click(int slot, int button) {
        hover(slot);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(button);
        ctx.waitTicks(3);
    }

    private void hover(int idx) {
        double[] pos = {-1, -1};
        ctx.runOnClient(mc -> {
            if (!(mc.currentScreen instanceof HandledScreen<?> hs)) return;
            var slots = hs.getScreenHandler().slots;
            if (idx < 0 || idx >= slots.size()) return;
            Slot sl = slots.get(idx);
            try {
                Field fx = HandledScreen.class.getDeclaredField("x");
                Field fy = HandledScreen.class.getDeclaredField("y");
                fx.setAccessible(true);
                fy.setAccessible(true);
                double sc = mc.getWindow().getScaleFactor();
                pos[0] = (fx.getInt(hs) + sl.x + 8) * sc;
                pos[1] = (fy.getInt(hs) + sl.y + 8) * sc;
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        });
        if (pos[0] < 0) return;
        ctx.getInput().setCursorPos(pos[0], pos[1]);
        ctx.waitTicks(2);
    }

    private void cmd(String c) {
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand(c));
        ctx.waitTicks(4);
    }

    private void sleep(double seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) ctx.waitTick();
    }
}
