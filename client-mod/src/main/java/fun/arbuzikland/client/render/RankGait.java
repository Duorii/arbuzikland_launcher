package fun.arbuzikland.client.render;

import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.RankStyles;
import fun.arbuzikland.client.data.RankStyles.Gait;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.PlayerLikeEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.util.math.MathHelper;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Походки рангов: своя ходьба и свой бег у Воина, Рыцаря, Колдуна и Чародея. Меняется только картинка: скорость и
 * хитбокс прежние. Чтобы в бою все двигались одинаково, после удара (своего или полученного) и на время стрельбы,
 * еды, блока щитом походка уступает обычной анимации.
 */
public final class RankGait {
    private RankGait() {}

    /** Что рисовать у этого игрока: походка, её сила (0 — обычная анимация) и доля бега (0 — шаг, 1 — бег). */
    public record Pose(Gait gait, float weight, float run) {}

    public static final RenderStateDataKey<Pose> POSE = RenderStateDataKey.create(() -> "arbuzik gait");

    /** Сколько тиков после удара игрок двигается обычной анимацией. */
    private static final float CALM_AFTER = 50;
    private static final Map<PlayerLikeEntity, Track> TRACKS = new WeakHashMap<>();

    /** Плавные переходы одного игрока. */
    private static final class Track {
        float age = Float.NaN, busyUntil = -1, weight, run;
    }

    /** Посчитать позу на этот кадр. */
    public static Pose pose(PlayerLikeEntity e, PlayerEntityRenderState s) {
        if (!ClientConfig.get().fxRankWalk || !(e instanceof PlayerEntity p)) return null;
        Gait gait = RankStyles.of(p.getGameProfile().name()).gait();
        if (gait == Gait.NONE) return null;

        Track t = TRACKS.computeIfAbsent(e, k -> new Track());
        if (s.age < t.age) t.busyUntil = -1; // возрождение: возраст пошёл заново
        boolean busy = s.handSwingProgress > 0 || s.hurt || s.isUsingItem || !free(s.leftArmPose) || !free(s.rightArmPose);
        if (busy) t.busyUntil = s.age + (s.isUsingItem ? 5 : CALM_AFTER);
        boolean special = s.isInSneakingPose || s.isGliding || s.isSwimming || s.hasVehicle || s.usingRiptide || s.deathTime > 0
                || s.leaningPitch > 0 || s.pose != EntityPose.STANDING;
        float want = special || s.age < t.busyUntil ? 0 : MathHelper.clamp(s.limbSwingAmplitude * 1.8f, 0, 1);
        float run = e.isSprinting() ? 1 : 0;
        float dt = Float.isNaN(t.age) || s.age < t.age ? 100 : s.age - t.age;
        t.weight = MathHelper.lerp(1 - (float) Math.exp(-dt * (busy || special ? 0.9f : 0.35f)), t.weight, want);
        t.run = MathHelper.lerp(1 - (float) Math.exp(-dt * 0.3f), t.run, run);
        t.age = s.age;
        return t.weight < 0.01f ? null : new Pose(gait, t.weight, t.run);
    }

    private static boolean free(BipedEntityModel.ArmPose pose) {
        return pose == BipedEntityModel.ArmPose.EMPTY || pose == BipedEntityModel.ArmPose.ITEM;
    }

    /** Наложить походку поверх уже посчитанной обычной позы. Работает и для тела, и для брони с плащом. */
    public static void apply(BipedEntityModel<?> m, PlayerEntityRenderState s) {
        Pose p = s.getData(POSE);
        if (p == null) return;
        Shape walk = new Shape(), run = new Shape();
        float phase = s.limbSwingAnimationProgress * 0.6662f;
        float c = MathHelper.cos(phase), sn = MathHelper.sin(phase), a = Math.min(1, s.limbSwingAmplitude);
        switch (p.gait) {
            case VOIN -> voin(walk, run, c, sn, a);
            case RYCAR -> rycar(walk, run, c, sn, a);
            case KOLDUN -> koldun(walk, run, c, sn, a, s.age);
            case CHARODEY -> charodey(walk, run, c, sn, a, s.age);
            default -> { return; }
        }
        // раскрытые элитры не наклоняются вместе со спиной, поэтому с ними почти не нагибаемся
        if (s.equippedChestStack.isOf(Items.ELYTRA)) run.lean *= 0.35f;
        walk.mix(run, p.run).put(m, p.weight);
    }

    /** Воин: чёткий строевой шаг с широкой отмашкой; бег — рывок вперёд, кулаки работают у груди. */
    private static void voin(Shape w, Shape r, float c, float sn, float a) {
        w.legs(c * 1.25f * a, -c * 1.25f * a);
        w.right(-c * 1.15f * a - 0.05f, 0, 0.04f);
        w.left(c * 1.15f * a - 0.05f, 0, -0.04f);
        w.lean = -0.05f;
        w.twist = c * 0.10f * a;
        w.lift = Math.abs(sn) * 0.7f * a;

        r.legs(c * 1.30f * a, -c * 1.30f * a);
        r.right(-0.55f - c * 1.05f * a, -0.35f, 0.05f);
        r.left(-0.55f + c * 1.05f * a, 0.35f, -0.05f);
        r.lean = 0.28f;
        r.twist = c * 0.20f * a;
        r.lift = Math.abs(sn) * 1.4f * a;
    }

    /** Рыцарь: неспешная поступь, левая рука на рукояти меча; бег — щитом вперёд, правая рука с мечом отведена назад. */
    private static void rycar(Shape w, Shape r, float c, float sn, float a) {
        w.legs(c * 0.85f * a, -c * 0.85f * a);
        w.right(-c * 0.55f * a, 0, 0.10f);
        w.left(0.42f + c * 0.06f * a, 0, -0.30f);
        w.lean = -0.09f;
        w.sway = sn * 0.05f * a;
        w.twist = c * 0.05f * a;

        r.legs(c * 1.10f * a, -c * 1.10f * a);
        r.right(0.75f + c * 0.20f * a, 0, 0.35f);
        r.left(-1.15f + c * 0.10f * a, 0.65f, 0);
        r.lean = 0.20f;
        r.twist = -0.18f + c * 0.06f * a;
        r.lift = Math.abs(sn) * 0.9f * a;
    }

    /** Колдун: крадётся мягко, руки плывут в стороны; бег — низкий наклон, руки за спиной, как крылья ворона. */
    private static void koldun(Shape w, Shape r, float c, float sn, float a, float age) {
        float wave = MathHelper.sin(age * 0.11f);
        w.legs(c * 0.65f * a, -c * 0.65f * a);
        w.right(0.25f + wave * 0.12f, 0, 0.32f + sn * 0.05f);
        w.left(0.25f - wave * 0.12f, 0, -0.32f + sn * 0.05f);
        w.lean = 0.12f;
        w.sway = wave * 0.05f;

        r.legs(c * 1.20f * a, -c * 1.20f * a);
        r.right(1.15f + sn * 0.06f, 0, 0.42f + wave * 0.06f);
        r.left(1.15f - sn * 0.06f, 0, -0.42f - wave * 0.06f);
        r.lean = 0.42f;
        r.sway = c * 0.04f * a;
        r.lift = Math.abs(sn) * 0.5f * a;
    }

    /** Чародей: не идёт, а парит над землёй, раскинув руки; бег — полёт, рука вперёд, ноги тянутся следом. */
    private static void charodey(Shape w, Shape r, float c, float sn, float a, float age) {
        float wave = MathHelper.sin(age * 0.12f), slow = MathHelper.cos(age * 0.09f);
        w.legs(0.16f + c * 0.14f * a, 0.34f - c * 0.14f * a);
        w.right(-0.20f + wave * 0.10f, 0, 0.62f + slow * 0.10f);
        w.left(-0.20f - wave * 0.10f, 0, -0.62f - slow * 0.10f);
        w.lean = 0.08f;
        w.lift = 1.8f + wave * 0.6f;

        r.legs(0.62f + wave * 0.10f, 0.86f - wave * 0.10f);
        r.right(-2.05f + wave * 0.06f, -0.15f, 0.05f);
        r.left(0.95f + slow * 0.08f, 0, -0.38f);
        r.lean = 0.45f;
        r.sway = slow * 0.05f;
        r.lift = 2.6f + wave * 0.6f;
    }

    /** Поза: углы в радианах, подъём в пикселях модели (16 = блок). */
    private static final class Shape {
        float rLeg, lLeg, rPitch, rYaw, rRoll, lPitch, lYaw, lRoll, lean, sway, twist, lift;

        void legs(float right, float left) {
            rLeg = right;
            lLeg = left;
        }

        void right(float pitch, float yaw, float roll) {
            rPitch = pitch;
            rYaw = yaw;
            rRoll = roll;
        }

        void left(float pitch, float yaw, float roll) {
            lPitch = pitch;
            lYaw = yaw;
            lRoll = roll;
        }

        Shape mix(Shape o, float k) {
            Shape s = new Shape();
            s.rLeg = MathHelper.lerp(k, rLeg, o.rLeg);
            s.lLeg = MathHelper.lerp(k, lLeg, o.lLeg);
            s.rPitch = MathHelper.lerp(k, rPitch, o.rPitch);
            s.rYaw = MathHelper.lerp(k, rYaw, o.rYaw);
            s.rRoll = MathHelper.lerp(k, rRoll, o.rRoll);
            s.lPitch = MathHelper.lerp(k, lPitch, o.lPitch);
            s.lYaw = MathHelper.lerp(k, lYaw, o.lYaw);
            s.lRoll = MathHelper.lerp(k, lRoll, o.lRoll);
            s.lean = MathHelper.lerp(k, lean, o.lean);
            s.sway = MathHelper.lerp(k, sway, o.sway);
            s.twist = MathHelper.lerp(k, twist, o.twist);
            s.lift = MathHelper.lerp(k, lift, o.lift);
            return s;
        }

        void put(BipedEntityModel<?> m, float w) {
            turn(m.rightLeg, w, rLeg, 0, 0);
            turn(m.leftLeg, w, lLeg, 0, 0);
            turn(m.rightArm, w, rPitch, rYaw, rRoll);
            turn(m.leftArm, w, lPitch, lYaw, lRoll);
            turn(m.body, w, lean, twist, sway);

            // Туловище гнётся от шеи, поэтому таз уезжает назад. Делим сдвиг пополам: плечи вперёд, ноги назад,
            // и фигура остаётся на своём месте. Ось Y модели смотрит вниз, Z — назад.
            float sin = MathHelper.sin(lean), cos = MathHelper.cos(lean);
            float fwd = -12 * sin * 0.45f * w, drop = 12 * (1 - cos) * w, up = -lift * w;
            move(m.head, 0, up + drop, fwd);
            move(m.body, 0, up + drop, fwd);
            float tz = MathHelper.sin(twist) * 5 * w; // плечи идут за поворотом груди
            move(m.rightArm, 0, up + drop, fwd + 2 * sin * w + tz);
            move(m.leftArm, 0, up + drop, fwd + 2 * sin * w - tz);
            float hipX = -12 * MathHelper.sin(sway) * w;
            move(m.rightLeg, hipX, up, fwd + 12 * sin * w);
            move(m.leftLeg, hipX, up, fwd + 12 * sin * w);
        }

        private static void turn(ModelPart part, float w, float pitch, float yaw, float roll) {
            part.pitch = MathHelper.lerp(w, part.pitch, pitch);
            part.yaw = MathHelper.lerp(w, part.yaw, yaw);
            part.roll = MathHelper.lerp(w, part.roll, roll);
        }

        private static void move(ModelPart part, float x, float y, float z) {
            part.originX += x;
            part.originY += y;
            part.originZ += z;
        }
    }
}
