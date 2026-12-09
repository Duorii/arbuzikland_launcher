package fun.arbuzikland.client.ui;

import net.minecraft.util.Util;

/**
 * Анимации. Кривые — те же, что на сайте: --ease cubic-bezier(.22,1,.36,1) и --spring (.34,1.56,.64,1).
 * Время — реальное (не тики), поэтому плавно при любом FPS.
 */
public final class Anim {
    private Anim() {}

    /** Только для теста-записи видео: подменённые часы (секунды). В игре всегда -1. */
    public static volatile double fakeClock = -1;

    public static double now() {
        double f = fakeClock;
        return f >= 0 ? f : Util.getMeasuringTimeNano() / 1_000_000_000.0;
    }

    public static float clamp01(float t) {
        return t < 0 ? 0 : (t > 1 ? 1 : t);
    }

    /** Прогресс 0..1 участка [delay, delay+duration] от начала start. */
    public static float progress(double start, double delay, double duration) {
        return clamp01((float) ((now() - start - delay) / duration));
    }

    /** cubic-bezier(.22,1,.36,1) — как --ease на сайте. */
    public static float ease(float t) {
        return bezier(0.22f, 1f, 0.36f, 1f, t);
    }

    /** cubic-bezier(.34,1.56,.64,1) — пружинка с перелётом, как --spring на сайте. */
    public static float spring(float t) {
        return bezier(0.34f, 1.56f, 0.64f, 1f, t);
    }

    public static float easeOutExpo(float t) {
        return t >= 1 ? 1 : 1 - (float) Math.pow(2, -10 * t);
    }

    public static float easeInOut(float t) {
        return t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
    }

    /** Кубическая Безье (как в CSS): ищем x по t методом Ньютона. */
    public static float bezier(float x1, float y1, float x2, float y2, float x) {
        if (x <= 0) return 0;
        if (x >= 1) return 1;
        float t = x;
        for (int i = 0; i < 8; i++) {
            float cx = bz(x1, x2, t) - x;
            float d = dbz(x1, x2, t);
            if (Math.abs(cx) < 1e-4f) break;
            if (Math.abs(d) < 1e-6f) break;
            t -= cx / d;
        }
        t = clamp01(t);
        return bz(y1, y2, t);
    }

    private static float bz(float p1, float p2, float t) {
        float u = 1 - t;
        return 3 * u * u * t * p1 + 3 * u * t * t * p2 + t * t * t;
    }

    private static float dbz(float p1, float p2, float t) {
        float u = 1 - t;
        return 3 * u * u * p1 + 6 * u * t * (p2 - p1) + 3 * t * t * (1 - p2);
    }

    /**
     * Пружина для наведения/переключателей: значение плавно догоняет цель.
     * Критически задемпфированная (без дрожания), не зависит от FPS.
     */
    public static final class Spring {
        public float value, velocity;
        private final float stiffness, damping;
        private double last = -1;

        public Spring(float initial) {
            this(initial, 260f, 26f);
        }

        public Spring(float initial, float stiffness, float damping) {
            this.value = initial;
            this.stiffness = stiffness;
            this.damping = damping;
        }

        public float update(float target) {
            double t = now();
            float dt = last < 0 ? 0 : (float) Math.min(0.05, t - last);
            last = t;
            // полунеявный Эйлер, несколько подшагов для устойчивости
            int steps = 4;
            float h = dt / steps;
            for (int i = 0; i < steps; i++) {
                float a = stiffness * (target - value) - damping * velocity;
                velocity += a * h;
                value += velocity * h;
            }
            if (Math.abs(target - value) < 0.0005f && Math.abs(velocity) < 0.0005f) {
                value = target;
                velocity = 0;
            }
            return value;
        }

        public void snap(float v) {
            value = v;
            velocity = 0;
        }
    }

    /** Плавный счётчик чисел (статистика «набегает» при открытии). */
    public static final class Counter {
        private double from, to, start = -1;
        private final double duration;

        public Counter(double duration) {
            this.duration = duration;
        }

        public double get(double target) {
            double t = now();
            if (start < 0 || target != to) {
                from = start < 0 ? 0 : value(t);
                to = target;
                start = t;
            }
            return value(t);
        }

        private double value(double t) {
            float p = clamp01((float) ((t - start) / duration));
            return from + (to - from) * ease(p);
        }
    }
}
