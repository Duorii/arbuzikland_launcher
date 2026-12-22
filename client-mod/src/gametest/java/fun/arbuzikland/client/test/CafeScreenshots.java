package fun.arbuzikland.client.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import org.lwjgl.glfw.GLFW;

/**
 * Скриншоты рыбного кафе плагина ArbuzikLand_Fishing на настоящем сервере (ARBUZIK_CAFE_SERVER=адрес).
 * Повара и рыбу для заказов готовит внешний скрипт: тест подходит к ближайшему NPC и жмёт ПКМ.
 */
public class CafeScreenshots implements FabricClientGameTest {
    private static final int SCALE = 4;
    private ClientGameTestContext ctx;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String addr = System.getenv("ARBUZIK_CAFE_SERVER");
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

        command("fishing cafe", "Рыбное кафе");
        shot("view", 4);
        ctx.runOnClient(mc -> mc.player.closeHandledScreen());
        ctx.waitFor(mc -> villager(mc) != null, 20 * 120);
        sleep(3);
        ctx.takeScreenshot("cafe-npc");
        ctx.runOnClient(mc -> {
            Entity npc = villager(mc);
            mc.interactionManager.interactEntity(mc.player, npc, Hand.MAIN_HAND);
        });
        waitTitle("Рыбное кафе");
        shot("main", -1);
        shot("hover-order", 3);
        shot("hover-ready", 8);
        shot("hover-all", 49);
        shot("hover-help", 51);
        click(8);
        shot("delivered", 8);
        ctx.runOnClient(mc -> {
            mc.world.disconnect(Text.literal("Готово"));
            mc.disconnect(new TitleScreen(), false);
        });
        ctx.waitFor(mc -> mc.world == null);
    }

    private static Entity villager(MinecraftClient mc) {
        for (Entity e : mc.world.getEntities()) {
            if (e.getType() == EntityType.VILLAGER && e.distanceTo(mc.player) < 5) return e;
        }
        return null;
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
        ctx.takeScreenshot("cafe-" + name);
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
