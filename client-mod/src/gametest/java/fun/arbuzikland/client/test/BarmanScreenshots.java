package fun.arbuzikland.client.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potions;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Стойка бармена на настоящем сервере с плагином ArbuzikLand_Barman (ARBUZIK_BARMAN_SERVER=адрес): скриншоты окна и
 * проверка, что зелья не теряются и не удваиваются. Нужны op при входе и выживание.
 */
public class BarmanScreenshots implements FabricClientGameTest {
    private static final int A = 11, B = 15, RESULT = 31, MIX = 49;
    /** Первая ячейка хотбара в окне сундука 9×6. */
    private static final int HOTBAR = 81;

    private ClientGameTestContext ctx;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String addr = System.getenv("ARBUZIK_BARMAN_SERVER");
        if (addr == null) return;
        this.ctx = ctx;
        ctx.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(4);
            mc.options.getMenuBackgroundBlurriness().setValue(0);
            mc.options.pauseOnLostFocus = false;
        });
        ctx.runOnClient(mc -> ConnectScreen.connect(new TitleScreen(), mc, ServerAddress.parse(addr),
                new ServerInfo("Arbuzik Land", addr, ServerInfo.ServerType.OTHER), false, null));
        ctx.waitFor(mc -> mc.world != null && mc.player != null && mc.currentScreen == null, 20 * 90);
        ctx.getInput().resizeWindow(1920, 1080);
        ctx.waitTicks(5);
        ctx.runOnClient(MinecraftClient::onResolutionChanged);
        sleep(3);

        command("minecraft:gamemode survival");
        command("minecraft:clear @s");
        command("minecraft:xp set @s 25 levels");
        give(0, "potion", "long_swiftness");
        give(1, "potion", "strong_strength");
        give(2, "splash_potion", "healing");
        give(3, "potion", "swiftness");
        command("minecraft:item replace entity @s hotbar.4 with minecraft:dirt 5");
        open();
        shot("empty", -1);

        // чужой предмет не ложится
        click(HOTBAR + 4);
        click(A);
        check(slot(A).isEmpty(), "земля легла в ячейку для зелья");
        click(HOTBAR + 4);

        shift(HOTBAR);
        shot("one", -1);
        // разные виды
        shift(HOTBAR + 2);
        check(slot(RESULT).isEmpty(), "питьевое смешалось со взрывным");
        shot("different", MIX);
        shift(B);
        // тот же эффект
        shift(HOTBAR + 3);
        check(slot(RESULT).isEmpty(), "смешались два зелья скорости");
        shift(B);
        shift(findStrength());
        shot("ready-window", -1);
        check(effects(slot(RESULT)) == 2, "в колбе нет коктейля");
        shot("ready", RESULT);
        click(MIX);
        check(slot(A).isEmpty() && slot(B).isEmpty(), "зелья остались после смешивания");
        check(level() == 15, "списалось не 10 уровней: осталось " + level());
        check(cocktails() == 1 && potions() == 3, "коктейлей " + cocktails() + ", зелий всего " + potions());
        click(MIX);
        click(RESULT);
        check(cocktails() == 1 && level() == 15, "пустая стойка что-то смешала");

        // закрытие возвращает зелья, коктейль второй раз не смешать
        shift(find(true));
        shift(find(false));
        check(!slot(A).isEmpty() && !slot(B).isEmpty(), "зелья не легли на стойку");
        check(slot(RESULT).isEmpty(), "коктейль смешался второй раз");
        shot("cocktail", MIX);
        close();
        check(potions() == 3 && cocktails() == 1, "после закрытия зелий " + potions());

        // не хватает опыта
        command("minecraft:clear @s");
        command("minecraft:xp set @s 4 levels");
        give(0, "lingering_potion", "strong_leaping");
        give(1, "lingering_potion", "long_night_vision");
        open();
        shift(HOTBAR);
        shift(HOTBAR + 1);
        shot("poor", MIX);
        click(MIX);
        check(level() == 4 && !slot(A).isEmpty() && !slot(B).isEmpty(), "смешал без опыта");
        close();
        check(potions() == 2, "после отказа зелий " + potions());

        ctx.runOnClient(mc -> {
            mc.world.disconnect(Text.literal("Готово"));
            mc.disconnect(new TitleScreen(), false);
        });
        ctx.waitFor(mc -> mc.world == null);
    }

    private void give(int slot, String item, String potion) {
        command("minecraft:item replace entity @s hotbar." + slot + " with minecraft:" + item
                + "[minecraft:potion_contents={potion:\"minecraft:" + potion + "\"}]");
    }

    private static boolean potion(ItemStack it) {
        return it.isOf(Items.POTION) || it.isOf(Items.SPLASH_POTION) || it.isOf(Items.LINGERING_POTION);
    }

    private static int effects(ItemStack it) {
        PotionContentsComponent c = it.get(DataComponentTypes.POTION_CONTENTS);
        return c == null ? 0 : c.customEffects().size();
    }

    private int potions() {
        return count(false);
    }

    private int cocktails() {
        return count(true);
    }

    private int count(boolean mixed) {
        return ctx.computeOnClient(mc -> {
            int n = 0;
            for (int i = 0; i < 36; i++) {
                ItemStack it = mc.player.getInventory().getStack(i);
                if (potion(it) && (!mixed || effects(it) > 1)) n += it.getCount();
            }
            return n;
        });
    }

    /** Ячейка окна, где в инвентаре игрока лежит коктейль или обычное питьевое зелье. */
    private int find(boolean mixed) {
        return ctx.computeOnClient(mc -> {
            for (int i = 54; i < 90; i++) {
                ItemStack it = mc.player.currentScreenHandler.getSlot(i).getStack();
                if (it.isOf(Items.POTION) && effects(it) > 1 == mixed) return i;
            }
            throw new AssertionError("Бармен: в инвентаре нет зелья");
        });
    }

    /** Вынутые со стойки зелья ложатся в хотбар не туда, где лежали. */
    private int findStrength() {
        return ctx.computeOnClient(mc -> {
            for (int i = 54; i < 90; i++) {
                PotionContentsComponent c = mc.player.currentScreenHandler.getSlot(i).getStack().get(DataComponentTypes.POTION_CONTENTS);
                if (c != null && c.matches(Potions.STRONG_STRENGTH)) return i;
            }
            throw new AssertionError("Бармен: пропало зелье силы");
        });
    }

    private ItemStack slot(int slot) {
        return ctx.computeOnClient(mc -> mc.player.currentScreenHandler.getSlot(slot).getStack().copy());
    }

    private int level() {
        return ctx.computeOnClient(mc -> mc.player.experienceLevel);
    }

    private void open() {
        command("barman open");
        ctx.waitFor(mc -> mc.currentScreen instanceof HandledScreen<?> s && s.getTitle().getString().contains("Стойка бармена"), 20 * 10);
        sleep(0.4);
    }

    private void close() {
        ctx.runOnClient(mc -> mc.player.closeHandledScreen());
        sleep(0.6);
    }

    private void command(String cmd) {
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand(cmd));
        sleep(0.25);
    }

    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError("Бармен: " + why);
    }

    private void click(int slot) {
        move(slot);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        sleep(0.35);
    }

    /** Shift+клик. */
    private void shift(int slot) {
        ctx.runOnClient(mc -> mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, slot, 0,
                SlotActionType.QUICK_MOVE, mc.player));
        sleep(0.4);
    }

    private void shot(String name, int slot) {
        ctx.runOnClient(mc -> {
            mc.getToastManager().clear();
            mc.inGameHud.getChatHud().clear(false);
        });
        move(slot);
        sleep(0.5);
        ctx.takeScreenshot("barman-" + name);
    }

    /** Навести мышь на ячейку окна (0–53 стойка, 54–89 свой инвентарь); -1 — убрать мышь в угол. */
    private void move(int slot) {
        double[] p = ctx.computeOnClient(mc -> {
            double k = mc.getWindow().getScaleFactor();
            int left = (mc.getWindow().getScaledWidth() - 176) / 2, top = (mc.getWindow().getScaledHeight() - 222) / 2;
            int y = slot < 54 ? 26 + slot / 9 * 18 : slot < 81 ? 148 + (slot - 54) / 9 * 18 : 206;
            return slot < 0 ? new double[]{2, 2} : new double[]{(left + 16 + slot % 9 * 18) * k, (top + y) * k};
        });
        ctx.getInput().setCursorPos(p[0], p[1]);
        ctx.waitTick();
    }

    private void sleep(double seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) ctx.waitTick();
    }
}
