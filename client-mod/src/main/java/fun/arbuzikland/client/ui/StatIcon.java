package fun.arbuzikland.client.ui;

import net.minecraft.util.Identifier;

/**
 * Живая иконка статистики: в покое чуть двигается, при наведении оживает полностью
 * (стрелки крутятся, меч рубит, рыба плывёт, изумруд вращается…). Движения те же, что в лаунчере.
 * У каждой плитки свой экземпляр: он копит фазу, поэтому при смене скорости ничего не прыгает.
 */
public final class StatIcon {
    public enum Kind { PLAYTIME, DISTANCE, JUMPS, DEATHS, KILLS, PVP, BLOCKS, CRAFTED, DEALT, TAKEN, FISH, TRADES }

    private static final float TAU = (float) (Math.PI * 2);
    private static final int[] CHIPS = {0xFFFF4D62, 0xFF5B5563, 0xFFFF8B99, 0xFF77707F};
    private static final int[] SPARKS = {0xFFE0A878, 0xFFFFE2B0, 0xFFB67A45, 0xFFFFD38A};

    private final Kind kind;
    /** Слои снизу вверх. */
    private final Identifier[] layers;
    private double last = -1;
    /** Фаза движения, секунды: при наведении бежит быстрее. */
    private double phase;

    public StatIcon(Kind kind, double offset) {
        this.kind = kind;
        this.phase = offset;
        this.layers = switch (kind) {
            case PLAYTIME -> layers("playtime-face", "playtime-hour", "playtime-min");
            case DISTANCE -> layers("distance-face", "distance-needle");
            case JUMPS -> layers("jumps-trail", "jumps-boot");
            case FISH -> layers("fish-tail", "fish-body");
            default -> layers(kind.name().toLowerCase(java.util.Locale.ROOT));
        };
    }

    private static Identifier[] layers(String... names) {
        Identifier[] ids = new Identifier[names.length];
        for (int i = 0; i < names.length; i++) ids[i] = Ui.stat(names[i]);
        return ids;
    }

    /** Нарисовать иконку с центром (cx, cy). hover — 0..1, animated=false — неподвижная картинка. */
    public void draw(Ui ui, float cx, float cy, float size, float hover, boolean animated) {
        float hv = Anim.clamp01(hover);
        double now = Anim.now();
        double dt = last < 0 ? 0 : Math.max(0, Math.min(0.05, now - last));
        last = now;
        phase += dt * (1 + (kind == Kind.PLAYTIME ? 9 : 1.2) * hv);
        // сила движения: в покое — намёк, при наведении — полный размах
        float k = animated ? 0.22f + 0.78f * hv : 0;
        float p = (float) (phase % 3600);
        float s = size;

        ui.push();
        ui.translate(cx, cy);
        switch (kind) {
            case PLAYTIME -> {
                float a = animated ? (float) (phase * 0.7 % (TAU * 12)) : 0;
                part(ui, layers[0], s, 0, 0, 0, 1, 1);
                part(ui, layers[1], s, 0, 0, a / 12, 1, 1);
                part(ui, layers[2], s, 0, 0, a, 1, 1);
            }
            case DISTANCE -> {
                // стрелка ищет север: два наложенных качания выглядят живее одного
                float a = k * (0.75f * sin(p * 1.9f) + 0.35f * sin(p * 4.3f));
                part(ui, layers[0], s, 0, 0, 0, 1, 1);
                part(ui, layers[1], s, 0, 0, a, 1, 1);
            }
            case JUMPS -> {
                float up = Math.abs(sin(p * 2.6f));
                float squash = (1 - up) * 0.10f * k;
                float a0 = ui.alpha();
                ui.setAlpha(a0 * (1 - k * 0.6f * (1 - up)));
                ui.push();
                ui.translate(0, s * 0.03f * k * up);
                part(ui, layers[0], s, 0, 0, 0, 1, 1);
                ui.pop();
                ui.setAlpha(a0);
                ui.push();
                ui.translate(0, -s * 0.17f * k * up);
                part(ui, layers[1], s, 0, 0.3f, 0, 1 + squash, 1 - squash);
                ui.pop();
            }
            case DEATHS -> {
                // череп посмеивается
                ui.translate(0, -s * 0.06f * k * Math.abs(sin(p * 5f)));
                part(ui, layers[0], s, 0, 0.35f, 0.16f * k * sin(p * 2.5f), 1, 1);
            }
            case KILLS -> part(ui, layers[0], s, -0.33f, 0.33f, 0.38f * k * swing(p * 3.2f), 1, 1);
            case PVP -> {
                float hit = pulse(p * 0.9f);
                part(ui, layers[0], s, 0, 0.25f, 0.10f * k * sin(p * 5.6f), 1 + 0.12f * k * hit, 1 + 0.12f * k * hit);
                chips(ui, s, p * 0.9f, -0.12f, hv, SPARKS);
            }
            case BLOCKS -> {
                // блок «копают»: дрожит от ударов, летит крошка
                float hit = pulse(p * 0.9f);
                float z = 1 - 0.10f * k * hit;
                part(ui, layers[0], s, 0, 0.1f, 0.10f * k * hit * sin(p * 40f), z, z);
                chips(ui, s, p * 0.9f, 0, hv, CHIPS);
            }
            case CRAFTED -> {
                float hit = pulse(p * 0.8f);
                part(ui, layers[0], s, 0, 0.45f, 0, 1 + 0.10f * k * hit, 1 - 0.14f * k * hit);
                chips(ui, s, p * 0.8f, -0.30f, hv, SPARKS);
            }
            case DEALT -> {
                // двойной удар сердца
                float z = 1 + k * (0.18f * pulse(p * 0.8f) + 0.11f * pulse(p * 0.8f - 0.26f));
                part(ui, layers[0], s, 0, 0, 0, z, z);
            }
            case TAKEN -> {
                // щит принимает удар и возвращается
                float hit = pulse(p * 0.75f);
                ui.translate(-s * 0.09f * k * hit, 0);
                part(ui, layers[0], s, 0, 0.3f, -0.18f * k * hit, 1 - 0.05f * k * hit, 1);
            }
            case FISH -> {
                ui.translate(s * 0.05f * k * sin(p * 2.4f), s * 0.05f * k * sin(p * 3.4f));
                m(ui, 0.10f * k * sin(p * 2.4f + 1));
                part(ui, layers[0], s, 0.26f, 0, 0.32f * k * sin(p * 8f), 1, 1);
                part(ui, layers[1], s, 0, 0, 0, 1, 1);
            }
            case TRADES -> {
                // вращение вокруг оси: ширина по косинусу; оборотная сторона такая же
                float turn = Math.max(0.10f, Math.abs((float) Math.cos(p * 1.7f)));
                float w = 1 - k * (1 - turn);
                part(ui, layers[0], s, 0, 0, 0, w, 1);
            }
        }
        ui.pop();
    }

    /** Слой с поворотом и растяжением вокруг опоры (px, py) — в долях размера от центра. */
    private static void part(Ui ui, Identifier id, float s, float px, float py, float angle, float sx, float sy) {
        ui.push();
        ui.translate(px * s, py * s);
        m(ui, angle);
        ui.m().scale(sx, sy);
        ui.image(id, -s / 2 - px * s, -s / 2 - py * s, s, s, 0xFFFFFFFF);
        ui.pop();
    }

    private static void m(Ui ui, float angle) {
        if (angle != 0) ui.m().rotate(angle);
    }

    /** Пиксельные крошки, разлетающиеся после каждого удара (только при наведении). */
    private static void chips(Ui ui, float s, float beat, float y0, float hv, int[] colors) {
        if (hv < 0.05f) return;
        float t = beat - (float) Math.floor(beat);
        float fade = Anim.clamp01(1 - t * 1.4f) * hv;
        if (fade <= 0) return;
        float px = s * 0.075f;
        for (int i = 0; i < 6; i++) {
            float a = -TAU / 4 + (i - 2.5f) * 0.55f;
            float d = s * (0.25f + 0.55f * t);
            float x = (float) Math.cos(a) * d, y = y0 * s + (float) Math.sin(a) * d + s * 0.7f * t * t;
            ui.rect(x - px / 2, y - px / 2, px, px, Colors.alpha(colors[i % colors.length], fade));
        }
    }

    private static float sin(float v) {
        return (float) Math.sin(v);
    }

    /** Взмах: медленный замах, резкий удар. */
    private static float swing(float v) {
        return (float) Math.sin(v + 0.6 * Math.sin(v));
    }

    /** Удар раз в единицу v: мгновенно 1, затем быстро гаснет до 0. */
    private static float pulse(float v) {
        float t = v - (float) Math.floor(v);
        return t < 0.08f ? t / 0.08f : (float) Math.pow(1 - (t - 0.08f) / 0.92f, 4);
    }
}
