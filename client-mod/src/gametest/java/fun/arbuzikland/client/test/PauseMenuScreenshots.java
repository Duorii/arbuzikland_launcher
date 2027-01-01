package fun.arbuzikland.client.test;

import fun.arbuzikland.client.data.HudState;
import fun.arbuzikland.client.data.ServerState;
import fun.arbuzikland.client.screen.PauseScreen;
import fun.arbuzikland.client.ui.Anim;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import org.lwjgl.glfw.GLFW;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screen.GameMenuScreen;

import fun.arbuzikland.client.screen.ArbuzStatsScreen;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.option.VideoOptionsScreen;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Items;
import net.minecraft.screen.NamedScreenHandlerFactory;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.stat.Stats;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/**
 * Запускает настоящий Minecraft, открывает меню паузы и сохраняет скриншоты
 * (build/run/clientGameTest/screenshots). В CI идёт под Xvfb.
 *
 * Скриншот «demo» — с примерными данными сервера (задания, награда, вайп), чтобы видеть
 * заполненный вид, пока серверного плагина нет. В игре такие данные пришлёт сервер.
 */
public class PauseMenuScreenshots implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        if (System.getenv("ARBUZIK_CHAT_SERVER") != null) return; // прогон только скриншотов чата
        if (System.getenv("ARBUZIK_AUCTION") != null) return; // снимаем только окна аукциона
        if (System.getenv("ARBUZIK_EXCHANGE") != null) return; // снимаем только окна биржи
        if (System.getenv("ARBUZIK_MOD_SERVER") != null) return; // снимаем только модерацию
        if (System.getenv("ARBUZIK_FISHING") != null) return; // снимаем только рыбалку
        if (System.getenv("ARBUZIK_FISH_VIDEO") != null) return; // видео рыбалки
        if (System.getenv("ARBUZIK_PVP_SERVER") != null) return; // снимаем только PvP и приват
        if (System.getenv("ARBUZIK_WELCOME_SERVER") != null) return; // снимаем только плашки входа и PvP
        if (System.getenv("ARBUZIK_HELP_SERVER") != null) return; // снимаем только /help и /recept
        if (System.getenv("ARBUZIK_CAFE_SERVER") != null) return; // снимаем только кафе
        if (System.getenv("ARBUZIK_RANKS") != null) return; // снимаем только походки и круг чар
        if (System.getenv("ARBUZIK_LOCK_TEST_SERVER") != null) return; // проверяем только игру без главного меню
        // поменьше чанков — мир грузится быстрее на слабых CI-машинах
        ctx.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(4);
            mc.options.getSimulationDistance().setValue(5);
            // размытие на экране загрузки на программном рендере (llvmpipe) тормозит клиент,
            // а с ним и сервер (gametest шагает их вместе) — включаем обратно после загрузки мира
            mc.options.getMenuBackgroundBlurriness().setValue(0);
        });
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getClientWorld().waitForChunksRender();
            ctx.getInput().resizeWindow(1920, 1080);
            ctx.runOnClient(mc -> mc.options.getMenuBackgroundBlurriness().setValue(5));
            sp.getServer().runCommand("time set 13000");
            sp.getServer().runCommand("item replace entity @a armor.head with minecraft:iron_helmet");
            sp.getServer().runCommand("item replace entity @a armor.chest with minecraft:diamond_chestplate");
            sp.getServer().runCommand("item replace entity @a armor.feet with minecraft:golden_boots");
            sp.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:melon_slice");
            ctx.waitTicks(40);
            ctx.runOnClient(mc -> mc.getToastManager().clear());
            if (System.getenv("ARBUZIK_RESTART_ONLY") != null) {
                restartShots(ctx, sp);
                return;
            }
            if (System.getenv("ARBUZIK_HUD_ONLY") != null) {
                hudShots(ctx, sp);
                return;
            }
            if (System.getenv("ARBUZIK_PERF") != null) {
                perf(ctx);
                return;
            }

            // 1. Пустое состояние: сервер ещё ничего не прислал
            ctx.setScreen(() -> new GameMenuScreen(true)); // миксин подменит на арбузное меню
            ctx.waitForScreen(PauseScreen.class);
            waitReal(ctx, 0.25);
            ctx.takeScreenshot("pause-opening");
            waitReal(ctx, 1.6);
            ctx.takeScreenshot("pause-empty");

            // 2. С данными (как пришлёт серверный плагин)
            ctx.runOnClient(mc -> {
                long now = System.currentTimeMillis();
                ServerState.season = 12;
                ServerState.wipeAt = now + 13L * 86_400_000L + 23L * 3_600_000L;
                ServerState.seasonStartAt = now - 17L * 86_400_000L;
                ServerState.voteOpen = true;
                ServerState.quests = List.of(
                        new ServerState.Quest("Собери 32 арбуза", 21, 32, "minecraft:melon_slice"),
                        new ServerState.Quest("Поймай 5 рыб", 5, 5, "minecraft:cod"),
                        new ServerState.Quest("Слепи снеговика", 0, 1, "minecraft:carved_pumpkin"));
                ServerState.rank = "Чародей";
                ServerState.rankColor = 0xFFFF5A6E;
                ServerState.rankIcon = "rune";
                ServerState.subscription = "Арбуз+";
                ServerState.subscriptionColor = 0xFFFFB45A;
                ServerState.reward = new ServerState.Reward("Ежедневный подарок", now + 22L * 3_600_000L + 37L * 60_000L, "minecraft:emerald");
                mc.setScreen(null);
            });
            ctx.waitTicks(2);
            ctx.setScreen(() -> new GameMenuScreen(true));
            ctx.waitForScreen(PauseScreen.class);
            waitReal(ctx, 1.8);
            ctx.takeScreenshot("pause-demo");
            // пустые слоты брони — контурные силуэты, как в инвентаре
            for (String sl : new String[]{"head", "chest", "legs", "feet"}) sp.getServer().runCommand("item replace entity @a armor." + sl + " with minecraft:air");
            waitReal(ctx, 0.6);
            ctx.takeScreenshot("pause-armor-empty");
            sp.getServer().runCommand("item replace entity @a armor.head with minecraft:iron_helmet");
            sp.getServer().runCommand("item replace entity @a armor.chest with minecraft:diamond_chestplate");
            sp.getServer().runCommand("item replace entity @a armor.feet with minecraft:golden_boots");
            waitReal(ctx, 0.4);

            // 3. Наведение на пункт меню, подсказка темы, пасхалка с логотипом, все темы
            ctx.getInput().setCursorPos(300, 590);
            waitReal(ctx, 0.6);
            ctx.takeScreenshot("pause-hover");
            ctx.getInput().setCursorPos(1600, 560);
            waitReal(ctx, 0.6);
            ctx.takeScreenshot("pause-look-right");
            ctx.getInput().setCursorPos(554, 1022);
            waitReal(ctx, 0.5);
            ctx.takeScreenshot("pause-theme-tooltip");
            ctx.getInput().setCursorPos(168, 178);
            ctx.getInput().pressMouse(0);
            waitReal(ctx, 0.12);
            ctx.getInput().pressMouse(0);
            waitReal(ctx, 0.18);
            ctx.takeScreenshot("pause-logo-burst");
            for (fun.arbuzikland.client.ui.Theme th : fun.arbuzikland.client.ui.Theme.values()) {
                ctx.runOnClient(mc -> {
                    fun.arbuzikland.client.ui.Theme.set(th);
                    mc.setScreen(null);
                });
                ctx.waitTicks(2);
                ctx.setScreen(() -> new GameMenuScreen(true));
                ctx.waitForScreen(PauseScreen.class);
                ctx.getInput().setCursorPos(1312, 376);
                waitReal(ctx, 1.8);
                ctx.takeScreenshot("pause-theme-" + th.id);
            }
            ctx.runOnClient(mc -> fun.arbuzikland.client.ui.Theme.set(fun.arbuzikland.client.ui.Theme.ARBUZ));
            // окно «Эффекты»: открывается отдельным экраном, строка переключается настоящим кликом мыши
            ctx.runOnClient(mc -> mc.setScreen(new fun.arbuzikland.client.screen.EffectsScreen(mc.currentScreen)));
            waitReal(ctx, 0.8);
            int[] snowRow = ctx.computeOnClient(mc -> {
                double k = mc.getWindow().getScaleFactor();
                float[] c = ((fun.arbuzikland.client.screen.EffectsScreen) mc.currentScreen).rowCenter(1);
                return new int[]{(int) (c[0] * k), (int) (c[1] * k)};
            });
            boolean snowBefore = ctx.computeOnClient(mc -> fun.arbuzikland.client.data.ClientConfig.get().fxSnow);
            ctx.getInput().setCursorPos(snowRow[0], snowRow[1]);
            waitReal(ctx, 0.3);
            ctx.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT);
            waitReal(ctx, 0.5);
            boolean snowAfter = ctx.computeOnClient(mc -> fun.arbuzikland.client.data.ClientConfig.get().fxSnow);
            if (snowAfter == snowBefore) throw new AssertionError("клик по «Снегопад» не переключил настройку");
            ctx.takeScreenshot("pause-effects");
            ctx.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT);
            waitReal(ctx, 0.3);
            ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
            ctx.waitForScreen(PauseScreen.class);
            waitReal(ctx, 0.4);
            if (System.getenv("ARBUZIK_PAUSE_ONLY") != null) {
                ctx.runOnClient(mc -> ((PauseScreen) mc.currentScreen).showExitDialog());
                waitReal(ctx, 0.8);
                ctx.takeScreenshot("pause-exit-dialog");
                recordVideo(ctx);
                return;
            }
            ctx.runOnClient(mc -> ((PauseScreen) mc.currentScreen).showExitDialog());
            waitReal(ctx, 0.8);
            ctx.takeScreenshot("pause-exit-dialog");
            ctx.runOnClient(mc -> mc.setScreen(null));
            ctx.waitTicks(2);

            // 4. Своя статистика (накручиваем немного цифр, чтобы было что показать)
            sp.getServer().runOnServer(server -> {
                ServerPlayerEntity pl = server.getPlayerManager().getPlayerList().get(0);
                var h = pl.getStatHandler();
                h.setStat(pl, Stats.CUSTOM.getOrCreateStat(Stats.PLAY_TIME), 20 * 60 * (60 * 41 + 17));
                h.setStat(pl, Stats.CUSTOM.getOrCreateStat(Stats.WALK_ONE_CM), 4_830_000);
                h.setStat(pl, Stats.CUSTOM.getOrCreateStat(Stats.SPRINT_ONE_CM), 2_110_000);
                h.setStat(pl, Stats.CUSTOM.getOrCreateStat(Stats.JUMP), 12_480);
                h.setStat(pl, Stats.CUSTOM.getOrCreateStat(Stats.DEATHS), 14);
                h.setStat(pl, Stats.CUSTOM.getOrCreateStat(Stats.MOB_KILLS), 1_284);
                h.setStat(pl, Stats.CUSTOM.getOrCreateStat(Stats.PLAYER_KILLS), 3);
                h.setStat(pl, Stats.CUSTOM.getOrCreateStat(Stats.DAMAGE_DEALT), 182_400);
                h.setStat(pl, Stats.CUSTOM.getOrCreateStat(Stats.DAMAGE_TAKEN), 61_200);
                h.setStat(pl, Stats.CUSTOM.getOrCreateStat(Stats.FISH_CAUGHT), 57);
                h.setStat(pl, Stats.CUSTOM.getOrCreateStat(Stats.TRADED_WITH_VILLAGER), 96);
                int[] mined = {8420, 3310, 1902, 1210, 640, 212};
                Block[] blocks = {Blocks.STONE, Blocks.DEEPSLATE, Blocks.DIRT, Blocks.MELON, Blocks.OAK_LOG, Blocks.IRON_ORE};
                for (int i = 0; i < blocks.length; i++) h.setStat(pl, Stats.MINED.getOrCreateStat(blocks[i]), mined[i]);
                h.setStat(pl, Stats.CRAFTED.getOrCreateStat(Items.TORCH), 420);
                h.setStat(pl, Stats.CRAFTED.getOrCreateStat(Items.BREAD), 133);
                int[] killed = {512, 344, 201, 120, 64, 43};
                EntityType<?>[] mobs = {EntityType.ZOMBIE, EntityType.SKELETON, EntityType.CREEPER, EntityType.SPIDER, EntityType.ENDERMAN, EntityType.DROWNED};
                for (int i = 0; i < mobs.length; i++) h.setStat(pl, Stats.KILLED.getOrCreateStat(mobs[i]), killed[i]);
            });
            ctx.setScreen(() -> new ArbuzStatsScreen(null));
            ctx.waitForScreen(ArbuzStatsScreen.class);
            waitReal(ctx, 0.45);
            ctx.takeScreenshot("stats-opening");
            ctx.getInput().setCursorPos(500, 440);
            waitReal(ctx, 2.0);
            ctx.takeScreenshot("stats");

            if (System.getenv("ARBUZIK_STATS_VIDEO") != null) {
                recordStats(ctx);
                return;
            }

            // 5. Настройки и графика (ванильные экраны в арбузной коже)
            ctx.getInput().setCursorPos(960, 300);
            ctx.runOnClient(mc -> mc.setScreen(new OptionsScreen(null, mc.options)));
            waitReal(ctx, 0.6);
            ctx.takeScreenshot("options");
            ctx.runOnClient(mc -> mc.setScreen(new VideoOptionsScreen(null, mc, mc.options)));
            waitReal(ctx, 0.6);
            ctx.takeScreenshot("video-options");

            // 6. Окна с инвентарём
            sp.getServer().runCommand("give @a minecraft:melon_slice 48");
            sp.getServer().runCommand("give @a minecraft:diamond_sword");
            sp.getServer().runCommand("give @a minecraft:oak_log 23");
            sp.getServer().runCommand("give @a minecraft:iron_ingot 17");
            sp.getServer().runCommand("give @a minecraft:lapis_lazuli 12");
            sp.getServer().runCommand("give @a minecraft:coal 9");
            ctx.waitTicks(5);
            ctx.runOnClient(mc -> {
                mc.getToastManager().clear();
                mc.inGameHud.getChatHud().clear(false);
                mc.setScreen(new InventoryScreen(mc.player));
            });
            waitReal(ctx, 0.5);
            ctx.takeScreenshot("container-inventory");
            Block[] stations = {Blocks.CRAFTING_TABLE, Blocks.FURNACE, Blocks.ANVIL, Blocks.ENCHANTING_TABLE, Blocks.STONECUTTER, Blocks.CHEST};
            String[] names = {"crafting", "furnace", "anvil", "enchanting", "stonecutter", "chest"};
            for (int i = 0; i < stations.length; i++) {
                Block b = stations[i];
                ctx.runOnClient(mc -> mc.setScreen(null));
                sp.getServer().runOnServer(server -> {
                    ServerPlayerEntity pl = server.getPlayerManager().getPlayerList().get(0);
                    ServerWorld w = pl.getEntityWorld();
                    BlockPos pos = pl.getBlockPos().add(2, 0, 0);
                    w.setBlockState(pos, b.getDefaultState());
                    NamedScreenHandlerFactory f = w.getBlockState(pos).createScreenHandlerFactory(w, pos);
                    if (f != null) pl.openHandledScreen(f);
                });
                ctx.waitTicks(4);
                ctx.runOnClient(mc -> mc.getToastManager().clear());
                waitReal(ctx, 0.4);
                ctx.takeScreenshot("container-" + names[i]);
            }
            ctx.runOnClient(mc -> mc.setScreen(null));
            ctx.waitTicks(2);

            hudShots(ctx, sp);

            // 8. Видео анимаций: подменённые часы, ровно 30 кадров в секунду
            recordVideo(ctx);
        }
    }

    /**
     * Тост о перезагрузке (arbuzik:restart от ArbuzikLand_Restart): за 30 и 5 минут, последняя минута, отмена.
     * Если задан ARBUZIK_RESTART_FALLBACK (файл «ключ<TAB>JSON» с текстами плагина) — ещё запасной вариант
     * без мода: чат, боссбар и титр, как их отправит сервер.
     */
    private static void restartShots(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        sp.getServer().runCommand("time set 6000");
        ctx.runOnClient(mc -> {
            mc.getToastManager().clear();
            mc.inGameHud.getChatHud().clear(false);
            HudState.apply("""
                    {"coins":83385,"slices":2500,"tps":19.9,"maxPlayers":500,"season_no":12,"wipeAt":%d,"rank":"Фермер","rankColor":"#5FD08A",
                     "today":{"kills":4,"deaths":1},"season":{"kills":57,"deaths":19}}
                    """.formatted(System.currentTimeMillis() + 13L * 86_400_000L + 5L * 3_600_000L));
            fun.arbuzikland.client.hud.RestartToast.apply("{\"state\":\"pending\",\"left\":1800,\"time\":\"12:00\",\"reason\":\"Плановая перезагрузка\",\"notify\":true}");
        });
        waitReal(ctx, 0.12);
        ctx.takeScreenshot("restart-slide-in");
        waitReal(ctx, 1.2);
        ctx.takeScreenshot("restart-30");
        ctx.runOnClient(mc -> fun.arbuzikland.client.hud.RestartToast.apply("{\"state\":\"pending\",\"left\":300,\"time\":\"12:00\",\"notify\":true}"));
        waitReal(ctx, 1.2);
        ctx.takeScreenshot("restart-5");
        // с эффектами зелий тост встаёт под их значки
        sp.getServer().runCommand("effect give @a minecraft:speed 120 1");
        sp.getServer().runCommand("effect give @a minecraft:night_vision 120 0");
        ctx.runOnClient(mc -> fun.arbuzikland.client.hud.RestartToast.apply("{\"state\":\"pending\",\"left\":42,\"time\":\"12:00\",\"notify\":true}"));
        waitReal(ctx, 1.2);
        ctx.takeScreenshot("restart-last-minute");
        sp.getServer().runCommand("effect clear @a");
        ctx.runOnClient(mc -> fun.arbuzikland.client.hud.RestartToast.apply("{\"state\":\"cancel\",\"left\":0,\"time\":\"12:00\",\"notify\":true}"));
        waitReal(ctx, 1.2);
        ctx.takeScreenshot("restart-cancel");
        ctx.runOnClient(mc -> fun.arbuzikland.client.hud.RestartToast.apply("{\"state\":\"now\",\"left\":0,\"time\":\"12:00\",\"notify\":true}"));
        waitReal(ctx, 1.2);
        ctx.takeScreenshot("restart-now");

        String fallback = System.getenv("ARBUZIK_RESTART_FALLBACK");
        if (fallback == null) return;
        java.util.Map<String, String> t = new java.util.HashMap<>();
        try {
            for (String line : java.nio.file.Files.readAllLines(java.nio.file.Path.of(fallback))) {
                int tab = line.indexOf('\t');
                if (tab > 0) t.put(line.substring(0, tab), line.substring(tab + 1));
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
        ctx.runOnClient(mc -> fun.arbuzikland.client.hud.RestartToast.onDisconnect());
        sp.getServer().runCommand("bossbar add arbuzik:restart \"\"");
        sp.getServer().runCommand("bossbar set arbuzik:restart name " + t.get("bossbar"));
        sp.getServer().runCommand("bossbar set arbuzik:restart color pink");
        sp.getServer().runCommand("bossbar set arbuzik:restart style notched_10");
        sp.getServer().runCommand("bossbar set arbuzik:restart value 17");
        sp.getServer().runCommand("bossbar set arbuzik:restart players @a");
        sp.getServer().runCommand("tellraw @a " + t.get("warn"));
        waitReal(ctx, 1.0);
        ctx.takeScreenshot("restart-fallback");
        sp.getServer().runCommand("title @a times 0 40 10");
        sp.getServer().runCommand("title @a subtitle " + t.get("final-subtitle"));
        sp.getServer().runCommand("title @a title " + t.get("final-title"));
        sp.getServer().runCommand("bossbar set arbuzik:restart color red");
        sp.getServer().runCommand("bossbar set arbuzik:restart value 1");
        waitReal(ctx, 0.6);
        ctx.takeScreenshot("restart-fallback-final");
        sp.getServer().runCommand("bossbar remove arbuzik:restart");
    }

    /** HUD, скорборд, TAB (с демо-игроками), редактор HUD. */
    private static void hudShots(ClientGameTestContext ctx, TestSingleplayerContext sp) {
    // 7. HUD и меню TAB с данными сервера (как пришлёт ArbuzikLand_Hud)
        sp.getServer().runCommand("time set 6000");
        sp.getServer().runCommand("xp add @a 7 levels");
        sp.getServer().runCommand("xp add @a 30 points");
        ctx.runOnClient(mc -> {
            mc.getToastManager().clear();
            mc.inGameHud.getChatHud().clear(false);
            HudState.apply("""
                    {"coins":83385,"slices":2500,"tps":19.9,"maxPlayers":500,"season_no":12,"wipeAt":%d,"rank":"Модер","rankColor":"#FFB703",
                     "today":{"kills":4,"deaths":1},"season":{"kills":57,"deaths":19},
                     "dangerous":[{"name":"Arbuzinka","kills":9},{"name":"Steve","kills":6},{"name":"Alex","kills":3}],
                     "friends":[{"name":"Arbuzinka","online":true},{"name":"Alex","online":true},{"name":"Kotik","online":false}],
                     "friendRequests":["Steve"],
                     "rankIcon":"moder",
                     "players":{"Player0":{"rank":"Модер","rankColor":"#FFB703","order":80,"rankIcon":"moder"},
                                "Arbuzinka":{"rank":"Чародей","rankColor":"#FF5A6E","order":40,"friend":true,"rankIcon":"rune"},
                                "MegaFisher":{"rank":"Ютуб","rankColor":"#FF3B3B","order":60,"rankIcon":"youtube"},
                                "Alex":{"rank":"Воин","rankColor":"#7FC8FF","order":10,"friend":true,"rankIcon":"sword"},
                                "Dimon4ik":{"rank":"Тик-Ток","rankColor":"#25F4EE","order":55,"rankIcon":"tiktok"},
                                "KaktusPlay":{"rank":"Твич","rankColor":"#A970FF","order":50,"rankIcon":"twitch"},
                                "EnderBoy":{"rank":"Админ","rankColor":"#FF4D6D","order":90,"rankIcon":"admin"},
                                "FrogMan":{"rank":"Хелпер","rankColor":"#8ECAE6","order":70,"rankIcon":"helper"},
                                "MrWatermelon":{"rank":"Колдун","rankColor":"#C08CFF","order":30,"rankIcon":"scroll"},
                                "Krolik1337":{"rank":"Рыцарь","rankColor":"#FFC46B","order":20,"rankIcon":"shield"},
                                "SanyaTop":{"rank":"Крестьянин","rankColor":"#9BD77A","order":0,"rankIcon":"sprout"}}}
                    """.formatted(System.currentTimeMillis() + 13L * 86_400_000L + 5L * 3_600_000L));
        });
        ctx.waitTicks(10);
        waitReal(ctx, 1.0);
        ctx.takeScreenshot("hud");
        // пополнение: монеты и ломтики растут, над плашками всплывает «+N»
        ctx.runOnClient(mc -> HudState.apply("{\"coins\":83635,\"slices\":2530}"));
        waitReal(ctx, 0.45);
        ctx.takeScreenshot("hud-income");
        // TAB с толпой: демо-игроки (в одиночной игре в списке только ты)
        ctx.runOnClient(mc -> {
            String[] names = {"Arbuzinka", "MegaFisher", "Alex", "Dimon4ik", "KaktusPlay", "EnderBoy", "FrogMan",
                    "MrWatermelon", "Krolik1337", "SanyaTop", "DraGoN1337", "Lolika_", "NeronYT", "FixPlay", "Denis_228",
                    "PandaMaster", "ZxcMaks", "ArbuzikFan", "Steve", "Kotik"};
            int[] lat = {24, 48, 75, 130, 35, 260, 61, 18, 95, 510, 42, 33, 150, 88, 27, 70, 220, 12, 55, 40};
            java.util.List<net.minecraft.client.network.PlayerListEntry> demo = new java.util.ArrayList<>();
            for (int i = 0; i < names.length; i++) {
                int l = lat[i];
                demo.add(new net.minecraft.client.network.PlayerListEntry(
                        new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(names[i].getBytes()), names[i]), false) {
                    {
                        setLatency(l);
                    }
                });
            }
            fun.arbuzikland.client.hud.TabPanel.demoEntries = demo;
        });
        ctx.waitTicks(2);
        ctx.getInput().holdKey(GLFW.GLFW_KEY_TAB);
        waitReal(ctx, 0.6);
        ctx.takeScreenshot("tab");
        ctx.getInput().releaseKey(GLFW.GLFW_KEY_TAB);
        waitReal(ctx, 0.3);
        ctx.takeScreenshot("hud-crowd");
        ctx.runOnClient(mc -> fun.arbuzikland.client.hud.TabPanel.demoEntries = null);
        ctx.waitTicks(2);

        // 7б. Редактор HUD (Esc → «Свой HUD») и пример своей раскладки
        ctx.runOnClient(mc -> mc.setScreen(new fun.arbuzikland.client.hud.HudEditorScreen(null)
                .select(fun.arbuzikland.client.hud.HudLayout.SCOREBOARD)));
        waitReal(ctx, 0.8);
        ctx.takeScreenshot("hud-editor");
        ctx.runOnClient(mc -> {
            mc.setScreen(null);
            var sb = fun.arbuzikland.client.data.ClientConfig.hud("scoreboard");
            sb.fx = 0; sb.fy = 0.35f; sb.scale = 0.85f; sb.bg = 0.25f;
            var co = fun.arbuzikland.client.data.ClientConfig.hud("coords");
            co.visible = false;
            var mo = fun.arbuzikland.client.data.ClientConfig.hud("money");
            mo.fx = 1; mo.fy = 0; mo.scale = 1.3f;
        });
        waitReal(ctx, 0.5);
        ctx.takeScreenshot("hud-custom");
        ctx.runOnClient(mc -> {
            var sb2 = fun.arbuzikland.client.data.ClientConfig.hud("scoreboard");
            sb2.ew = 30; sb2.eh = 40; sb2.bg = 1; sb2.scale = 1; sb2.fx = 1; sb2.fy = 0.6f;
            var co2 = fun.arbuzikland.client.data.ClientConfig.hud("coords");
            co2.visible = true; co2.ew = 40; co2.eh = 6;
            mc.setScreen(new fun.arbuzikland.client.hud.HudEditorScreen(null)
                    .select(fun.arbuzikland.client.hud.HudLayout.SCOREBOARD));
        });
        waitReal(ctx, 0.8);
        ctx.takeScreenshot("hud-resized");
        ctx.runOnClient(mc -> {
            var sb3 = fun.arbuzikland.client.data.ClientConfig.hud("scoreboard");
            sb3.ew = -20; sb3.eh = -26; sb3.scale = 0.6f;
            mc.setScreen(null);
        });
        waitReal(ctx, 0.5);
        ctx.takeScreenshot("hud-small");
        ctx.runOnClient(mc -> mc.setScreen(null));
        ctx.runOnClient(mc -> fun.arbuzikland.client.data.ClientConfig.get().hud.clear());
        ctx.waitTicks(2);
    }

    private static final double FPS = 30;
    private static int frame = 0;

    private static void recordVideo(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.getToastManager().clear());
        ctx.getInput().setCursorPos(1000, 700);
        Anim.fakeClock = 100;
        ctx.setScreen(() -> new GameMenuScreen(true));
        ctx.waitForScreen(PauseScreen.class);
        frames(ctx, 1.5);                                   // появление
        float[] ys = {510, 590, 670, 750};
        for (float y : ys) {                                // пробегаем мышкой по меню
            ctx.getInput().setCursorPos(300, y);
            frames(ctx, 0.22);
        }
        ctx.getInput().setCursorPos(350, 402);              // «Продолжить»
        frames(ctx, 1.4);
        ctx.getInput().setCursorPos(1312, 260);             // слот брони
        frames(ctx, 0.5);
        ctx.getInput().setCursorPos(1600, 560);             // быстрый доступ
        frames(ctx, 0.5);
        ctx.getInput().setCursorPos(350, 844);              // «Выход»
        frames(ctx, 0.4);
        ctx.getInput().pressMouse(0);
        frames(ctx, 1.0);                                   // диалог выхода
        ctx.getInput().setCursorPos(960, 619);
        frames(ctx, 0.5);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);      // закрыть диалог
        frames(ctx, 0.6);
        ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);      // вернуться в игру
        frames(ctx, 0.4);
        Anim.fakeClock = -1;
    }

    /** Иконки статистики: сначала в покое, потом мышка обходит все 12 плиток. */
    private static void recordStats(ClientGameTestContext ctx) {
        ctx.getInput().setCursorPos(1210, 60);
        Anim.fakeClock = 100;
        ctx.setScreen(() -> new ArbuzStatsScreen(null));
        ctx.waitForScreen(ArbuzStatsScreen.class);
        frames(ctx, 2.2);
        for (int i = 0; i < 12; i++) {
            ctx.getInput().setCursorPos(80 + (i % 4) * 280 + 131, 150 + (i / 4) * 214 + 98);
            frames(ctx, 0.9);
        }
        ctx.setScreen(() -> new GameMenuScreen(true));
        ctx.waitForScreen(PauseScreen.class);
        frames(ctx, 1.0);
        int[][] tiles = {{1554, 339}, {1746, 339}, {1554, 399}, {1746, 399}};
        for (int[] t : tiles) {
            ctx.getInput().setCursorPos(t[0], t[1]);
            frames(ctx, 0.8);
        }
        Anim.fakeClock = -1;
    }

    private static void frames(ClientGameTestContext ctx, double seconds) {
        int n = (int) Math.round(seconds * FPS);
        for (int i = 0; i < n; i++) {
            Anim.fakeClock += 1.0 / FPS;
            ctx.waitTick();
            ctx.takeScreenshot(TestScreenshotOptions.of(String.format("video_f%04d", frame++)).disableCounterPrefix());
        }
    }

    /** Ждать реальное время (анимации идут по часам, а не по тикам). */
    /** Замер: сколько миллисекунд уходит на кадр без меню и с Esc-меню (каждый тик теста — один кадр). */
    private static void perf(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> mc.options.getMenuBackgroundBlurriness().setValue(5));
        double world = frameMs(ctx, 200);
        ctx.setScreen(() -> new GameMenuScreen(true));
        ctx.waitForScreen(PauseScreen.class);
        waitReal(ctx, 1.5);
        double pause = frameMs(ctx, 200);
        System.out.printf("PERF world=%.2f ms/frame, pause=%.2f ms/frame, menu cost=%.2f ms%n", world, pause, pause - world);
        ctx.runOnClient(mc -> fun.arbuzikland.client.data.ClientConfig.get().fxBlur = true);
        System.out.printf("PERF pause с размытием=%.2f%n", frameMs(ctx, 120));
        ctx.runOnClient(mc -> fun.arbuzikland.client.data.ClientConfig.get().fxBlur = false);
        System.out.printf("PERF pause без размытия=%.2f%n", frameMs(ctx, 120));
        ctx.runOnClient(mc -> { var c = fun.arbuzikland.client.data.ClientConfig.get(); c.fxSnow = false; });
        System.out.printf("PERF  + без снега=%.2f%n", frameMs(ctx, 120));
        ctx.runOnClient(mc -> { var c = fun.arbuzikland.client.data.ClientConfig.get(); c.fxParticles = false; });
        System.out.printf("PERF  + без частиц=%.2f%n", frameMs(ctx, 120));
        ctx.runOnClient(mc -> { var c = fun.arbuzikland.client.data.ClientConfig.get(); c.fxMelons = false; });
        System.out.printf("PERF  + без арбузов=%.2f%n", frameMs(ctx, 120));
        ctx.runOnClient(mc -> { var c = fun.arbuzikland.client.data.ClientConfig.get(); c.animations = false; });
        System.out.printf("PERF  + без анимаций=%.2f%n", frameMs(ctx, 120));
        for (String part : new String[]{"back", "left", "bottom", "center", "right"}) {
            System.setProperty("arbuzik.perfSkip", part);
            System.out.printf("PERF  без анимаций и без %s=%.2f%n", part, frameMs(ctx, 120));
        }
        System.setProperty("arbuzik.perfSkip", "back,left,bottom,center,right");
        System.out.printf("PERF  пустой экран=%.2f%n", frameMs(ctx, 120));
        System.setProperty("arbuzik.perfSkip", "");
        ctx.runOnClient(mc -> { var c = fun.arbuzikland.client.data.ClientConfig.get(); c.animations = c.fxSnow = c.fxParticles = c.fxMelons = true; });
        ctx.setScreen(() -> null);
    }

    private static double frameMs(ClientGameTestContext ctx, int frames) {
        ctx.waitTicks(20);
        long t0 = System.nanoTime();
        ctx.waitTicks(frames);
        return (System.nanoTime() - t0) / 1e6 / frames;
    }

    private static void waitReal(ClientGameTestContext ctx, double seconds) {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (System.nanoTime() < end) ctx.waitTick();
    }
}
