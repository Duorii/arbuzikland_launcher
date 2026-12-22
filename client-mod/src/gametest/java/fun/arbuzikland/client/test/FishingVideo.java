package fun.arbuzikland.client.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.function.Predicate;

/**
 * Видео-обзор рыбалки (ArbuzikLand_Fishing) на настоящем сервере: клиент с модом подключается к
 * ARBUZIK_FISH_VIDEO (адрес сервера), сам ходит по меню, забрасывает, подсекает и проводит рыбу.
 * Подписи для монтажа пишутся в ARBUZIK_FISH_MARKS (строки «epoch_ms|текст»).
 * Игрок должен быть оператором (скрипт снаружи выдаёт op при входе).
 */
public class FishingVideo implements FabricClientGameTest {
    private ClientGameTestContext ctx;
    private Path marks;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String addr = System.getenv("ARBUZIK_FISH_VIDEO");
        if (addr == null) return;
        this.ctx = ctx;
        this.marks = Path.of(System.getenv().getOrDefault("ARBUZIK_FISH_MARKS", "/tmp/fish-marks.txt"));
        int w = Integer.parseInt(System.getenv().getOrDefault("ARBUZIK_FISH_W", "1280"));
        int h = Integer.parseInt(System.getenv().getOrDefault("ARBUZIK_FISH_H", "720"));
        ctx.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(6);
            mc.options.getMenuBackgroundBlurriness().setValue(0);
            mc.options.getChatDelay().setValue(0.0);
            mc.options.getGuiScale().setValue(3);
            mc.options.pauseOnLostFocus = false;
            mc.options.getCloudRenderMode().setValue(net.minecraft.client.option.CloudRenderMode.OFF);
            mc.options.getEntityShadows().setValue(false);
            mc.options.getParticles().setValue(net.minecraft.particle.ParticlesMode.DECREASED);
            mc.options.language = "ru_ru";
            mc.getLanguageManager().setLanguage("ru_ru");
            mc.reloadResources();
        });
        ctx.waitTicks(200);
        ctx.getInput().resizeWindow(w, h);
        ctx.runOnClient(mc -> ConnectScreen.connect(new TitleScreen(), mc, ServerAddress.parse(addr),
                new ServerInfo("Arbuzik Land", addr, ServerInfo.ServerType.OTHER), false, null));
        ctx.waitFor(mc -> mc.world != null && mc.player != null && mc.currentScreen == null, 20 * 90);
        mark("ready");
        // ждём op (его выдаёт скрипт снаружи)
        sleep(6);
        String me = name();
        cmd("minecraft:tp @s 32 63 11.3 0 28");
        cmd("minecraft:clear @s");
        cmd("minecraft:give @s minecraft:fishing_rod");
        cmd("minecraft:recipe give @s *");
        cmd("minecraft:kill @e[type=!player,distance=..40]");
        cmd("eco set " + me + " 5000");
        cmd("рыбалка админ перезагрузить");
        cmd("рыбалка админ вайп подтверждаю");
        cmd("time set 3000");
        cmd("minecraft:weather clear");
        sleep(1);
        ctx.runOnClient(mc -> {
            mc.inGameHud.getChatHud().clear(false);
            mc.getToastManager().clear();
        });
        sleep(4);
        if (System.getenv("ARBUZIK_FISH_ZONECHECK") != null) {
            zoneCheck();
            return;
        }
        mark("REC");
        caption("Рыбалка на Arbuzik Land: всё, что умеет плагин", 4);
        sleep(4);

        // 1. главное меню
        caption("Главное меню рыбака: /рыбалка", 6);
        cmd("рыбалка");
        waitScreen();
        sleep(1.2);
        for (int s : new int[]{4, 19, 21, 23, 25, 37, 39, 41}) {
            hover(s);
            sleep(0.9);
        }
        // 2. лавка
        caption("Лавка снастей: поплавки, лески, крючки, приманки", 8);
        click(21);
        sleep(1.5);
        for (int s : new int[]{1, 10, 20, 31}) {
            hover(s);
            sleep(1.2);
            click(s);
            sleep(0.8);
        }
        hover(49);
        sleep(1.5);
        close();

        // 3. книги из данжей
        caption("Новые чары на удочку - только из сундуков данжей", 5);
        cmd("рыбалка админ книга " + me + " deep_call 3");
        cmd("рыбалка админ книга " + me + " calm_water 1");
        sleep(2);

        // 4. меню удочки
        caption("Меню удочки: Shift + ЛКМ", 6);
        selectRod();
        sleep(0.5);
        ctx.getInput().holdKey(o -> o.sneakKey);
        sleep(0.3);
        ctx.getInput().pressKey(o -> o.attackKey);
        sleep(0.3);
        ctx.getInput().releaseKey(o -> o.sneakKey);
        waitScreen();
        sleep(1.5);
        caption("Ставим поплавок, леску, крючок и приманку", 7);
        for (String n : new String[]{"Арбузный поплавок", "Шёлковая леска", "Золотой крючок", "Арбузная долька"}) {
            clickNamed(n);
            sleep(1.2);
        }
        caption("Накладываем книги с чарами", 5);
        clickNamed("Глубинный зов");
        sleep(1.2);
        clickNamed("Тихая вода");
        sleep(1.2);
        hover(19);
        sleep(2);
        hover(25);
        sleep(2.5);
        hover(37);
        sleep(1.5);
        close();

        // 5. рыбалка
        caption("Заброс - ПКМ. Ждём поклёвку", 6);
        fish(true, 2);
        caption("Каждая рыба со своей длиной, весом и ценой", 6);
        openInventory();
        hoverNamedFish();
        sleep(4);
        close();
        caption("Ещё заброс", 3);
        fish(true, 1);

        // сорвалась
        caption("Не удержал зону - рыба сорвётся", 6);
        fish(false, 1);
        sleep(1);

        // 6. турнир
        caption("Турниры каждые 3 часа: кто наловит больше", 7);
        cmd("рыбалка админ турнир старт 3");
        sleep(3);
        fish(true, 1);
        cmd("рыбалка турнир");
        waitScreen();
        sleep(2);
        hover(19);
        sleep(2.5);
        close();
        fish(true, 1);
        caption("Итоги турнира и призы", 6);
        cmd("рыбалка админ турнир стоп");
        sleep(5);

        // 7. продажа
        caption("Скупщик: цена зависит от редкости и веса", 7);
        cmd("рыбалка продать");
        waitScreen();
        sleep(1);
        hover(0);
        sleep(2);
        hover(49);
        sleep(2);
        click(49);
        sleep(2.5);
        close();

        // 8. навыки
        caption("Опыт рыбака, уровни и навыки", 8);
        cmd("рыбалка админ опыт " + me + " 1500");
        sleep(2.5);
        cmd("рыбалка навыки");
        waitScreen();
        sleep(1);
        for (int s : new int[]{20, 21, 22}) {
            hover(s);
            sleep(1.2);
            click(s);
            sleep(0.8);
        }
        hover(4);
        sleep(2);
        close();

        // 9. коллекция, рекорды, справка
        caption("Коллекция: 66 рыб в 11 водоёмах", 6);
        cmd("рыбалка коллекция");
        waitScreen();
        sleep(1);
        hover(1);
        sleep(2.5);
        hover(2);
        sleep(2);
        close();
        caption("Рекорды сервера по каждому виду", 5);
        cmd("рыбалка рекорды");
        waitScreen();
        sleep(1);
        hover(1);
        sleep(3);
        close();
        caption("Подсказки прямо в меню", 4);
        cmd("рыбалка");
        waitScreen();
        sleep(0.8);
        hover(43);
        sleep(3.5);
        close();
        caption("Скоро на Arbuzik Land!", 4);
        sleep(4);
        mark("END");
        ctx.runOnClient(mc -> mc.disconnect(new TitleScreen(), false));
        ctx.waitFor(mc -> mc.world == null, 20 * 30);
    }

    // ------------------------------------------------------------------ рыбалка

    /** Забросить, дождаться поклёвки, подсечь и провести (или нарочно упустить). */
    private void fish(boolean win, int extraSec) {
        selectRod();
        ctx.runOnClient(mc -> {
            mc.player.setYaw(0);
            mc.player.setPitch(28);
        });
        long deadline = System.currentTimeMillis() + 90_000;
        boolean fought = false;
        while (!fought && System.currentTimeMillis() < deadline) {
            // заброс: убедиться, что поплавок в воде
            if (!hookOut()) {
                sleep(0.6);
                ctx.getInput().pressKey(o -> o.useKey);
                sleep(1.5);
                continue;
            }
            if (!biting()) {
                ctx.waitTick();
                continue;
            }
            sleep(0.25);
            ctx.getInput().pressKey(o -> o.useKey);
            long until = System.currentTimeMillis() + 3_000;
            while (System.currentTimeMillis() < until && bar() == null) ctx.waitTick();
            if (bar() == null) continue; // не успели — забросим снова
            fought = true;
        }
        int cooldown = 0;
        int empty = 0;
        long started = System.currentTimeMillis();
        long seen = started;
        long until = System.currentTimeMillis() + 60_000;
        while (fought && System.currentTimeMillis() < until) {
            double[] b = bar();
            if (b == null) {
                if (++empty > 30) break;
                ctx.waitTick();
                continue;
            }
            empty = 0;
            seen = System.currentTimeMillis();
            if (win) {
                double zone = b[0], fishX = b[1];
                if (--cooldown <= 0 && zone < fishX + 3) {
                    ctx.getInput().pressKey(o -> o.useKey);
                    cooldown = zone < fishX - 20 ? 2 : 3;
                    continue;
                }
            }
            ctx.waitTick();
        }
        lastFight = fought ? String.format(java.util.Locale.ROOT, "%.1fs", (seen - started) / 1000.0) : "no-bite";
        sleep(extraSec);
    }

    private String lastFight = "";
    private int lastRarity;
    private int lastWidth;

    /** Проверка: после пары рывков зона должна падать обратно (удочка с «Приманкой» III). */
    private void zoneCheck() {
        cmd("minecraft:clear @s");
        cmd("minecraft:give @s minecraft:fishing_rod[enchantments={lure:3,luck_of_the_sea:3}]");
        sleep(1);
        selectRod();
        ctx.runOnClient(mc -> {
            mc.player.setYaw(0);
            mc.player.setPitch(28);
        });
        for (int attempt = 0; attempt < 3; attempt++) {
            long deadline = System.currentTimeMillis() + 40_000;
            while (System.currentTimeMillis() < deadline) {
                if (!hookOut()) {
                    ctx.getInput().pressKey(o -> o.useKey);
                    sleep(1.5);
                    continue;
                }
                if (biting()) break;
                ctx.waitTick();
            }
            ctx.getInput().pressKey(o -> o.useKey);
            long until = System.currentTimeMillis() + 3_000;
            while (System.currentTimeMillis() < until && bar() == null) ctx.waitTick();
            if (bar() == null) continue;
            for (int i = 0; i < 4; i++) {
                ctx.getInput().pressKey(o -> o.useKey);
                ctx.waitTicks(3);
            }
            StringBuilder sb = new StringBuilder("ZONE");
            for (int t = 0; t < 60; t++) {
                double[] b = bar();
                if (b == null) {
                    String[] ov = {""};
                    ctx.runOnClient(mc -> {
                        try {
                            Field f = InGameHud.class.getDeclaredField("overlayMessage");
                            f.setAccessible(true);
                            Object o = f.get(mc.inGameHud);
                            ov[0] = o == null ? "null" : ((Text) o).getString();
                        } catch (ReflectiveOperationException e) {
                            throw new RuntimeException(e);
                        }
                    });
                    sb.append(" [").append(ov[0]).append(']');
                    break;
                }
                sb.append(' ').append((int) b[0]);
                ctx.waitTick();
            }
            mark(sb.toString());
            break;
        }
        // борьба целиком: обычная удочка, лучшая, лучшая без нажатий
        // удочку выдаёт скрипт снаружи через консоль по отметке GIVE (команда длиннее лимита чата)
        String[][] runs = {{"plain", "2"}, {"best", "5"}, {"best-idle", "2"}};
        for (String[] r : runs) {
            cmd("minecraft:clear @s");
            mark("GIVE " + r[0]);
            sleep(3);
            for (int i = 0; i < Integer.parseInt(r[1]); i++) {
                fish(!r[0].endsWith("idle"), 1);
                mark("FIGHT " + r[0] + " " + lastFight + " редкость " + lastRarity + " зона " + lastWidth);
            }
        }
        mark("END");
        ctx.runOnClient(mc -> mc.disconnect(new TitleScreen(), false));
        ctx.waitFor(mc -> mc.world == null, 20 * 30);
    }

    private boolean hookOut() {
        boolean[] r = {false};
        ctx.runOnClient(mc -> r[0] = mc.player != null && mc.player.fishHook != null);
        return r[0];
    }

    private boolean biting() {
        boolean[] r = {false};
        ctx.runOnClient(mc -> {
            FishingBobberEntity hook = mc.player == null ? null : mc.player.fishHook;
            if (hook == null) return;
            try {
                Field f = FishingBobberEntity.class.getDeclaredField("caughtFish");
                f.setAccessible(true);
                r[0] = f.getBoolean(hook);
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
        });
        return r[0];
    }

    /** Центр зоны и позиция рыбы в пикселях шкалы, или null, если шкалы нет. */
    private double[] bar() {
        double[][] out = {null};
        ctx.runOnClient(mc -> {
            Text t;
            try {
                Field f = InGameHud.class.getDeclaredField("overlayMessage");
                f.setAccessible(true);
                t = (Text) f.get(mc.inGameHud);
                Field rem = InGameHud.class.getDeclaredField("overlayRemaining");
                rem.setAccessible(true);
                if (rem.getInt(mc.inGameHud) <= 0) return;
            } catch (ReflectiveOperationException e) {
                throw new RuntimeException(e);
            }
            if (t == null) return;
            String s = t.getString();
            if (s.isEmpty() || s.charAt(0) != '') return;
            int pen = 0;
            int z0 = -1, z1 = -1, fish = -1;
            int rarity = 0;
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '') pen += 163;
                else if (c == '' || c == '') {
                    if (z0 < 0) z0 = pen;
                    z1 = pen + 2;
                    pen += 3;
                } else if (c >= '' && c <= '') {
                    fish = pen + 4;
                    rarity = c - '\uE010' + 1;
                    pen += 10;
                } else if (c >= '' && c <= '') pen -= 1 << (c - '');
                else if (c >= '' && c <= '') pen += 1 << (c - '');
            }
            if (z0 < 0 || fish < 0) return;
            lastRarity = rarity;
            lastWidth = z1 - z0;
            out[0] = new double[]{(z0 + z1) / 2.0, fish};
        });
        return out[0];
    }

    // ------------------------------------------------------------------ меню

    private void selectRod() {
        ctx.runOnClient(mc -> {
            var inv = mc.player.getInventory();
            for (int i = 0; i < 9; i++) {
                if (inv.getStack(i).isOf(net.minecraft.item.Items.FISHING_ROD)) {
                    inv.setSelectedSlot(i);
                    return;
                }
            }
        });
        ctx.waitTicks(2);
    }

    private void openInventory() {
        ctx.setScreen(() -> new InventoryScreen(MinecraftClient.getInstance().player));
        sleep(0.8);
    }

    private void hoverNamedFish() {
        // первая рыба в инвентаре — предмет с длиной в описании; берём первый не-удочку из рюкзака
        int idx = findSlot(sl -> !sl.getStack().isEmpty()
                && !sl.getStack().isOf(net.minecraft.item.Items.FISHING_ROD)
                && sl.getStack().getName().getString().length() > 0
                && !sl.getStack().isOf(net.minecraft.item.Items.ENCHANTED_BOOK), true);
        if (idx >= 0) hoverIndex(idx);
    }

    private void waitScreen() {
        ctx.waitFor(mc -> mc.currentScreen instanceof HandledScreen<?>, 20 * 10);
        ctx.waitTicks(3);
    }

    private void close() {
        sleep(0.3);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        ctx.waitFor(mc -> mc.currentScreen == null, 20 * 5);
        sleep(0.6);
    }

    private void hover(int slot) {
        hoverIndex(slot);
    }

    private void click(int slot) {
        hoverIndex(slot);
        ctx.waitTicks(2);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
    }

    private void clickNamed(String part) {
        int idx = findSlot(sl -> sl.getStack().getName().getString().contains(part), true);
        if (idx < 0) {
            mark("missing " + part);
            return;
        }
        hoverIndex(idx);
        sleep(0.5);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
        ctx.waitTicks(3);
    }

    /** Индекс слота в окне; bottom — искать только в инвентаре игрока. */
    private int findSlot(Predicate<Slot> p, boolean bottom) {
        int[] r = {-1};
        ctx.runOnClient(mc -> {
            if (!(mc.currentScreen instanceof HandledScreen<?> hs)) return;
            var slots = hs.getScreenHandler().slots;
            for (int i = 0; i < slots.size(); i++) {
                Slot sl = slots.get(i);
                if (bottom && !(sl.inventory instanceof net.minecraft.entity.player.PlayerInventory)) continue;
                if (sl.getStack().isEmpty()) continue;
                if (p.test(sl)) {
                    r[0] = i;
                    return;
                }
            }
        });
        return r[0];
    }

    private void hoverIndex(int idx) {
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
        // плавный перевод курсора
        double[] cur = {0, 0};
        ctx.runOnClient(mc -> {
            cur[0] = mc.mouse.getX();
            cur[1] = mc.mouse.getY();
        });
        int steps = 6;
        for (int i = 1; i <= steps; i++) {
            double t = i / (double) steps;
            t = t * t * (3 - 2 * t);
            ctx.getInput().setCursorPos(cur[0] + (pos[0] - cur[0]) * t, cur[1] + (pos[1] - cur[1]) * t);
            ctx.waitTick();
        }
    }

    // ------------------------------------------------------------------ прочее

    private String name() {
        String[] n = {null};
        ctx.runOnClient(mc -> n[0] = mc.player.getName().getString());
        return n[0];
    }

    private void cmd(String c) {
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand(c));
        ctx.waitTicks(4);
    }

    private void caption(String text, double seconds) {
        mark("CAP " + seconds + " " + text);
    }

    private void mark(String text) {
        try {
            Files.writeString(marks, System.currentTimeMillis() + "|" + text + "\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    private void sleep(double seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) ctx.waitTick();
    }
}
