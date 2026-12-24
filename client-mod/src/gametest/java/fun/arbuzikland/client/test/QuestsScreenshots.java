package fun.arbuzikland.client.test;

import fun.arbuzikland.client.data.QuestsState;
import fun.arbuzikland.client.data.QuestsState.Progress;
import fun.arbuzikland.client.data.QuestsState.Quest;
import fun.arbuzikland.client.net.QuestsActionPayload;
import fun.arbuzikland.client.net.QuestsStatePayload;
import fun.arbuzikland.client.screen.QuestsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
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

import java.util.function.Predicate;

/**
 * Задания на настоящем сервере с плагином ArbuzikLand_Quests (ARBUZIK_QUESTS_SERVER=адрес): скриншоты окна и проверка
 * наград. Деда и прогресс тест делает командами админа, поэтому игроку при входе нужен op, а база заданий — пустая.
 */
public class QuestsScreenshots implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private int w = 1920, h = 1080;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String addr = System.getenv("ARBUZIK_QUESTS_SERVER");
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
        connect(addr);
        resize(1920, 1080);
        sleep(4);

        command("quests");
        waitState(s -> !s.near() && s.of("daily").size() == 3 && s.of("weekly").size() == 2);
        check(state().of("weekly").stream().allMatch(q -> q.slices() > 0 && q.slices() <= 10), "за недельные от 1 до 10 ломтиков");
        check(state().of("daily").stream().allMatch(q -> q.slices() == 0), "за ежедневные ломтиков нет");
        shot("daily", 0, 0);
        close();

        // часть сделана, часть готова
        QuestsState s = open();
        close();
        add(s.of("daily").get(0), 100_000);
        add(s.of("daily").get(1), Math.max(1, s.of("daily").get(1).amount() / 3));
        add(s.of("weekly").get(0), 100_000);
        add(s.of("weekly").get(1), s.of("weekly").get(1).amount() / 2);
        open();
        shot("daily-ready", 0, 0);
        QuestsState before = state();
        claimFirst(before.of("daily").get(0), 3);
        ctx.takeScreenshot("quests-paying");
        sleep(1);
        check(state().coins() == before.coins() + before.of("daily").get(0).coins(), "за задание заплатили не ту сумму");
        shot("daily-claimed", 0, 0);

        ctx.getInput().pressKey(GLFW.GLFW_KEY_RIGHT);
        shot("weekly", 0, 0);
        QuestsState week = state();
        claimFirst(week.of("weekly").get(0), 2);
        sleep(1);
        check(state().slices() == week.slices() + week.of("weekly").get(0).slices(), "ломтиков дали не столько");
        ctx.getInput().pressKey(GLFW.GLFW_KEY_RIGHT);
        shot("special", 0, 0);

        // подделки ничего не дают
        QuestsState now = state();
        forge("claim", now.of("weekly").get(0).key());
        forge("claim", now.of("weekly").get(1).key());
        forge("claim", "weekly:1999-01-01|diamonds");
        forge("bonus", "");
        ctx.runOnClient(mc -> ClientPlayNetworking.send(new QuestsActionPayload("мусор")));
        sleep(0.5);
        check(state().coins() == now.coins() && state().slices() == now.slices(), "поддельное действие заплатило");
        close();

        // после перезахода всё на месте
        disconnect();
        connect(addr);
        check(open().quests().equals(now.quests()), "после перезахода прогресс другой");
        close();

        // подарок дня
        for (Quest q : now.of("daily")) if (q.state() == Progress.ACTIVE) add(q, 100_000);
        open();
        waitState(q -> q.bonus() == Progress.DONE);
        shot("bonus", 0, 0);
        long had = state().coins();
        move(1566, 914);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        waitState(q -> q.bonus() == Progress.CLAIMED);
        sleep(0.5);
        check(state().coins() == had + state().bonusCoins(), "подарок дня заплатили не один раз");
        close();

        // Дед: «принеси» принимает только рядом и только обычные предметы
        command("quests admin create");
        ctx.waitFor(mc -> grandpa(mc) != null, 20 * 20);
        command("minecraft:tp @s ~ ~ ~2 180 10");
        command("minecraft:clear @s");
        command("minecraft:give @s spruce_log 20");
        command("minecraft:give @s spruce_log[custom_name=\"память\"] 5");
        open();
        waitState(q -> tree(q) != null && tree(q).carried() == 20);
        forge("deliver", tree(state()).key());
        check(tree(state()).done() == 0, "предметы приняли издалека");
        close();
        talk();
        waitState(q -> q.near() && tree(q).carried() == 20);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_LEFT);
        shot("deliver", 0, 0);
        forge("deliver", tree(state()).key());
        waitState(q -> tree(q).done() == 20 && tree(q).carried() == 0);
        shot("delivered", 0, 0);

        resize(1280, 720);
        shot("special-720", 0, 0);
        resize(1920, 1080);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_E);
        ctx.waitFor(mc -> mc.currentScreen == null, 40);
        shot("npc", 0, 0);

        // админ сменил задания при открытом окне
        QuestsState old = open();
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand("quests admin renew daily"));
        waitState(q -> !q.of("daily").get(0).key().equals(old.of("daily").get(0).key()) && q.bonus() == Progress.ACTIVE);
        shot("renewed", 0, 0);
        close();

        // мод без этого окна получает сундук
        ctx.runOnClient(mc -> ClientPlayNetworking.unregisterReceiver(QuestsStatePayload.ID.id()));
        sleep(0.5);
        command("quests");
        ctx.waitFor(mc -> mc.currentScreen instanceof HandledScreen<?> c && c.getTitle().getString().contains("Задания"), 200);
        shot("chest", 0, 0);

        disconnect();
    }

    private void connect(String addr) {
        ctx.runOnClient(mc -> ConnectScreen.connect(new TitleScreen(), mc, ServerAddress.parse(addr),
                new ServerInfo("Arbuzik Land", addr, ServerInfo.ServerType.OTHER), false, null));
        ctx.waitFor(mc -> mc.world != null && mc.player != null && mc.currentScreen == null, 20 * 90);
        sleep(2);
    }

    private void disconnect() {
        ctx.runOnClient(mc -> {
            mc.world.disconnect(Text.literal("Готово"));
            mc.disconnect(new TitleScreen(), false);
        });
        ctx.waitFor(mc -> mc.world == null);
    }

    private static Quest tree(QuestsState s) {
        return s.of("special").stream().filter(q -> q.key().endsWith("|tree")).findFirst().orElse(null);
    }

    /** Кнопка «Забрать» на первой карточке: два быстрых нажатия платят один раз. */
    private void claimFirst(Quest q, int cards) {
        float cw = Math.min(420, (1084 - 22f * (cards - 1)) / cards);
        move(610 + (1084 - cw * cards - 22 * (cards - 1)) / 2 + cw / 2, 292 + 542 - 50);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        waitState(s -> s.quests().stream().anyMatch(n -> n.key().equals(q.key()) && n.state() == Progress.CLAIMED));
    }

    private void add(Quest q, int n) {
        String id = q.key().substring(q.key().indexOf('|') + 1);
        String name = ctx.computeOnClient(mc -> mc.player.getName().getString());
        command("quests admin add " + name + " " + id + " " + n);
    }

    private void forge(String action, String key) {
        ctx.runOnClient(mc -> ClientPlayNetworking.send(new QuestsActionPayload("{\"action\":\"" + action + "\",\"key\":\"" + key + "\"}")));
        sleep(0.3);
    }

    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError("Задания: " + why);
    }

    private QuestsState open() {
        command("quests");
        waitState(s -> true);
        return state();
    }

    private QuestsState state() {
        return ctx.computeOnClient(mc -> ((QuestsScreen) mc.currentScreen).state());
    }

    private void waitState(Predicate<QuestsState> ok) {
        ctx.waitFor(mc -> mc.currentScreen instanceof QuestsScreen s && ok.test(s.state()), 20 * 15);
    }

    private void talk() {
        ctx.runOnClient(mc -> mc.interactionManager.interactEntity(mc.player, grandpa(mc), Hand.MAIN_HAND));
    }

    private static Entity grandpa(MinecraftClient mc) {
        for (Entity e : mc.world.getEntities()) {
            if (e.getType() == EntityType.VILLAGER && e.distanceTo(mc.player) < 5) return e;
        }
        return null;
    }

    private void command(String cmd) {
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand(cmd));
        sleep(0.5);
    }

    private void close() {
        ctx.setScreen(() -> null);
        sleep(0.3);
    }

    private void resize(int w, int h) {
        this.w = w;
        this.h = h;
        ctx.getInput().resizeWindow(w, h);
        ctx.waitTicks(5);
        ctx.runOnClient(MinecraftClient::onResolutionChanged);
    }

    private void shot(String name, float x, float y) {
        ctx.runOnClient(mc -> {
            mc.getToastManager().clear();
            mc.inGameHud.getChatHud().clear(false);
        });
        move(x, y);
        sleep(0.9);
        ctx.takeScreenshot("quests-" + name);
    }

    /** Координаты макета 1920×1080. */
    private void move(float x, float y) {
        ctx.getInput().setCursorPos(x * w / 1920, y * h / 1080);
        ctx.waitTick();
    }

    private void sleep(double seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) ctx.waitTick();
    }
}
