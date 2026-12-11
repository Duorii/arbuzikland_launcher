package fun.arbuzikland.client.hud;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.util.Identifier;

/**
 * Тост о перезагрузке сервера в правом верхнем углу (пакет arbuzik:restart от плагина ArbuzikLand_Restart).
 * Выезжает справа на 9 секунд при каждом предупреждении (30, 20, 10, 5, 3, 2, 1 минута);
 * в последнюю минуту остаётся на экране и считает секунды. Есть вид «отменена» и «перезагружаемся».
 * Время считаем от «left» (секунд до перезагрузки) в момент получения — часы клиента и сервера могут расходиться.
 */
public final class RestartToast {
    private RestartToast() {}

    public enum State { NONE, PENDING, CANCEL, NOW }

    private static final int PINK = 0xFFFF5A7E, VIOLET = 0xFFB06CFF;
    private static final Identifier I_CLOCK = Ui.icon("hourglass");
    static final float W = 128, H = 34, MARGIN = 6;
    /** Сколько окно висит после предупреждения; в последнюю минуту — до конца. */
    private static final double SHOW = 9, SHOW_CANCEL = 6;

    private static volatile State state = State.NONE;
    /** Момент перезагрузки по часам клиента (секунды Anim.now()). */
    private static volatile double atLocal;
    private static volatile double shownAt, hideAt;
    private static volatile String time = "", reason = "";
    /** Весь отсчёт в секундах (для полоски): с первого предупреждения, но не меньше минуты. */
    private static volatile double window = 1800;

    private static final Anim.Spring slide = new Anim.Spring(1, 210, 24);

    public static void register() {
        HudElementRegistry.addLast(Identifier.of(ArbuzikClient.MOD_ID, "restart_toast"), RestartToast::render);
    }

    // ================================================================= данные

    public static void apply(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            String st = o.has("state") ? o.get("state").getAsString() : "pending";
            long left = o.has("left") ? o.get("left").getAsLong() : 0;
            boolean notify = !o.has("notify") || o.get("notify").getAsBoolean();
            show(switch (st) {
                case "cancel" -> State.CANCEL;
                case "now" -> State.NOW;
                default -> State.PENDING;
            }, left, o.has("time") ? o.get("time").getAsString() : "", o.has("reason") ? o.get("reason").getAsString() : "", notify);
        } catch (Exception e) {
            ArbuzikClient.LOG.warn("Не понял arbuzik:restart: {}", json, e);
        }
    }

    /** Показать тост (из пакета или из скриншот-теста). */
    public static void show(State st, long leftSeconds, String t, String r, boolean notify) {
        double now = Anim.now();
        boolean wasHidden = !visible(now);
        if (st == State.PENDING) {
            double prevLeft = state == State.PENDING ? atLocal - now : 0;
            atLocal = now + leftSeconds;
            // полоска меряет весь отсчёт: новый отсчёт — новое окно, внутри старого — то же
            if (state != State.PENDING || leftSeconds > prevLeft + 5) window = Math.max(60, leftSeconds);
        }
        state = st;
        time = t == null ? "" : t;
        reason = r == null ? "" : r;
        if (notify) {
            if (wasHidden) shownAt = now;
            hideAt = now + (st == State.CANCEL ? SHOW_CANCEL : SHOW);
        }
    }

    public static void onDisconnect() {
        state = State.NONE;
        hideAt = 0;
        slide.snap(1);
    }

    private static boolean visible(double now) {
        return switch (state) {
            case NONE -> false;
            case NOW -> true;
            case CANCEL -> now < hideAt;
            case PENDING -> now < hideAt || (atLocal - now <= 60 && atLocal - now > -10);
        };
    }

    // ================================================================= рисование

    private static void render(DrawContext ctx, RenderTickCounter tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (state == State.NONE || mc.player == null) return;
        double now = Anim.now();
        boolean vis = visible(now);
        boolean anim = ClientConfig.get().animations;
        float k = anim ? slide.update(vis ? 0 : 1) : (vis ? 0 : 1);
        if (!anim) slide.snap(k);
        if (!vis && k > 0.995f) return;

        int sw = ctx.getScaledWindowWidth();
        float x = sw - W - MARGIN + k * (W + MARGIN + 8);
        float y = MARGIN + effectsOffset(mc);
        Ui ui = Ui.gui(ctx);
        ui.begin();
        ui.setAlpha(Math.max(0, 1 - k * 1.2f));
        ui.push();
        ui.translate(x, y);
        draw(ui, now, anim);
        ui.pop();
        ui.end();
    }

    /** Значки эффектов ванилла рисует в правом верхнем углу — встаём под них. */
    private static float effectsOffset(MinecraftClient mc) {
        boolean good = false, bad = false;
        for (StatusEffectInstance e : mc.player.getStatusEffects()) {
            if (!e.shouldShowIcon()) continue;
            if (e.getEffectType().value().isBeneficial()) good = true;
            else bad = true;
        }
        return (good ? 26 : 0) + (bad ? 26 : 0);
    }

    static void draw(Ui ui, double now, boolean anim) {
        State st = state;
        double leftD = Math.max(0, atLocal - now);
        long left = (long) Math.ceil(leftD);
        boolean last = st == State.PENDING && left <= 60;
        boolean ok = st == State.CANCEL;
        int edgeTop = ok ? Colors.RIND : PINK, edgeBottom = ok ? Colors.RIND_DEEP : VIOLET;
        float pulse = last && anim ? 0.5f + 0.5f * (float) Math.sin(now * 6) : 0;
        // появление: лёгкая «вспышка» контура в первые полсекунды
        float flash = anim ? 1 - Anim.clamp01((float) ((now - shownAt) / 0.6)) : 0;

        // фон — как у скорборда: тёмная слива, неоновый контур цвета арбузной мякоти
        ui.shadow(0, 3, W, H, 10, 0x77060210);
        ui.outline(-1.2f, -1.2f, W + 2.4f, H + 2.4f, 8.2f, 1.4f, Colors.alpha(edgeTop, 0.16f + 0.25f * Math.max(pulse, flash)));
        ui.roundV(0, 0, W, H, 7, 0xF51C1426, 0xF50E0B14);
        ui.outlineV(0, 0, W, H, 7, 0.8f, Colors.alpha(edgeTop, 0.95f), Colors.alpha(edgeBottom, 0.75f));
        ui.glow(17, H / 2, 22, 16, Colors.alpha(edgeTop, 0.16f + 0.12f * pulse));
        TabPanel.leaves(ui, W - 3, H - 3, 13, 2.2f + (anim ? (float) Math.sin(now * 1.4) * 0.07f : 0), true, 0.95f);

        // значок: кружок, бегущее пунктирное кольцо цвета корки, песочные часы
        float cx = 17, cy = H / 2;
        ui.circle(cx, cy, 11, Colors.alpha(edgeTop, 0.16f));
        float spin = anim ? (float) (now * (st == State.NOW ? 5 : 1.2)) : 0;
        ui.imageRotated(Ui.DASH_RING, cx, cy, 23, spin, Colors.alpha(ok ? Colors.RIND : Colors.RIND, 0.9f));
        if (ok) ui.image(Ui.CHECK, cx - 5, cy - 5, 10, 10, Colors.RIND);
        else {
            // песочные часы раз в 4 секунды переворачиваются (в последнюю минуту — чаще)
            float flip = 0;
            if (anim && st == State.PENDING) {
                double period = last ? 2 : 4;
                float ph = (float) ((now % period) / period);
                flip = (float) Math.PI * Anim.easeInOut(Anim.clamp01((ph - 0.8f) / 0.2f));
            }
            ui.imageRotated(I_CLOCK, cx, cy, 11, flip, 0xFFFF8FB0);
        }

        float tx = 34;
        String title = switch (st) {
            case CANCEL -> "Перезагрузка отменена";
            case NOW -> "Перезагружаемся!";
            default -> "Перезагрузка сервера";
        };
        ui.text(title, tx, 10.5f, Font.DISPLAY, 5.6f, Colors.SNOW, 0);

        if (st == State.PENDING) {
            if (last) {
                // последняя минута: крупный отсчёт справа, подпись — что делать
                String sec = left >= 60 ? "1:00" : "0:" + (left < 10 ? "0" : "") + left;
                ui.text(sec, W - 9, 20, Font.DISPLAY, 9.5f, Colors.lerp(Colors.MELON, Colors.LAMP_SOFT, pulse * 0.5f), 1);
                ui.text("Не стой в лаве!", tx, 20.5f, Font.TEXT, 5.4f, Colors.LAMP_SOFT, 0);
            } else {
                String l = leftText(left);
                ui.text(l, tx, 20.5f, Font.TEXT, 5.6f, Colors.RIND, 0);
                if (!time.isEmpty()) {
                    float lw = ui.measure(l, Font.TEXT, 5.6f);
                    ui.text("  ·  в " + time, tx + lw, 20.5f, Font.TEXT, 5.2f, Colors.DIM, 0);
                }
            }
            // полоска оставшегося времени: мякоть → фиолет, тает к перезагрузке
            float bw = W - tx - (last ? 34 : 11), by = 26.5f;
            float frac = (float) Math.max(0, Math.min(1, leftD / (last ? 60 : window)));
            ui.round(tx, by, bw, 2.2f, 1.1f, 0x30FFFFFF);
            if (frac > 0.01f) {
                ui.shadow(tx, by, bw * frac, 2.2f, 3, Colors.alpha(PINK, 0.35f));
                ui.roundGradientH(tx, by, Math.max(2.2f, bw * frac), 2.2f, 1.1f, PINK, VIOLET);
            }
        } else if (st == State.CANCEL) {
            ui.text("Играем дальше!", tx, 21, Font.TEXT, 5.6f, Colors.RIND, 0);
        } else {
            ui.text("Вернёмся через минутку", tx, 21, Font.TEXT, 5.6f, Colors.MUTED, 0);
        }
    }

    /** "через 5 минут", "через 1 мин 30 с". */
    static String leftText(long s) {
        if (s < 60) return "через " + s + " " + plural(s, "секунду", "секунды", "секунд");
        long m = s / 60, r = s % 60;
        if (m >= 3) {
            long mm = r >= 30 ? m + 1 : m;
            return "через " + mm + " " + plural(mm, "минуту", "минуты", "минут");
        }
        return r == 0 ? "через " + m + " " + plural(m, "минуту", "минуты", "минут") : "через " + m + " мин " + r + " с";
    }

    private static String plural(long n, String one, String few, String many) {
        long a = Math.abs(n), m100 = a % 100, m10 = a % 10;
        if (m100 >= 11 && m100 <= 14) return many;
        if (m10 == 1) return one;
        if (m10 >= 2 && m10 <= 4) return few;
        return many;
    }
}
