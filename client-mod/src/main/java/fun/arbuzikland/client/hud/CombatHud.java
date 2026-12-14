package fun.arbuzikland.client.hud;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.mixin.BossBarHudAccessor;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Identifier;

/**
 * Отсчёт режима боя сверху по центру (пакет arbuzik:pvp от плагина ArbuzikLand_PvP).
 * Плашка выезжает сверху при первом ударе, каждый новый удар заново заполняет полоску
 * (с короткой вспышкой), в последние 5 секунд цифры пульсируют. Когда бой кончился — плашка
 * на секунду становится зелёной «Бой окончен» и уезжает.
 * Время считаем от «combat» (мс до конца) в момент получения: часы клиента и сервера могут расходиться.
 */
public final class CombatHud {
    private CombatHud() {}

    private static final int VIOLET = 0xFFB06CFF;
    private static final Identifier I_SWORDS = Ui.icon("swords");
    static final float W = 150, H = 30;
    private static final double DONE_SHOW = 1.4;

    /** Конец боя по часам клиента (секунды Anim.now()); 0 — боя нет. */
    private static volatile double endAt;
    private static volatile double total = 30;
    private static volatile double hitAt = -10;
    private static volatile double doneAt = -10;
    private static volatile String opponent = "";

    private static final Anim.Spring slide = new Anim.Spring(1, 230, 24);

    public static void register() {
        HudElementRegistry.addLast(Identifier.of(ArbuzikClient.MOD_ID, "combat"), CombatHud::render);
    }

    public static void apply(String json) {
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            long left = o.has("combat") ? o.get("combat").getAsLong() : 0;
            long tot = o.has("total") ? o.get("total").getAsLong() : 30_000;
            String opp = o.has("opponent") ? o.get("opponent").getAsString() : "";
            show(left / 1000.0, tot / 1000.0, opp);
        } catch (Exception e) {
            ArbuzikClient.LOG.warn("Не понял arbuzik:pvp: {}", json, e);
        }
    }

    /** Начать/продлить бой (leftSeconds > 0) или закончить (0). Зовётся и из скриншот-теста. */
    public static void show(double leftSeconds, double totalSeconds, String opp) {
        double now = Anim.now();
        if (leftSeconds <= 0) {
            // сервер шлёт «0», когда бой кончился; наш отсчёт мог дойти до нуля чуть раньше
            if (endAt > 0 && now - endAt < 3) doneAt = Math.min(now, endAt);
            endAt = 0;
            return;
        }
        endAt = now + leftSeconds;
        total = Math.max(1, totalSeconds);
        hitAt = now;
        doneAt = -10;
        opponent = opp == null ? "" : opp;
    }

    public static void onDisconnect() {
        endAt = 0;
        doneAt = -10;
        slide.snap(1);
    }

    private static boolean active(double now) {
        return endAt > now;
    }

    private static void render(DrawContext ctx, RenderTickCounter tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.options.hudHidden) return;
        double now = Anim.now();
        if (endAt > 0 && endAt <= now) {
            // отсчёт дошёл до нуля — «Бой окончен», даже если пакет сервера ещё в пути
            doneAt = endAt;
            endAt = 0;
        }
        boolean done = !active(now) && now - doneAt < DONE_SHOW;
        boolean vis = active(now) || done;
        boolean anim = ClientConfig.get().animations;
        float k = anim ? slide.update(vis ? 0 : 1) : (vis ? 0 : 1);
        if (!anim) slide.snap(k);
        if (!vis && k > 0.995f) return;

        int sw = ctx.getScaledWindowWidth();
        float y = 4 + bossBarsOffset(mc) - k * (H + 12);
        Ui ui = Ui.gui(ctx);
        ui.begin();
        ui.setAlpha(Math.max(0, 1 - k * 1.3f));
        ui.push();
        ui.translate(sw / 2f - W / 2, y);
        draw(ui, now, anim, done);
        ui.pop();
        ui.end();
    }

    /** Ванильные полоски босса тоже сверху (по 19 px) — встаём под них. */
    private static float bossBarsOffset(MinecraftClient mc) {
        try {
            int n = ((BossBarHudAccessor) mc.inGameHud.getBossBarHud()).arbuzik$bars().size();
            return Math.min(n, 4) * 19;
        } catch (Throwable t) {
            return 0;
        }
    }

    static void draw(Ui ui, double now, boolean anim, boolean done) {
        double leftD = done ? 0 : Math.max(0, endAt - now);
        int left = (int) Math.ceil(leftD);
        boolean last = !done && left <= 5;
        float pulse = last && anim ? 0.5f + 0.5f * (float) Math.sin(now * 9) : 0;
        float flash = anim && !done ? 1 - Anim.clamp01((float) ((now - hitAt) / 0.45)) : 0;
        int edge = done ? Colors.RIND : Colors.MELON;
        int edge2 = done ? Colors.RIND_DEEP : VIOLET;

        // тень, свечение-вспышка от удара, стекло со сливовым фоном и неоновой кромкой
        ui.shadow(0, 3, W, H, 10, 0x88060210);
        ui.outline(-1.4f, -1.4f, W + 2.8f, H + 2.8f, 9.4f, 1.6f, Colors.alpha(edge, 0.14f + 0.45f * Math.max(flash, pulse)));
        ui.roundV(0, 0, W, H, 8, 0xF51C1426, 0xF50E0B14);
        ui.outlineV(0, 0, W, H, 8, 0.8f, Colors.alpha(edge, 0.95f), Colors.alpha(edge2, 0.75f));
        ui.glow(16, H / 2, 22, 15, Colors.alpha(edge, 0.18f + 0.2f * flash));

        // значок: два меча в кружке; от удара вздрагивает
        float cx = 16, cy = H / 2;
        ui.circle(cx, cy, 10.5f, Colors.alpha(edge, 0.18f));
        float shake = anim && flash > 0 ? (float) Math.sin(now * 70) * 0.18f * flash : 0;
        if (done) ui.image(Ui.CHECK, cx - 5, cy - 5, 10, 10, Colors.RIND);
        else ui.imageRotated(I_SWORDS, cx, cy, 13 + 2 * flash, shake, Colors.lerp(0xFFFFD0D6, Colors.SNOW, flash));

        float tx = 31;
        if (done) {
            ui.text("Бой окончен", tx, 11.5f, Font.DISPLAY, 6f, Colors.SNOW, 0);
            ui.text("Команды снова доступны", tx, 21, Font.TEXT, 5.4f, Colors.RIND, 0);
            return;
        }
        ui.text("Режим боя", tx, 10.5f, Font.DISPLAY, 6f, Colors.SNOW, 0);
        String sub = opponent.isEmpty() ? "Команды недоступны" : "против " + opponent;
        ui.text(sub, tx, 19.5f, Font.TEXT, 5.2f, Colors.MUTED, 0);

        // крупные секунды справа; в конце — пульс и цвет фонаря
        String sec = String.valueOf(Math.max(0, left));
        float big = 11 + 1.6f * pulse + 1.2f * flash;
        ui.text(sec, W - 18, H / 2 - 0.5f, Font.DISPLAY, big, Colors.lerp(Colors.MELON, Colors.LAMP_SOFT, Math.max(pulse, flash * 0.6f)), 0.5f);
        ui.text("сек", W - 18, H - 5.5f, Font.TEXT, 4.2f, Colors.DIM, 0.5f);

        // полоска времени: мякоть → фиолет, тает к концу боя
        float bx = tx, by = H - 4.2f, bw = W - tx - 34;
        float frac = (float) Math.max(0, Math.min(1, leftD / total));
        ui.round(bx, by, bw, 2.2f, 1.1f, 0x30FFFFFF);
        if (frac > 0.01f) {
            ui.shadow(bx, by, bw * frac, 2.2f, 3, Colors.alpha(Colors.MELON, 0.35f));
            ui.roundGradientH(bx, by, Math.max(2.2f, bw * frac), 2.2f, 1.1f, Colors.MELON, VIOLET);
        }
    }
}
