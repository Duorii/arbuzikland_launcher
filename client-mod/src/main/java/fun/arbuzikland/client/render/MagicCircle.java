package fun.arbuzikland.client.render;

import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.RankStyles;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Круг чар под ногами Чародея (рисунок Виталия, tools/gen_circle.py): четыре кольца крутятся по земле в разные стороны
 * и раскрываются одно за другим от центра, по рунам бежит свет, над кругом поднимаются искры.
 * Не выдаёт того, кто прячется: гаснет, когда игрок крадётся, невидим или в наблюдателях.
 */
public final class MagicCircle {
    private MagicCircle() {}

    private static final double MAX_DISTANCE = 48;
    /** Дальше этого под ногами земли не ищем (прыжок, полёт). */
    private static final double REACH = 2.5;
    private static final int SPARKS = 9;
    private static final RenderLayer NEAR = layer("circle"), FAR = layer("circle_far"), SPARK = layer("spark");
    /** Дальше этого рисуем мелкую копию с линиями потолще. */
    private static final double FAR_FROM = 11;
    private static final float RADIUS = 1.45f;
    private static final int PARTS = 40;

    /** Кольцо рисунка: радиусы в долях половины картинки, скорость вращения (радиан в тик), есть ли бегущий свет. */
    private record Ring(float from, float to, float speed, boolean wave) {}

    private static final Ring[] RINGS = {
            new Ring(0, 198 / 640f, -0.030f, false), new Ring(198 / 640f, 379 / 640f, 0.018f, false),
            new Ring(379 / 640f, 494 / 640f, -0.010f, true), new Ring(494 / 640f, 1, 0.014f, false)};

    /** Плавное появление и исчезновение: {сила, время прошлого кадра}. */
    private static final Map<AbstractClientPlayerEntity, float[]> FADE = new WeakHashMap<>();

    private static RenderLayer layer(String name) {
        return RenderLayers.entityTranslucentEmissive(
                Identifier.of(ArbuzikClient.MOD_ID, "textures/entity/circle/" + name + ".png"), false);
    }

    public static void register() {
        WorldRenderEvents.BEFORE_ENTITIES.register(MagicCircle::render);
    }

    private static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null || RankStyles.isEmpty() || !ClientConfig.get().fxRankCircle) return;
        Vec3d cam = ctx.worldState().cameraRenderState.pos;
        float tick = mc.getRenderTickCounter().getTickProgress(false);
        for (AbstractClientPlayerEntity p : mc.world.getPlayers()) {
            if (!RankStyles.of(p.getGameProfile().name()).circle()) continue;
            Vec3d pos = p.getLerpedPos(tick);
            double far = pos.distanceTo(cam);
            if (far > MAX_DISTANCE) continue;
            float age = p.age + tick;
            boolean show = !p.isInvisible() && !p.isSpectator() && !p.isInSneakingPose() && !p.hasVehicle() && !p.isSleeping()
                    && !p.isGliding() && p.isAlive();
            float[] f = FADE.computeIfAbsent(p, k -> new float[]{0, age});
            float dt = MathHelper.clamp(age - f[1], 0, 5);
            f[1] = age;
            // исчезает быстро, появляется плавно; невидимость прячет сразу
            f[0] = p.isInvisible() || p.isSpectator() ? 0 : MathHelper.clamp(f[0] + (show ? dt / 22f : -dt / 4f), 0, 1);
            if (f[0] <= 0) continue;

            BlockHitResult hit = mc.world.raycast(new RaycastContext(pos.add(0, 0.5, 0), pos.add(0, -REACH, 0),
                    RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
            if (hit.getType() == HitResult.Type.MISS) continue;
            double ground = hit.getPos().y;
            float alpha = f[0] * (float) MathHelper.clamp(1 - (pos.y - ground) / REACH, 0, 1)
                    * (float) MathHelper.clamp((MAX_DISTANCE - far) / 8, 0, 1);
            if (alpha < 0.02f) continue;
            draw(ctx, pos.x - cam.x, ground - cam.y, pos.z - cam.z, age, f[0], alpha, far, p.getId());
        }
    }

    private static void draw(WorldRenderContext ctx, double x, double y, double z, float age, float grow, float alpha,
            double far, int seed) {
        MatrixStack ms = ctx.matrices();
        ms.push();
        ms.translate(x, y, z);
        ctx.commandQueue().submitCustom(ms, far > FAR_FROM ? FAR : NEAR, (e, v) -> {
            for (int i = 0; i < RINGS.length; i++) {
                float open = MathHelper.clamp(grow * 2.2f - i * 0.4f, 0, 1); // кольца раскрываются по очереди
                if (open > 0) ring(e, v, RINGS[i], i, open * open * (3 - 2 * open), age, alpha);
            }
        });
        if (ClientConfig.get().fxParticles) {
            ctx.commandQueue().submitCustom(ms, SPARK, (e, v) -> sparks(e, v, RADIUS * 0.85f, age, alpha, seed));
        }
        ms.pop();
    }

    /** Кольцо на земле из PARTS кусочков: так у каждого своя яркость, и по рунам может бежать свет. */
    private static void ring(MatrixStack.Entry e, VertexConsumer v, Ring ring, int index, float open, float age, float alpha) {
        float scale = RADIUS * (0.55f + 0.45f * open), y = 0.015f + index * 0.002f;
        float turn = age * ring.speed + (1 - open) * (ring.speed > 0 ? -1.2f : 1.2f);
        float pulse = 0.88f + 0.12f * MathHelper.sin(age * 0.12f - index * 0.9f); // дыхание идёт от центра наружу
        for (int k = 0; k < PARTS; k++) {
            float t1 = k * MathHelper.TAU / PARTS, t2 = (k + 1) * MathHelper.TAU / PARTS;
            int a1 = light(ring, t1, age, alpha * open * pulse), a2 = light(ring, t2, age, alpha * open * pulse);
            point(e, v, ring.from, t1, turn, scale, y, a1);
            point(e, v, ring.from, t2, turn, scale, y, a2);
            point(e, v, ring.to, t2, turn, scale, y, a2);
            point(e, v, ring.to, t1, turn, scale, y, a1);
        }
    }

    private static int light(Ring ring, float angle, float age, float alpha) {
        if (!ring.wave) return Math.round(255 * alpha);
        float w = 0.5f + 0.5f * MathHelper.cos(angle * 2 - age * 0.11f); // два ярких гребня бегут по рунам
        return Math.round(255 * alpha * (0.45f + 0.55f * w * w));
    }

    private static void point(MatrixStack.Entry e, VertexConsumer v, float r, float angle, float turn, float scale, float y, int a) {
        float u = 0.5f + MathHelper.cos(angle) * r * 0.5f, w = 0.5f + MathHelper.sin(angle) * r * 0.5f;
        vertex(e, v, MathHelper.cos(angle + turn) * r * scale, y, MathHelper.sin(angle + turn) * r * scale, u, w, a);
    }

    /** Искры поднимаются с кольца и тают; каждая — два скрещённых квадратика, чтобы была видна с любой стороны. */
    private static void sparks(MatrixStack.Entry e, VertexConsumer v, float size, float age, float alpha, int seed) {
        for (int i = 0; i < SPARKS; i++) {
            float life = age / (34 + i % 3 * 7) + i * 0.37f + seed * 0.13f;
            int turn = MathHelper.floor(life);
            float t = life - turn;
            float ang = (i * 2.4f + turn * 1.7f + seed) + t * 0.8f;
            float r = size * (0.86f - 0.12f * t);
            float x = MathHelper.cos(ang) * r, z = MathHelper.sin(ang) * r, y = 0.05f + t * 0.95f;
            float h = 0.055f * (1 - 0.5f * t);
            int a = Math.round(255 * alpha * MathHelper.sin(t * MathHelper.PI));
            if (a < 4) continue;
            vertex(e, v, x - h, y + h, z, 0, 0, a);
            vertex(e, v, x - h, y - h, z, 0, 1, a);
            vertex(e, v, x + h, y - h, z, 1, 1, a);
            vertex(e, v, x + h, y + h, z, 1, 0, a);
            vertex(e, v, x, y + h, z - h, 0, 0, a);
            vertex(e, v, x, y - h, z - h, 0, 1, a);
            vertex(e, v, x, y - h, z + h, 1, 1, a);
            vertex(e, v, x, y + h, z + h, 1, 0, a);
        }
    }

    private static void vertex(MatrixStack.Entry e, VertexConsumer v, float x, float y, float z, float tu, float tv, int a) {
        v.vertex(e, x, y, z).color(255, 255, 255, a).texture(tu, tv).overlay(OverlayTexture.DEFAULT_UV)
                .light(LightmapTextureManager.MAX_LIGHT_COORDINATE).normal(e, 0, 1, 0);
    }
}
