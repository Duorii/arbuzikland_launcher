package fun.arbuzikland.client.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

/**
 * Студия /music на настоящем сервере: ARBUZIK_MUSIC_SERVER=адрес, ARBUZIK_MUSIC_URL=ссылка на короткий трек.
 * Игрок должен быть оператором с монетами. Проходит весь путь: ссылка, обложка, запись, проигрыватель.
 */
public class MusicScreenshots implements FabricClientGameTest {
    private static final int SCALE = 4;
    private ClientGameTestContext ctx;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String addr = System.getenv("ARBUZIK_MUSIC_SERVER");
        String url = System.getenv("ARBUZIK_MUSIC_URL");
        if (addr == null || url == null) return;
        this.ctx = ctx;
        ctx.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(4);
            mc.options.getMenuBackgroundBlurriness().setValue(0);
            mc.options.pauseOnLostFocus = false;
            mc.options.language = "ru_ru";
            mc.getLanguageManager().setLanguage("ru_ru");
            mc.reloadResources();
        });
        ctx.waitTicks(100);
        ctx.runOnClient(mc -> ConnectScreen.connect(new TitleScreen(), mc, ServerAddress.parse(addr),
                new ServerInfo("Arbuzik Land", addr, ServerInfo.ServerType.OTHER), false, null));
        ctx.waitFor(mc -> mc.world != null && mc.player != null && mc.currentScreen == null, 20 * 90);
        ctx.getInput().resizeWindow(1920, 1080);
        ctx.waitTicks(5);
        ctx.runOnClient(mc -> {
            mc.options.getGuiScale().setValue(SCALE);
            mc.onResolutionChanged();
        });
        sleep(6);

        command("music");
        waitStudio();
        shot("empty", -1);
        click(22);
        ctx.waitFor(mc -> mc.currentScreen == null, 20 * 5);
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatMessage(url));
        waitStudio();
        click(24);
        ctx.waitFor(mc -> mc.currentScreen == null, 20 * 5);
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatMessage("Арбузный вальс зимой"));
        waitStudio();
        click(41);
        shot("track", -1);
        shot("record-hover", 26);
        shot("info-hover", 45);
        click(26);
        ctx.waitFor(mc -> mc.currentScreen == null, 20 * 5);
        sleep(1);
        ctx.takeScreenshot("music-done");

        int slot = ctx.computeOnClient(mc -> {
            for (int i = 0; i < 9; i++) {
                ItemStack it = mc.player.getInventory().getStack(i);
                if (it.contains(DataComponentTypes.JUKEBOX_PLAYABLE)) return i;
            }
            throw new AssertionError("пластинки нет в инвентаре");
        });
        ctx.runOnClient(mc -> {
            mc.player.getInventory().setSelectedSlot(slot);
            BlockPos p = mc.player.getBlockPos().east(2);
            mc.player.networkHandler.sendChatCommand("minecraft:setblock " + p.getX() + " " + p.getY() + " " + p.getZ() + " jukebox");
            mc.player.setYaw(-90);
            mc.player.setPitch(35);
        });
        sleep(1);
        useJukebox();
        sleep(2);
        ctx.takeScreenshot("music-playing");
        sleep(6);
        ctx.runOnClient(mc -> {
            mc.world.disconnect(Text.literal("Готово"));
            mc.disconnect(new TitleScreen(), false);
        });
        ctx.waitFor(mc -> mc.world == null);
    }

    private void useJukebox() {
        ctx.runOnClient(mc -> {
            BlockPos p = mc.player.getBlockPos().east(2);
            mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND,
                    new BlockHitResult(Vec3d.ofCenter(p), Direction.WEST, p, false));
        });
    }

    private void command(String cmd) {
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand(cmd));
    }

    private void waitStudio() {
        ctx.waitFor(mc -> mc.currentScreen instanceof HandledScreen<?> s
                && s.getTitle().getString().contains("Студия звукозаписи"), 20 * 15);
        sleep(0.5);
    }

    private void shot(String name, int slot) {
        ctx.runOnClient(mc -> {
            mc.getToastManager().clear();
            mc.inGameHud.getChatHud().clear(false);
        });
        move(slot);
        sleep(0.5);
        ctx.takeScreenshot("music-" + name);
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
