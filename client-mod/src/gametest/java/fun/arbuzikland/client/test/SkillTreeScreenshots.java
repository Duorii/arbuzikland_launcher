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
 * Окна рыбалки на настоящем сервере с плагином ArbuzikLand_Fishing (ARBUZIK_TREE_SERVER=адрес): скриншоты меню,
 * водоёмов и древа и проверка правил древа. Опыт, рыбу и монеты тест выдаёт командами админа, поэтому игроку при входе
 * нужен op, а рыбацкий профиль должен быть пустым.
 */
public class SkillTreeScreenshots implements FabricClientGameTest {
    /** Ступени ветки идут слева направо: ствол в третьем ряду, развилки над ним и под ним. */
    private static final int TRUNK = 18, UPPER = 9, LOWER = 27, TIERS = 9;
    /** Очков за уровень и уровней на каждой ступени. */
    private static final int[] COST = {1, 1, 1, 1, 1, 1, 1, 2, 5}, MAX = {3, 3, 3, 3, 3, 3, 3, 2, 1};
    private static final int BRANCH_POINTS = 30, BRANCH_XP = 182025, RESET_COST = 10000;
    private static final int BACK = 45, NEXT_PAGE = 51, RESET = 53;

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

        // главное меню, водоёмы и рыба одного водоёма
        for (String fish : new String[]{"pike", "wild_carp", "loach", "perch", "trout", "bream", "sterlet", "taimen", "roach", "zander"}) {
            command("fishing admin fish " + me + " " + fish);
        }
        open("fishing", "Рыбалка");
        shot("main", -1);
        close();
        open("fishing collection", "Водоёмы");
        shot("waters", -1);
        click(0);
        waitTitle("Река");
        shot("river", 38);
        click(NEXT_PAGE);
        waitTitle("Озеро");
        shot("lake", -1);
        close();

        // без очков ничего не купить
        open("fishing skills", "Древо");
        shot("seed", -1);
        branch(0, "Удача");
        shot("branch-new", -1);
        click(TRUNK);
        check(!lore(TRUNK).contains("1/3"), "навык куплен без очков");

        // опыта ровно на одну ветку
        close();
        command("fishing admin xp " + me + " " + BRANCH_XP);
        open("fishing skills", "Древо");
        check(title().contains("очков: " + BRANCH_POINTS), "за " + BRANCH_XP + " опыта должно быть 30 очков, а в окне: " + title());
        branch(0, "Удача");
        click(UPPER + 1);
        check(lore(UPPER + 1).contains("0/3"), "развилка открылась раньше корня");
        buy(TRUNK, 3);
        check(title().contains("очков: 27"), "корень стоит 3 очка: " + title());
        click(TRUNK);
        check(title().contains("очков: 27"), "навык поднялся выше предела");

        // развилка: первый клик только спрашивает
        click(UPPER + 1);
        check(lore(UPPER + 1).contains("0/3") && lore(UPPER + 1).contains("ЛКМ ещё раз"), "развилка выбрана без подтверждения");
        shot("choice", UPPER + 1);
        click(UPPER + 1);
        check(lore(UPPER + 1).contains("1/3"), "второй клик не выбрал навык");
        click(LOWER + 1);
        click(LOWER + 1);
        check(lore(LOWER + 1).contains("0/3"), "на развилке взяты оба навыка");
        click(TRUNK + 2);
        check(lore(TRUNK + 2).contains("0/3"), "ствол открылся до конца развилки");
        buy(UPPER + 1, 2);
        grow(2, 5);
        shot("half", -1);
        grow(5, TIERS);
        check(!title().contains("очков"), "ветка целиком должна стоить 30 очков: " + title());
        check(lore(TRUNK + 8).contains("+10 %"), "вершина удачи должна давать +10 %: " + lore(TRUNK + 8));
        shot("branch-full", -1);
        shot("legend", TRUNK + 8);

        // остальные ветки
        close();
        command("fishing admin xp " + me + " 9000000");
        open("fishing skills", "Древо");
        check(title().contains("очков: 60"), "на всё древо нужно 90 очков: " + title());
        branch(1, "Подсечка");
        grow(0, 7);
        shot("fight", -1);
        click(NEXT_PAGE);
        waitTitle("Добыча");
        grow(0, 4);
        shot("trade", -1);
        click(BACK);
        waitTitle("Древо");
        shot("garden", -1);

        // сброс: два клика и монеты
        close();
        command("essentials:eco set " + me + " " + (RESET_COST + 5000));
        open("fishing skills", "Древо");
        click(RESET);
        check(!title().contains("очков: 90"), "сброс без подтверждения");
        shot("reset", RESET);
        click(RESET);
        check(title().contains("очков: 90"), "сброс не вернул очки: " + title());
        branch(0, "Удача");
        buy(TRUNK, 1);
        click(BACK);
        waitTitle("Древо");
        click(RESET);
        click(RESET);
        check(title().contains("очков: 89"), "сброс без денег: " + title());
        close();

        // остальные окна в том же стиле
        for (String[] w : new String[][]{{"shop", "Лавка"}, {"sell", "Скупщик"}, {"top", "Рекорды"}, {"tournament", "Турнир"}}) {
            open("fishing " + w[0], w[1]);
            shot(w[0], -1);
            close();
        }
        command("minecraft:item replace entity " + me + " weapon.mainhand with fishing_rod");
        open("fishing rod", "дочк");
        shot("rod", -1);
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

    /** Прокачать ступени ветки до конца; на развилках чередуем верхний и нижний навык. */
    private void grow(int from, int to) {
        for (int tier = from; tier < to; tier++) {
            boolean fork = tier % 2 == 1;
            int slot = tier + (!fork ? TRUNK : tier % 4 == 1 ? LOWER : UPPER);
            if (fork) click(slot);
            buy(slot, MAX[tier]);
            check(lore(slot).contains(MAX[tier] + "/" + MAX[tier]), "ступень " + tier + " не прокачана (цена " + COST[tier] + "): " + lore(slot));
        }
    }

    private void branch(int index, String name) {
        click(19 + index * 3);
        waitTitle(name);
    }

    private void open(String command, String part) {
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand(command));
        waitTitle(part);
    }

    private void waitTitle(String part) {
        ctx.waitFor(mc -> mc.currentScreen instanceof HandledScreen<?> && title(mc).contains(part), 20 * 10);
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
        ctx.takeScreenshot("fishing-" + name);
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
