package fun.arbuzikland.client.test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fun.arbuzikland.client.data.CafeState;
import fun.arbuzikland.client.net.CafeActionPayload;
import fun.arbuzikland.client.net.CafeStatePayload;
import fun.arbuzikland.client.screen.CafeScreen;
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
 * Рыбное кафе на настоящем сервере с плагином ArbuzikLand_Fishing (ARBUZIK_CAFE_SERVER=адрес): скриншоты окна
 * и проверка сдачи. Повара, рыбу и новые заказы тест делает командами админа, поэтому игроку при входе нужен op.
 */
public class CafeScreenshots implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private int w = 1920, h = 1080;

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
        resize(1920, 1080);
        sleep(4);

        // командой: только посмотреть
        command("minecraft:clear @s");
        command("fishing cafe");
        waitBoard(s -> !s.deliver() && s.chef() < 0);
        shot("view", 0, 0);
        close();

        // у повара
        command("fishing admin cafe create");
        ctx.waitFor(mc -> chef(mc) != null, 20 * 20);
        command("minecraft:tp @s ~ ~ ~2 180 10");
        sleep(1);
        talk();
        waitBoard(s -> s.deliver() && s.bag().isEmpty());
        shot("empty", 0, 0);

        catchFor(0, 5);
        catchFor(1, 1);
        catchFor(2, 5);
        shot("main", 0, 0);
        shot("hover-ticket", ticketX(0), 780);
        shot("hover-all", 1447, 900);

        // двойное нажатие сдаёт один раз, и платят ровно столько, сколько написано на кнопке
        CafeState before = state();
        CafeState.Order first = before.orders().get(0);
        move(ticketX(0), 760);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        waitBoard(s -> s.orders().get(0).done() > 0);
        ctx.takeScreenshot("cafe-paying");
        sleep(1);
        check(state().orders().get(0).done() == first.done() + first.take(), "сдано не столько, сколько на кнопке");
        check(state().coins() == before.coins() + first.pay(), "заплатили не столько, сколько на кнопке");
        shot("delivered", 0, 0);

        // «Сдать всё» платит сумму готовых заказов
        catchFor(0, 1);
        CafeState all = state();
        long sum = all.orders().stream().filter(CafeState.Order::ready).mapToLong(CafeState.Order::pay).sum();
        check(sum > 0, "нечего сдавать");
        move(1447, 900);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        waitBoard(s -> s.coins() != all.coins());
        check(state().coins() == all.coins() + sum, "«Сдать всё» заплатило не ту сумму");

        // поддельные действия ничего не меняют
        catchFor(0, 1);
        CafeState now = state();
        forge("deliver", now.batch() - 1, 0);
        forge("deliver", now.batch(), 99);
        forge("deliver", now.batch(), -5);
        forge("nonsense", now.batch(), 0);
        ctx.runOnClient(mc -> ClientPlayNetworking.send(new CafeActionPayload("мусор")));
        sleep(0.5);
        same(now, "поддельное действие сработало");
        command("minecraft:tp @s ~ ~ ~30");
        waitBoard(s -> !s.deliver());
        forge("deliver", now.batch(), 0);
        forge("all", now.batch(), -1);
        same(now, "рыбу приняли издалека");
        shot("far", 0, 0);
        command("minecraft:tp @s ~ ~ ~-30");
        waitBoard(CafeState::deliver);

        // новый час
        command("fishing admin cafe renew");
        waitBoard(s -> s.batch() != now.batch());
        ctx.takeScreenshot("cafe-renew");
        sleep(0.6);
        move(1593, 210);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        shot("help", 0, 0);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitTicks(2);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_E);
        ctx.waitFor(mc -> mc.currentScreen == null, 40);

        // все состояния и самые длинные названия разом
        ctx.runOnClient(mc -> CafeScreen.apply(demo()));
        sleep(1);
        shot("states", 0, 0);
        resize(1280, 720);
        shot("states-720", 0, 0);
        resize(2560, 1440);
        shot("states-1440", 0, 0);
        resize(1920, 1080);
        close();

        // мод без нового окна получает прежний сундук
        ctx.runOnClient(mc -> ClientPlayNetworking.unregisterReceiver(CafeStatePayload.ID.id()));
        sleep(0.5);
        talk();
        ctx.waitFor(mc -> mc.currentScreen instanceof HandledScreen<?> s && s.getTitle().getString().contains("Рыбное кафе"), 200);
        shot("chest", 0, 0);

        ctx.runOnClient(mc -> {
            mc.world.disconnect(Text.literal("Готово"));
            mc.disconnect(new TitleScreen(), false);
        });
        ctx.waitFor(mc -> mc.world == null);
    }

    /** Выдаёт рыбу, пока по заказу не подойдёт want штук: вес случайный, а водоём может оказаться чужим. */
    private void catchFor(int order, int want) {
        for (int i = 0; i < 30; i++) {
            CafeState s = state();
            CafeState.Order o = s.orders().get(order);
            if (o.fits() >= Math.min(want, o.max())) return;
            String path = o.fish().getPath();
            String id = path.substring(path.lastIndexOf('/') + 1, path.length() - 4);
            ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand("fishing admin fish " + mc.player.getName().getString() + " " + id));
            sleep(0.6);
        }
    }

    private static String demo() {
        JsonObject o = new JsonObject();
        o.addProperty("batch", 7);
        o.addProperty("deliver", true);
        o.addProperty("coins", 1234567);
        o.addProperty("fresh", 24);
        o.addProperty("open", true);
        o.addProperty("left", 252_000);
        JsonArray orders = new JsonArray();
        orders.add(order("dripfish", "Сталактитовый сомик", "common", "Обычная", "cave", "Пещеры", "", 12, 4, 1, 12, 8, 12480));
        orders.add(order("crystal_fish", "Кристальная рыба", "uncommon", "Необычная", "mushroom", "Грибные острова", "ночью в дождь", 8, 0, 3, 1, 1, 90));
        orders.add(order("greenland_shark", "Гренландская акула", "rare", "Редкая", "cold", "Холодный океан", "", 4, 0, 2, 0, 0, 0));
        orders.add(order("arowana", "Изумрудная арована", "epic", "Эпическая", "jungle", "Джунгли", "", 2, 1, 1, 0, 0, 0));
        orders.add(order("coelacanth", "Древний целакант", "legendary", "Легендарная", "deep", "Глубокий океан", "", 1, 1, 1, 0, 0, 0));
        o.add("orders", orders);
        JsonArray bag = new JsonArray();
        String[] why = {"", "", "0,412 кг, маловата", "не тот водоём", "не свежая", "не заказывали", "заказ закрыт"};
        for (int i = 0; i < why.length; i++) {
            JsonObject b = new JsonObject();
            b.addProperty("fish", i % 2 == 0 ? "dripfish" : "crystal_fish");
            b.addProperty("n", 7 - i);
            b.addProperty("order", i % 2);
            b.addProperty("why", why[i]);
            bag.add(b);
        }
        o.add("bag", bag);
        return o.toString();
    }

    private static JsonObject order(String fish, String name, String rarity, String rarityTitle, String water, String waterTitle,
                                    String when, int max, int done, int need, int fits, int take, long pay) {
        JsonObject o = new JsonObject();
        o.addProperty("fish", fish);
        o.addProperty("name", name);
        o.addProperty("rarity", rarity);
        o.addProperty("rarityTitle", rarityTitle);
        o.addProperty("water", water);
        o.addProperty("waterTitle", waterTitle);
        o.addProperty("weight", "112,5–340 кг");
        o.addProperty("when", when);
        o.addProperty("from", 1250);
        o.addProperty("to", 3480);
        o.addProperty("premium", "+35 %");
        o.addProperty("max", max);
        o.addProperty("done", done);
        o.addProperty("need", need);
        o.addProperty("fits", fits);
        o.addProperty("take", take);
        o.addProperty("pay", pay);
        return o;
    }

    private void forge(String action, long batch, int order) {
        ctx.runOnClient(mc -> ClientPlayNetworking.send(new CafeActionPayload(
                "{\"action\":\"" + action + "\",\"batch\":" + batch + ",\"order\":" + order + "}")));
        sleep(0.3);
    }

    private void same(CafeState was, String why) {
        CafeState s = state();
        check(s.coins() == was.coins(), why);
        for (int i = 0; i < s.orders().size(); i++) {
            check(s.orders().get(i).done() == was.orders().get(i).done(), why);
        }
    }

    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError("Кафе: " + why);
    }

    private CafeState state() {
        return ctx.computeOnClient(mc -> ((CafeScreen) mc.currentScreen).state());
    }

    private void waitBoard(Predicate<CafeState> ok) {
        ctx.waitFor(mc -> mc.currentScreen instanceof CafeScreen s && ok.test(s.state()), 20 * 15);
    }

    private void talk() {
        ctx.runOnClient(mc -> mc.interactionManager.interactEntity(mc.player, chef(mc), Hand.MAIN_HAND));
    }

    private static Entity chef(MinecraftClient mc) {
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
        sleep(0.6);
        ctx.takeScreenshot("cafe-" + name);
    }

    private static float ticketX(int i) {
        return 316.5f + i * 269 + 125;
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
