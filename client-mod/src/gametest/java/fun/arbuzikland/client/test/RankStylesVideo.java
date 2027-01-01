package fun.arbuzikland.client.test;

import com.mojang.authlib.GameProfile;
import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.RankStyles;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.network.OtherClientPlayerEntity;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityPose;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Походки рангов и круг чар в настоящей игре: ARBUZIK_RANKS=1 — скриншоты и проверки, ARBUZIK_RANKS=video — ещё и кадры
 * для видео (rank-v-XXXX.png, по кадру на тик, 20 в секунду), ARBUZIK_RANKS=адрес:порт —
 * проверка на настоящем сервере. Игроки ненастоящие и живут только на клиенте.
 */
public class RankStylesVideo implements FabricClientGameTest {
    private static final String[] NAMES = {"Krestyanin", "Voin", "Rycar", "Koldun", "Charodey"};
    private static final int Y = -60;

    private ClientGameTestContext ctx;
    private final List<OtherClientPlayerEntity> actors = new ArrayList<>();
    private double z = 0;
    private Vec3d cam = Vec3d.ZERO;
    /** Строй: в шеренгу (видно спереди) или в колонну (видно сбоку). */
    private boolean column = false;
    private int frame = 0, closeFrom;
    private boolean video;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        String mode = System.getenv("ARBUZIK_RANKS");
        if (mode == null) return;
        this.ctx = ctx;
        video = mode.equals("video");
        ctx.runOnClient(mc -> {
            mc.options.getViewDistance().setValue(5);
            mc.options.getMenuBackgroundBlurriness().setValue(0);
            mc.options.pauseOnLostFocus = false;
        });
        if (mode.contains(":")) {
            server(mode);
            return;
        }
        try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
            sp.getServer().runCommand("gamerule minecraft:advance_time false");
            sp.getServer().runCommand("time set 1000");
            sp.getServer().runCommand("gamemode creative @a");
            sp.getClientWorld().waitForChunksRender();
            ctx.runOnClient(mc -> {
                mc.getWindow().setWindowedSize(1280, 720);
                mc.options.hudHidden = true;
                RankStyles.apply("""
                        {"v":1,"players":{
                        "Krestyanin":{"rank":"krestyanin","styles":[]},
                        "Voin":{"rank":"voin","styles":["walk"]},
                        "Rycar":{"rank":"rycar","styles":["walk","trail"]},
                        "Koldun":{"rank":"koldun","styles":["walk","trail","animated"]},
                        "Charodey":{"rank":"charodey","styles":["walk","trail","animated","circle"]}}}""");
                for (int i = 0; i < NAMES.length; i++) {
                    OtherClientPlayerEntity e = new OtherClientPlayerEntity(mc.world, new GameProfile(new UUID(7, i), NAMES[i]));
                    e.setId(900_000 + i);
                    mc.world.addEntity(e);
                    actors.add(e);
                }
                place(mc);
            });
            ctx.waitTicks(10);

            ctx.runOnClient(mc -> mc.options.getFov().setValue(48));
            view(sp, 2.5, 1.0, 7.4, 180, 11);
            move(30, 0.2158, false);
            shot("walk-front");
            move(30, 0.2806, true);
            shot("run-front");
            column = true;
            ctx.runOnClient(this::place);
            view(sp, 9.5, 0.9, 4.2, 90, 8);
            move(5, 0.2158, false); // доехать до новых мест
            move(25, 0.2158, false);
            shot("walk-side");
            move(30, 0.2806, true);
            shot("run-side");

            // в бою — обычная анимация
            ctx.runOnClient(mc -> actors.forEach(a -> a.swingHand(Hand.MAIN_HAND)));
            move(14, 0.2806, true);
            shot("run-side-fight");

            // броня, плащ с элитрами и предметы в руках
            ctx.runOnClient(mc -> actors.forEach(a -> {
                a.equipStack(EquipmentSlot.HEAD, new ItemStack(Items.NETHERITE_HELMET));
                a.equipStack(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
                a.equipStack(EquipmentSlot.LEGS, new ItemStack(Items.GOLDEN_LEGGINGS));
                a.equipStack(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                a.equipStack(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
            }));
            move(70, 0.2806, true);
            shot("run-side-armor");

            column = false;
            ctx.runOnClient(this::place);
            ctx.runOnClient(mc -> mc.options.getFov().setValue(70));
            // частицы за спиной и живые плашки в чате
            view(sp, 4, 1.0, -4.6, 0, 12);
            move(40, 0.2806, true);
            shot("trail-run");
            move(30, 0, false);
            shot("trail-stand");
            ctx.runOnClient(mc -> {
                mc.options.hudHidden = false;
                Style ranks = Style.EMPTY.withFont(new StyleSpriteSource.Font(Identifier.of("arbuzik", "ranks")));
                for (String s : new String[]{"\ue022", "\ue023", "\ue024"}) {
                    mc.inGameHud.getChatHud().addMessage(Text.literal(s).setStyle(ranks)
                            .append(Text.literal(" Ник: привет!").setStyle(Style.EMPTY.withFont(StyleSpriteSource.DEFAULT))));
                }
            });
            for (int i = 0; i < 4; i++) {
                try {
                    Thread.sleep(600); // плашки живут по настоящему времени
                } catch (InterruptedException e) {
                    throw new RuntimeException(e);
                }
                ctx.waitTick();
                shot("badge-" + i);
            }
            ctx.runOnClient(mc -> mc.options.hudHidden = true);

            // круг: крадётся — гаснет
            view(sp, 4, 2.6, 4.2, 180, 32);
            move(25, 0, false);
            shot("circle");
            ctx.runOnClient(mc -> actors.forEach(a -> a.setPose(EntityPose.CROUCHING)));
            move(12, 0, false);
            shot("circle-sneak");
            ctx.runOnClient(mc -> actors.forEach(a -> a.setPose(EntityPose.STANDING)));
            sp.getServer().runCommand("time set 18000");
            move(25, 0, false);
            shot("circle-night");

            // круг крупно: раскрытие и вращение
            sp.getServer().runCommand("time set 13500");
            view(sp, 5.7, 2.0, 2.6, 180, 42);
            ctx.runOnClient(mc -> actors.forEach(a -> a.setPose(EntityPose.CROUCHING)));
            move(8, 0, false);
            ctx.runOnClient(mc -> actors.forEach(a -> a.setPose(EntityPose.STANDING)));
            closeFrom = frame;
            move(12, 0, false);
            shot("circle-open");
            move(video ? 110 : 20, 0, false);
            shot("circle-close");
            System.out.println("ARBUZIK_CLOSE_FROM " + closeFrom);
            view(sp, 5.7, 3.0, 14, 180, 12);
            move(3, 0, false);
            shot("circle-far");

            // свой круг от первого лица
            ctx.runOnClient(mc -> RankStyles.apply("{\"players\":{\"" + mc.player.getGameProfile().name()
                    + "\":{\"rank\":\"charodey\",\"styles\":[\"walk\",\"circle\"]}}}"));
            sp.getServer().runCommand("time set 1000");
            view(sp, 20, 0, 20, 0, 75);
            move(25, 0, false);
            shot("first-person");
            ctx.runOnClient(mc -> mc.options.setPerspective(Perspective.THIRD_PERSON_BACK));
            view(sp, 20, 0, 20, 0, 15);
            move(15, 0, false);
            shot("third-person");
            ctx.runOnClient(mc -> {
                ClientConfig.get().fxRankCircle = false;
                mc.options.setPerspective(Perspective.FIRST_PERSON);
            });
            view(sp, 20, 0, 20, 0, 75);
            ctx.waitTicks(3);
            shot("circle-off");
            ctx.runOnClient(mc -> {
                ClientConfig.get().fxRankCircle = true;
                mc.options.hudHidden = false;
                mc.setScreen(new fun.arbuzikland.client.screen.EffectsScreen(null));
            });
            ctx.waitTicks(15);
            shot("effects");
            ctx.runOnClient(mc -> {
                mc.setScreen(null);
                actors.forEach(a -> mc.world.removeEntity(a.getId(), Entity.RemovalReason.DISCARDED));
            });
        }
    }

    /**
     * Настоящий сервер с ArbuzikLand_Ranks: ждём, пока скрипт снаружи выдаст игроку ранг Чародея
     * (консоль: ranks give <ник> charodey 1), и проверяем, что пакет дошёл и круг виден.
     */
    private void server(String addr) {
        ctx.waitTicks(100);
        join(addr);
        ctx.runOnClient(mc -> mc.options.setPerspective(Perspective.THIRD_PERSON_BACK));
        ctx.waitFor(mc -> {
            RankStyles.Style s = RankStyles.of(mc.player.getGameProfile().name());
            return s.circle() && s.gait() == RankStyles.Gait.CHARODEY && s.trail() == RankStyles.Gait.CHARODEY;
        }, 20 * 60);
        ctx.getInput().holdKeyFor(o -> o.forwardKey, 30);
        ctx.waitTicks(20);
        shot("server");
        circle(false, "круг");
        ctx.waitTicks(30);
        shot("server-off");
        leave();
        join(addr); // выбор переживает перезаход
        ctx.waitFor(mc -> RankStyles.of(mc.player.getGameProfile().name()).gait() == RankStyles.Gait.CHARODEY, 20 * 60);
        ctx.waitTicks(20);
        ctx.runOnClient(mc -> {
            if (RankStyles.of(mc.player.getGameProfile().name()).circle()) throw new AssertionError("круг вернулся сам");
        });
        circle(true, "circle");
        leave();
    }

    private void join(String addr) {
        ctx.runOnClient(mc -> ConnectScreen.connect(new TitleScreen(), mc, ServerAddress.parse(addr),
                new ServerInfo("Arbuzik Land", addr, ServerInfo.ServerType.OTHER), false, null));
        ctx.waitFor(mc -> mc.world != null && mc.player != null && mc.currentScreen == null, 20 * 60);
        ctx.waitFor(mc -> !RankStyles.isEmpty(), 20 * 60);
    }

    private void circle(boolean shown, String command) {
        ctx.runOnClient(mc -> mc.player.networkHandler.sendChatCommand(command));
        ctx.waitFor(mc -> {
            RankStyles.Style s = RankStyles.of(mc.player.getGameProfile().name());
            return s.circle() == shown && s.gait() == RankStyles.Gait.CHARODEY && s.trail() == RankStyles.Gait.CHARODEY;
        }, 20 * 30);
    }

    private void leave() {
        ctx.runOnClient(mc -> {
            mc.world.disconnect(Text.literal("конец проверки"));
            mc.disconnect(new TitleScreen(), false);
        });
        ctx.waitFor(mc -> RankStyles.isEmpty(), 20 * 10); // после выхода ранги забыты
    }

    /** Камера — сам игрок в творческом полёте; z отсчитывается от строя актёров. */
    private void view(TestSingleplayerContext sp, double x, double up, double dz, float yaw, float pitch) {
        cam = new Vec3d(x, Y + up, dz);
        sp.getServer().runCommand("tp @p " + x + " " + cam.y + " " + (z + dz) + " " + yaw + " " + pitch);
        ctx.runOnClient(mc -> {
            mc.player.getAbilities().flying = up > 0;
            mc.player.sendAbilitiesUpdate();
        });
        ctx.waitTicks(4);
    }

    private void place(MinecraftClient mc) {
        for (int i = 0; i < actors.size(); i++) {
            Vec3d p = spot(i);
            actors.get(i).refreshPositionAndAngles(p.x, p.y, p.z, 0, 0);
        }
    }

    private Vec3d spot(int k) {
        return column ? new Vec3d(0, Y, z + (4 - k) * 2.1) : new Vec3d(k * 1.6 - 0.7, Y, z);
    }

    /** Строй идёт вперёд так же, как обычно приходит движение других игроков с сервера; камера едет рядом. */
    private void move(int ticks, double speed, boolean sprint) {
        for (int i = 0; i < ticks; i++) {
            z += speed;
            ctx.runOnClient(mc -> {
                for (int k = 0; k < actors.size(); k++) {
                    actors.get(k).setSprinting(sprint);
                    actors.get(k).updateTrackedPositionAndAngles(spot(k), 0, 0);
                }
                if (speed > 0) mc.player.setPosition(cam.x, cam.y, cam.z + z);
            });
            ctx.waitTick();
            if (video) ctx.takeScreenshot(TestScreenshotOptions.of(String.format("rank-v-%04d", frame++)).disableCounterPrefix());
        }
    }

    private void shot(String name) {
        ctx.takeScreenshot(TestScreenshotOptions.of("rank-" + name).disableCounterPrefix());
    }
}
