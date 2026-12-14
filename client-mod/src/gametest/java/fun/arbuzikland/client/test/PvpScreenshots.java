package fun.arbuzikland.client.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.screen.slot.Slot;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Скриншоты ArbuzikLand_PvP и меню привата ArbuzikLand_Claims на настоящем сервере.
 * Клиент подключается к ARBUZIK_PVP_SERVER; сигналы для ботов снаружи пишутся в ARBUZIK_PVP_SIG
 * (одна команда на строку: bobfight x y z, bobquit, tp x y z yaw pitch). Игроку снаружи выдают op при входе.
 */
public class PvpScreenshots implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private Path sig;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String addr = System.getenv("ARBUZIK_PVP_SERVER");
        if (addr == null) return;
        this.ctx = ctx;
        this.sig = Path.of(System.getenv().getOrDefault("ARBUZIK_PVP_SIG", "/tmp/pvp-sig.txt"));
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
        sleep(3);
        ctx.runOnClient(mc -> mc.getToastManager().clear());
        ctx.takeScreenshot("pvp-01-newbie");
        sleep(4); // op выдаётся снаружи

        // --- свой приват
        cmd("minecraft:clear @s");
        cmd("minecraft:give @s minecraft:emerald_ore 1");
        cmd("minecraft:tp @s 0 -60 -3 0 50");
        ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
        sleep(1.5);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
        sleep(1.5);
        cmd("приват add Bob");
        cmd("приват add Carl");
        cmd("приват rename Моя бахча");
        sleep(1);
        clearChat();
        cmd("приват");
        waitScreen();
        sleep(1);
        ctx.takeScreenshot("pvp-02-menu");
        hover(4);
        sleep(0.6);
        ctx.takeScreenshot("pvp-03-info");
        hover(3);
        sleep(0.6);
        ctx.takeScreenshot("pvp-04-pvp");
        hover(19);
        sleep(0.6);
        ctx.takeScreenshot("pvp-05-member");
        click(2, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        sleep(1.5);
        ctx.takeScreenshot("pvp-06-add-dialog");
        escAll();
        cmd("приват");
        waitScreen();
        sleep(0.5);
        click(19, GLFW.GLFW_MOUSE_BUTTON_RIGHT);
        sleep(1.5);
        ctx.takeScreenshot("pvp-07-remove-confirm");
        escAll();
        cmd("приват");
        waitScreen();
        sleep(0.5);
        click(5, GLFW.GLFW_MOUSE_BUTTON_LEFT);
        sleep(0.5);
        escAll();
        cmd("minecraft:tp @s 0 -50 -17 0 38");
        sleep(2.5);
        ctx.takeScreenshot("pvp-08-bounds");

        // --- вход/выход из чужого привата «Арбузная ферма» (x 28..52)
        clearChat();
        cmd("minecraft:tp @s 25 -60 0 -90 10");
        sleep(1.5);
        ctx.getInput().holdKeyFor(GLFW.GLFW_KEY_W, 22);
        sleep(0.3);
        ctx.takeScreenshot("pvp-09-enter");
        sleep(2);
        cmd("minecraft:tp @s ~ ~ ~ 90 10");
        sleep(0.5);
        ctx.getInput().holdKeyFor(GLFW.GLFW_KEY_W, 26);
        sleep(0.3);
        ctx.takeScreenshot("pvp-10-leave");

        // --- режим PvP
        cmd("minecraft:tp @s 10 -60 18 0 5");
        sleep(1);
        clearChat();
        cmd("pvp on");
        sleep(1);
        ctx.takeScreenshot("pvp-11-confirm");
        cmd("pvp on");
        sleep(1.5);
        signal("bobfight 10 -60 20.6");
        sleep(5);
        ctx.takeScreenshot("pvp-12-combat");
        clearChat();
        cmd("spawn");
        sleep(0.8);
        ctx.takeScreenshot("pvp-13-blocked");

        // --- в режиме боя к привату без PvP
        signal("bobfight 10 -60 20.6");
        sleep(3.5);
        signal("tp 24 -60 4 -90 8"); // в бою команды недоступны — двигает консоль
        sleep(0.5);
        ctx.getInput().holdKeyFor(GLFW.GLFW_KEY_W, 30);
        sleep(0.1);
        ctx.takeScreenshot("pvp-14-pushback");

        // --- тело вышедшего из боя
        signal("tp 10 -60 20 0 8");
        sleep(0.5);
        signal("bobquit");
        sleep(4);
        ctx.takeScreenshot("pvp-15-body");
        sleep(4);
        ctx.takeScreenshot("pvp-16-body-close");
        // бой кончается раньше, чем рассыпается тело (на тестовом сервере тело живёт 40 с)
        waitCombatOver(60);
        ctx.waitTicks(6);
        ctx.takeScreenshot("pvp-17-over");
        waitChat("рассыпал", 60);
        sleep(0.3);
        ctx.takeScreenshot("pvp-18-crumble");
        signal("done");
    }

    private void waitChat(String part, int seconds) {
        long end = System.nanoTime() + seconds * 1_000_000_000L;
        while (System.nanoTime() < end) {
            boolean[] f = {false};
            ctx.runOnClient(mc -> {
                try {
                    Field fm = net.minecraft.client.gui.hud.ChatHud.class.getDeclaredField("messages");
                    fm.setAccessible(true);
                    for (Object o : (java.util.List<?>) fm.get(mc.inGameHud.getChatHud())) {
                        if (o instanceof net.minecraft.client.gui.hud.ChatHudLine l
                                && l.content().getString().contains(part)) f[0] = true;
                    }
                } catch (ReflectiveOperationException e) {
                    throw new RuntimeException(e);
                }
            });
            if (f[0]) return;
            ctx.waitTicks(2);
        }
    }

    private void waitCombatOver(int seconds) {
        long end = System.nanoTime() + seconds * 1_000_000_000L;
        while (System.nanoTime() < end) {
            try {
                Class<?> c = Class.forName("fun.arbuzikland.client.hud.CombatHud");
                Field f = c.getDeclaredField("doneAt");
                f.setAccessible(true);
                if (f.getDouble(null) > 0) return;
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
            ctx.waitTick();
        }
    }

    private void clearChat() {
        ctx.runOnClient(mc -> {
            mc.inGameHud.getChatHud().clear(false);
            mc.getToastManager().clear();
        });
    }

    private void signal(String s) {
        try {
            Files.writeString(sig, s + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void waitScreen() {
        ctx.waitFor(mc -> mc.currentScreen instanceof HandledScreen<?>, 20 * 10);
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
