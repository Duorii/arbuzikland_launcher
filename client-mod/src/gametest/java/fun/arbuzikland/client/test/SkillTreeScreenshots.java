package fun.arbuzikland.client.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Древо навыков рыбака на настоящем сервере с плагином ArbuzikLand_Fishing (ARBUZIK_TREE_SERVER=адрес): скриншоты
 * окна и проверка правил древа. Опыт и монеты тест выдаёт командами админа, поэтому игроку при входе нужен op,
 * а рыбацкий профиль должен быть пустым.
 */
public class SkillTreeScreenshots implements FabricClientGameTest {
    /** Корень, две стороны развилки, ствол… веток «Удача» и «Подсечка»: ячейки окна. */
    private static final int ROOT = 37, LEFT = 27, RIGHT = 29, TRUNK = 19, LEFT2 = 9, RIGHT2 = 11, CROWN = 1, NEXT = 3;

    private ClientGameTestContext ctx;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String addr = System.getenv("ARBUZIK_TREE_SERVER");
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
        sleep(4);
        String me = ctx.computeOnClient(mc -> mc.player.getGameProfile().name());

        // без очков ничего не купить
        open();
        shot("new", ROOT);
        click(ROOT);
        check(!lore(ROOT).contains("1/3"), "навык куплен без очков");

        // на первую ветку: 16 очков = 182 050 опыта
        close();
        command("fishing admin xp " + me + " 182050");
        open();
        check(title().contains("очков: 16"), "за 182 050 опыта должно быть 16 очков, а в окне: " + title());
        click(LEFT);
        check(lore(LEFT).contains("0/3"), "развилка открылась раньше корня");
        buy(ROOT, 3);
        check(title().contains("очков: 13"), "корень стоит 3 очка: " + title());
        click(ROOT);
        check(title().contains("очков: 13"), "навык поднялся выше предела");

        // развилка: первый клик только спрашивает
        click(LEFT);
        check(lore(LEFT).contains("0/3") && lore(LEFT).contains("ЛКМ ещё раз"), "развилка выбрана без подтверждения");
        shot("choice", LEFT);
        click(LEFT);
        check(lore(LEFT).contains("1/3"), "второй клик не выбрал навык");
        click(RIGHT);
        click(RIGHT);
        check(lore(RIGHT).contains("0/3"), "на развилке взяты оба навыка");
        shot("closed", RIGHT);
        click(TRUNK);
        check(lore(TRUNK).contains("0/3"), "ствол открылся до конца развилки");
        buy(LEFT, 2);
        buy(TRUNK, 3);
        shot("half", TRUNK);
        click(RIGHT2);
        buy(RIGHT2, 2);
        check(title().contains("очков: 3"), "перед вершиной должно остаться 3 очка: " + title());
        buy(CROWN, 1);
        check(!title().contains("очков"), "ветка целиком должна стоить 16 очков: " + title());
        shot("branch", CROWN);

        // всё древо: 48 очков
        close();
        command("fishing admin xp " + me + " 9000000");
        open();
        check(title().contains("очков: 32"), "на всё древо нужно 48 очков: " + title());
        buy(ROOT + NEXT, 3);
        click(RIGHT + NEXT);
        buy(RIGHT + NEXT, 3);
        buy(TRUNK + NEXT, 3);
        shot("two", 49);
        click(LEFT2 + NEXT);
        buy(LEFT2 + NEXT, 2);
        buy(CROWN + NEXT, 1);
        buy(ROOT + 2 * NEXT, 2);
        shot("main", -1);

        // сброс: два клика и монеты
        close();
        command("essentials:eco set " + me + " 1500");
        open();
        click(53);
        check(lore(ROOT).contains("3/3"), "сброс без подтверждения");
        click(53);
        check(title().contains("очков: 48"), "сброс не вернул очки: " + title());
        buy(ROOT, 1);
        click(53);
        click(53);
        check(lore(ROOT).contains("1/3"), "сброс без денег");
        close();

        ctx.runOnClient(mc -> {
            mc.world.disconnect(Text.literal("Готово"));
            mc.disconnect(new TitleScreen(), false);
        });
        ctx.waitFor(mc -> mc.world == null);
    }

    private void buy(int slot, int times) {
        for (int i = 0; i < times; i++) click(slot);
    }

    private void open() {
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand("fishing skills"));
        ctx.waitFor(mc -> mc.currentScreen instanceof HandledScreen<?> && title(mc).contains("Древо"), 20 * 10);
        sleep(0.3);
    }

    private void click(int slot) {
        move(slot);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        sleep(0.35);
    }

    private String title() {
        return ctx.computeOnClient(SkillTreeScreenshots::title);
    }

    private static String title(MinecraftClient mc) {
        return mc.currentScreen == null ? "" : mc.currentScreen.getTitle().getString();
    }

    private String lore(int slot) {
        return ctx.computeOnClient(mc -> {
            ItemStack it = ((HandledScreen<?>) mc.currentScreen).getScreenHandler().getSlot(slot).getStack();
            StringBuilder b = new StringBuilder();
            var lore = it.get(net.minecraft.component.DataComponentTypes.LORE);
            if (lore != null) {
                for (Text t : lore.lines()) b.append(t.getString()).append('\n');
            }
            return b.toString();
        });
    }

    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError("Древо: " + why);
    }

    private void command(String cmd) {
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand(cmd));
        sleep(0.6);
    }

    private void close() {
        ctx.setScreen(() -> null);
        sleep(0.3);
    }

    private void shot(String name, int slot) {
        ctx.runOnClient(mc -> {
            mc.getToastManager().clear();
            mc.inGameHud.getChatHud().clear(false);
        });
        move(slot);
        sleep(0.5);
        ctx.takeScreenshot("tree-" + name);
    }

    /** Навести мышь на ячейку окна 9×6; -1 — убрать мышь в угол. */
    private void move(int slot) {
        double[] p = ctx.computeOnClient(mc -> {
            double k = mc.getWindow().getScaleFactor();
            int left = (mc.getWindow().getScaledWidth() - 176) / 2, top = (mc.getWindow().getScaledHeight() - 222) / 2;
            return slot < 0 ? new double[]{2, 2}
                    : new double[]{(left + 16 + slot % 9 * 18) * k, (top + 26 + slot / 9 * 18) * k};
        });
        ctx.getInput().setCursorPos(p[0], p[1]);
        ctx.waitTick();
    }

    private void sleep(double seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) ctx.waitTick();
    }
}
