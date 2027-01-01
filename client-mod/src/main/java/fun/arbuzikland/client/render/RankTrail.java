package fun.arbuzikland.client.render;

import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.RankStyles;
import fun.arbuzikland.client.data.RankStyles.Gait;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Частицы за спиной (с Рыцаря): золотые звёзды у Рыцаря, осколки кристаллов у Колдуна, бирюзовые руны у Чародея.
 * На бегу тянутся следом, стоя — редкие. Не выдают того, кто крадётся, невидим или в наблюдателях.
 */
public final class RankTrail {
    private RankTrail() {}

    private static final double MAX_DISTANCE = 32;
    private static final int MAX = 400;
    private static final Random RANDOM = Random.create();
    private static final Map<Gait, RenderLayer> LAYERS = new EnumMap<>(Map.of(
            Gait.RYCAR, layer("star"), Gait.KOLDUN, layer("crystal"), Gait.CHARODEY, layer("rune")));
    private static final ArrayDeque<Mote> MOTES = new ArrayDeque<>();

    private record Mote(Gait look, int owner, long born, int life, Vec3d from, Vec3d speed, float size, float spin) {}

    private static long ticks;

    private static RenderLayer layer(String name) {
        return RenderLayers.entityTranslucentEmissive(
                Identifier.of(ArbuzikClient.MOD_ID, "textures/entity/trail/" + name + ".png"), false);
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(RankTrail::tick);
        WorldRenderEvents.BEFORE_ENTITIES.register(RankTrail::render);
    }

    private static void tick(MinecraftClient mc) {
        if (mc.world == null || !ClientConfig.get().fxRankTrail) {
            MOTES.clear();
            return;
        }
        if (mc.isPaused()) return;
        ticks++;
        MOTES.removeIf(m -> ticks - m.born >= m.life);
        if (RankStyles.isEmpty()) return;
        Vec3d cam = mc.gameRenderer.getCamera().getCameraPos();
        for (AbstractClientPlayerEntity p : mc.world.getPlayers()) {
            Gait look = RankStyles.of(p.getGameProfile().name()).trail();
            if (!LAYERS.containsKey(look)) continue;
            if (p.isInvisible() || p.isSpectator() || p.isInSneakingPose()) {
                MOTES.removeIf(m -> m.owner == p.getId()); // прячется — след исчезает сразу
                continue;
            }
            if (!p.isAlive() || p.isSleeping() || p.getEntityPos().squaredDistanceTo(cam) > MAX_DISTANCE * MAX_DISTANCE) continue;
            // себе от первого лица не мешаем: искры летели бы в лицо, когда пятишься
            if (p == mc.player && mc.options.getPerspective().isFirstPerson()) continue;
            boolean moving = new Vec3d(p.getX() - p.lastX, 0, p.getZ() - p.lastZ).lengthSquared() > 0.005;
            if (RANDOM.nextFloat() > (moving ? 0.8f : 0.35f) || MOTES.size() >= MAX) continue;
            float yaw = p.bodyYaw * MathHelper.RADIANS_PER_DEGREE;
            Vec3d back = new Vec3d(MathHelper.sin(yaw), 0, -MathHelper.cos(yaw)), side = new Vec3d(-back.z, 0, back.x);
            Vec3d from = p.getEntityPos().add(back.multiply(0.32)).add(side.multiply(RANDOM.nextFloat() * 0.6 - 0.3))
                    .add(0, 0.75 + RANDOM.nextFloat() * 0.65, 0);
            Vec3d speed = back.multiply(0.012 + RANDOM.nextFloat() * 0.012).add(side.multiply(RANDOM.nextFloat() * 0.02 - 0.01))
                    .add(0, look == Gait.KOLDUN ? -0.008 : 0.010, 0);
            MOTES.add(new Mote(look, p.getId(), ticks, 16 + RANDOM.nextInt(12), from, speed,
                    0.055f + RANDOM.nextFloat() * 0.045f, RANDOM.nextFloat() * 0.16f - 0.08f));
        }
    }

    private static void render(WorldRenderContext ctx) {
        if (MOTES.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        float now = mc.getRenderTickCounter().getTickProgress(false);
        var camera = ctx.worldState().cameraRenderState;
        Quaternionf look = new Quaternionf(camera.orientation);
        Vec3d cam = camera.pos;
        MatrixStack ms = ctx.matrices();
        LAYERS.forEach((gait, layer) -> {
            List<Mote> mine = new ArrayList<>();
            for (Mote m : MOTES) if (m.look == gait) mine.add(m);
            if (mine.isEmpty()) return;
            ctx.commandQueue().submitCustom(ms, layer, (e, v) -> {
                for (Mote m : mine) {
                    float age = ticks - m.born + now, t = age / m.life;
                    if (t >= 1) continue;
                    int a = Math.round(235 * Math.min(1, age / 3) * (1 - t * t));
                    float s = m.size * (1 - 0.4f * t), c = MathHelper.cos(age * m.spin) * s, n = MathHelper.sin(age * m.spin) * s;
                    Vec3d at = m.from.add(m.speed.multiply(age)).subtract(cam);
                    float[][] q = {{-c - n, c - n, 0, 0}, {-c + n, -c - n, 0, 1}, {c + n, -c + n, 1, 1}, {c - n, c + n, 1, 0}};
                    for (float[] k : q) {
                        Vector3f o = look.transform(new Vector3f(k[0], k[1], 0));
                        v.vertex(e, (float) at.x + o.x, (float) at.y + o.y, (float) at.z + o.z).color(255, 255, 255, a)
                                .texture(k[2], k[3]).overlay(OverlayTexture.DEFAULT_UV)
                                .light(LightmapTextureManager.MAX_LIGHT_COORDINATE).normal(e, 0, 1, 0);
                    }
                }
            });
        });
    }
}
