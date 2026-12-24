package fun.arbuzikland.client.test;

import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.HudState;
import fun.arbuzikland.client.net.FriendsPayload;
import fun.arbuzikland.client.screen.FriendsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.function.Predicate;

/**
 * Окно друзей и их кожаная броня на настоящем сервере с плагином ArbuzikLand_Hud (ARBUZIK_FRIENDS_SERVER=адрес).
 * Кроме игрока там должны быть боты: Arbuzinka (в броне, сама принимает заявки), Alex (в такой же броне, заявки
 * не принимает) и Kotik (зовёт вошедшего игрока в друзья); Lunar раньше заходил, но сейчас не в игре.
 */
public class FriendsScreenshots implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private int w = 1920, h = 1080;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String addr = System.getenv("ARBUZIK_FRIENDS_SERVER");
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
        resize(1920, 1080);
        ctx.runOnClient(mc -> { // настройки могли остаться от прошлого прогона
            ClientConfig.get().friendArmor = true;
            ClientConfig.get().friendArmorColor = "lime";
        });
        wait(mc -> HudState.friendRequests.contains("Kotik"));
        shot("armor-before");

        command("friends");
        wait(mc -> mc.currentScreen instanceof FriendsScreen);
        shot("request");

        click(824, 310); // «Принять» у заявки
        wait(mc -> friend("Kotik") && HudState.friendRequests.isEmpty());

        // игрок из списка справа: первая строка — Alex (не отвечает), вторая — Arbuzinka (сразу принимает)
        click(1461, 446);
        wait(mc -> HudState.player("Alex").requested());
        click(1461, 532);
        wait(mc -> friend("Arbuzinka"));
        check(!friend("Alex"), "Alex в друзьях без согласия");

        // по нику тому, кто не в игре
        ctx.getInput().typeChars("Lunar!");
        shot("typed");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
        sleep(0.6);
        shot("friends");
        resize(1280, 720);
        shot("friends-720");
        resize(1920, 1080);

        ctx.setScreen(() -> null);
        shot("armor-on");

        command("friends");
        wait(mc -> mc.currentScreen instanceof FriendsScreen);
        click(1118 + 38 * 6, 911); // второй ряд, седьмой: красный
        check(ctx.computeOnClient(mc -> ClientConfig.get().friendArmorColor).equals("red"), "цвет не выбрался");
        shot("color");
        ctx.setScreen(() -> null);
        shot("armor-red");
        command("friends");
        wait(mc -> mc.currentScreen instanceof FriendsScreen);
        click(900, 892);
        check(!ctx.computeOnClient(mc -> ClientConfig.get().friendArmor), "кожаная броня не выключилась");
        shot("armor-switch-off");
        ctx.setScreen(() -> null);
        shot("armor-off");
        ctx.runOnClient(mc -> ClientConfig.get().friendArmor = true);

        // «Написать» открывает чат, «Убрать» спрашивает ещё раз
        command("friends");
        wait(mc -> mc.currentScreen instanceof FriendsScreen);
        click(948, 310);
        sleep(0.3);
        check(friend("Arbuzinka"), "друга убрали с одного нажатия");
        shot("sure");
        click(948, 310);
        wait(mc -> !friend("Arbuzinka"));
        click(810, 310);
        wait(mc -> mc.currentScreen instanceof ChatScreen);
        ctx.setScreen(() -> null);

        // мод без этого окна получает список в чат
        ctx.runOnClient(mc -> ClientPlayNetworking.unregisterReceiver(FriendsPayload.ID.id()));
        sleep(0.5);
        command("friends");
        sleep(1);
        check(ctx.computeOnClient(mc -> mc.currentScreen == null), "окно открылось у мода без окна");
        ctx.takeScreenshot("friends-chat");

        ctx.runOnClient(mc -> {
            mc.world.disconnect(Text.literal("Готово"));
            mc.disconnect(new TitleScreen(), false);
        });
        ctx.waitFor(mc -> mc.world == null);
    }

    private static boolean friend(String name) {
        HudState.PlayerInfo p = HudState.player(name);
        return p != null && p.friend();
    }

    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError("Друзья: " + why);
    }

    private void wait(Predicate<MinecraftClient> ok) {
        ctx.waitFor(ok::test, 20 * 20);
    }

    private void command(String cmd) {
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand(cmd));
        sleep(0.5);
    }

    private void click(float x, float y) {
        ctx.getInput().setCursorPos(x * w / 1920, y * h / 1080);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTick();
    }

    private void resize(int w, int h) {
        this.w = w;
        this.h = h;
        ctx.getInput().resizeWindow(w, h);
        ctx.waitTicks(5);
        ctx.runOnClient(MinecraftClient::onResolutionChanged);
    }

    private void shot(String name) {
        ctx.runOnClient(mc -> {
            mc.getToastManager().clear();
            mc.inGameHud.getChatHud().clear(false);
        });
        sleep(0.8);
        ctx.takeScreenshot("friends-" + name);
    }

    private void sleep(double seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) ctx.waitTick();
    }
}
