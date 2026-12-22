package fun.arbuzikland.client.screen;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.CafeState;
import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.net.CafeActionPayload;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.cursor.StandardCursors;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.village.VillagerProfession;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Рыбное кафе: пять заказов висят на рейке, как чеки на кухне. Всё, что нужно для сдачи (вес, цена, прогресс),
 * написано прямо на чеке. Экран только показывает присланное сервером и сообщает о нажатиях: считает и проверяет
 * плагин ArbuzikLand_Fishing. Координаты — дизайн-пиксели макета 1920×1080.
 */
public class CafeScreen extends Screen {
    private static final float X = 260, Y = 90, W = 1400, H = 900;
    private static final float TICKET_Y = 296, TICKET_W = 251, TICKET_H = 510, TICKET_GAP = 18, PAD = 18;
    private static final float BAG_X = 296, BAG_Y = 846, BAG_W = 958, BAG_H = 112;
    private static final float ALL_X = 1272, ALL_W = 350;

    private static final int PAPER = 0xFFFDF0DF, PAPER_READY = 0xFFFFF8EC, INK = 0xFF2B1C38, INK_SOFT = 0xFF6D5A7C;
    private static final int LINE = 0xFFDCC8B4, SLOT = 0xFFE2CFBD, IDLE = 0xFFEADACA;
    private static final int RED = 0xFFD93450, RED_DEEP = 0xFF9C1F38, GREEN = 0xFF2F9A5B, AMBER = 0xFFFFB84D;
    private static final int DARK = 0xFF120C1D, EDGE = 0xFF4B3A68;

    private static final Identifier TOOTH = Identifier.of(ArbuzikClient.MOD_ID, "textures/gui/tooth.png");
    private static final Identifier CLOCK = Identifier.of("arbuzik", "textures/item/fishing/ui/cafe_clock.png");
    private static final Identifier WALLET = Identifier.of("arbuzik", "textures/item/fishing/ui/wallet.png");

    /** Сервер не ответил за это время (секунды) — снова даём нажимать. */
    private static final double PENDING_TIMEOUT = 1.5;
    private static final double DROP = 0.24, DROP_STEP = 0.04, TEAR = 0.22, NOTE_TIME = 5, COIN_TIME = 0.55;

    private record Hit(float x, float y, float w, float h, Runnable action) {}

    private record Coin(float x, float y, double at) {}

    private CafeState state;
    /** Когда сменятся заказы, по часам клиента (секунды Anim.now()). */
    private double nextAt;
    private double boardAt;
    /** Прошлая доска, пока её чеки срываются. */
    private CafeState torn;
    private double tornAt;
    private double[] stampAt = new double[0];
    private double pendingAt = -10;
    private String note = "";
    private double noteAt = -10;
    private double coinsFrom;
    private double coinsAt = -10;
    private boolean help;
    private float bagScroll, bagMax;
    private LivingEntity standIn;

    private final List<Coin> coins = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Anim.Spring> springs = new HashMap<>();
    private float mx, my;

    private CafeScreen(CafeState state) {
        super(Text.literal("Рыбное кафе"));
        this.state = state;
        this.coinsFrom = state.coins();
        this.boardAt = Anim.now();
        this.stampAt = oldStamps(state);
    }

    /** Пакет arbuzik:cafe_state: открыть окно, обновить открытое или закрыть. */
    public static void apply(String json) {
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            CafeScreen open = mc.currentScreen instanceof CafeScreen s ? s : null;
            if (o.has("close")) {
                if (open != null) mc.setScreen(null);
                return;
            }
            CafeState next = CafeState.parse(o);
            if (open == null) {
                if (!o.has("open")) return;
                open = new CafeScreen(next);
                mc.setScreen(open);
                open.sound(SoundEvents.ITEM_BOOK_PAGE_TURN, 1f);
            } else {
                open.update(next);
            }
            open.nextAt = Anim.now() + o.get("left").getAsLong() / 1000.0;
            if (o.has("note")) {
                open.note = o.get("note").getAsString();
                open.noteAt = Anim.now();
            }
        } catch (RuntimeException e) {
            ArbuzikClient.LOG.warn("Не понял arbuzik:cafe_state: {}", json, e);
        }
    }

    /** Что сейчас на доске (для скриншот-теста). */
    public CafeState state() {
        return state;
    }

    private static double[] oldStamps(CafeState s) {
        double[] a = new double[s.orders().size()];
        Arrays.fill(a, -10);
        return a;
    }

    private void update(CafeState next) {
        double now = Anim.now();
        pendingAt = -10;
        // старая реплика уже не к месту: заказы другие или игрок уже подошёл к повару
        if (next.batch() != state.batch() || next.deliver() != state.deliver()) noteAt = -10;
        if (next.coins() != state.coins()) {
            coinsFrom = shownCoins();
            coinsAt = now;
        }
        if (next.batch() != state.batch()) {
            torn = state;
            tornAt = now;
            boardAt = now + (animated() ? TEAR * 0.7 : 0);
            stampAt = oldStamps(next);
            springs.clear();
            sound(SoundEvents.ITEM_BOOK_PAGE_TURN, 0.8f);
        } else {
            for (int i = 0; i < next.orders().size(); i++) {
                int added = next.orders().get(i).done() - state.orders().get(i).done();
                if (added <= 0) continue;
                for (int k = 0; animated() && k < Math.min(added, 8); k++) {
                    coins.add(new Coin(ticketX(next, i) + TICKET_W / 2, TICKET_Y + 465, now + k * 0.05));
                }
                if (next.orders().get(i).closed()) {
                    stampAt[i] = now;
                    sound(SoundEvents.BLOCK_WOOD_PLACE, 0.6f);
                }
            }
        }
        state = next;
    }

    private double shownCoins() {
        float p = animated() ? Anim.ease(Anim.progress(coinsAt, 0.3, 0.6)) : 1;
        return coinsFrom + (state.coins() - coinsFrom) * p;
    }

    private void sound(SoundEvent s, float pitch) {
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(s, pitch));
    }

    private void send(String action, int order) {
        if (!ClientPlayNetworking.canSend(CafeActionPayload.ID)) return;
        JsonObject o = new JsonObject();
        o.addProperty("action", action);
        o.addProperty("batch", state.batch());
        if (order >= 0) o.addProperty("order", order);
        ClientPlayNetworking.send(new CafeActionPayload(o.toString()));
    }

    private void deliver(String action, int order) {
        if (pending()) return;
        pendingAt = Anim.now();
        sound(SoundEvents.UI_BUTTON_CLICK.value(), 1f);
        send(action, order);
    }

    private boolean pending() {
        return Anim.now() - pendingAt < PENDING_TIMEOUT;
    }

    private static boolean animated() {
        return ClientConfig.get().animations;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void removed() {
        send("close", -1);
    }

    // ------------------------------------------------------------------ рисование

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        if (ClientConfig.get().fxBlur) applyBlur(ctx);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        super.render(ctx, mouseX, mouseY, deltaTicks);
        hits.clear();
        Ui ui = new Ui(ctx, client);
        mx = ui.mx(mouseX);
        my = ui.my(mouseY);
        ui.begin();
        ui.rect(ui.fullX - 1, ui.fullY - 1, ui.fullW + 2, ui.fullH + 2, 0xA00B0812);
        window(ui);
        header(ui);
        ui.roundV(288, 290, 1344, 14, 7, 0xFFC9BCD8, 0xFF6D5F80);
        tickets(ui);
        bag(ui);
        all(ui);
        flyingCoins(ui);
        if (help) help(ui);
        ui.end();
        for (int i = hits.size() - 1; i >= 0; i--) {
            if (inside(hits.get(i))) {
                ctx.setCursor(StandardCursors.POINTING_HAND);
                break;
            }
        }
    }

    private void window(Ui ui) {
        ui.shadow(X, Y + 24, W, H, 60, 0xAA000000);
        ui.round(X - 2, Y - 2, W + 4, H + 4, 28, EDGE);
        ui.roundV(X, Y, W, H, 26, 0xFF251A38, 0xFF171024);
        // навес
        int n = 21;
        float x0 = X - 12, sw = (W + 24) / n;
        ui.shadow(x0, 82, W + 24, 40, 14, 0x66000000);
        for (int i = 0; i < n; i++) {
            int c = i % 2 == 0 ? Colors.MELON : 0xFFFFF1E2;
            ui.round(x0 + i * sw, 76, sw, 58, sw / 2, c);
            boolean first = i == 0, last = i == n - 1;
            ui.round(x0 + i * sw, 76, sw, 34, first || last ? 14 : 1, c);
            if (first) ui.round(x0 + sw / 2, 76, sw / 2, 34, 1, c);
            if (last) ui.round(x0 + i * sw, 76, sw / 2, 34, 1, c);
        }
    }

    private void header(Ui ui) {
        ui.round(296, 156, 108, 108, 24, Colors.LAMP);
        ui.roundV(300, 160, 100, 100, 20, 0xFF5A86B8, 0xFF2C3E66);
        portrait(ui, 302, 162, 398, 258);
        ui.text("Рыбное кафе", 424, 194, Font.DISPLAY, 34, 0xFFFFF1E2, 0);

        // справа налево: справка, монеты, таймер; репликой занимаем то, что осталось
        float right = 1622;
        boolean hov = inside(1564, 179, 58, 62);
        ui.panel(1564, 179, 58, 62, 18, hov ? 0xFF2A1E3E : DARK, EDGE, 1.5f);
        ui.text("?", 1593, 210, Font.DISPLAY, 24, 0xFFFFF1E2, 0.5f);
        hits.add(new Hit(1564, 179, 58, 62, () -> {
            help = true;
            sound(SoundEvents.UI_BUTTON_CLICK.value(), 1f);
        }));
        right -= 58 + 20;
        right = pill(ui, right, WALLET, "Монеты", num(Math.round(shownCoins())), 0xFFFFF1E2);
        long left = Math.max(0, (long) Math.ceil(nextAt - Anim.now()));
        right = pill(ui, right, CLOCK, "Новые заказы", String.format(Locale.ROOT, "%d:%02d", left / 60, left % 60),
                left <= 300 ? 0xFFFF6B7E : 0xFFFFF1E2);

        String say = Anim.now() - noteAt < NOTE_TIME ? note : phrase(left);
        fit(ui, "«" + say + "»", 424, 235, Font.TEXT, 21, 0xFFD9CBE8, 0, right - 424);
    }

    /** Плашка «значок, подпись, число»; возвращает правый край для следующей слева. */
    private float pill(Ui ui, float right, Identifier icon, String label, String value, int color) {
        float w = 68 + Math.max(ui.measure(label, Font.TEXT, 17), ui.measure(value, Font.DISPLAY, 23)) + 20;
        float x = right - w;
        ui.panel(x, 179, w, 62, 18, DARK, EDGE, 1.5f);
        ui.image(icon, x + 20, 192, 36, 36, 0xFFFFFFFF);
        ui.text(label, x + 68, 196, Font.TEXT, 17, 0xFFB8A6CC, 0);
        ui.text(value, x + 68, 221, Font.DISPLAY, 23, color, 0);
        return x - 20;
    }

    private String phrase(long left) {
        CafeState.Order ready = null;
        boolean allClosed = true;
        for (CafeState.Order o : state.orders()) {
            allClosed &= o.closed();
            if (ready == null && o.ready()) ready = o;
        }
        int v = (int) Math.floorMod(state.batch(), 3L);
        if (allClosed) return new String[]{"Кастрюли полны! Жди новых заказов", "Ты накормил весь спавн, спасибо!", "Всё сдано. Отдыхай, рыбак!"}[v];
        if (!state.deliver()) return "Присматривай, что наловить, и приноси мне на спавн";
        if (left <= 300) return "Поторопись, меню вот-вот сменится!";
        if (ready != null) {
            String fish = ready.name().toLowerCase(Locale.ROOT);
            return new String[]{"О, " + fish + "! Неси сюда, сковородка уже греется", "Вижу, у тебя " + fish + ". Как раз к обеду!",
                    "Пахнет удачным уловом! Это " + fish + "?"}[v];
        }
        return new String[]{"Сковородка пустая, выручай!", "Гости ждут, а рыбы нет. Поможешь?", "Удочку в руки, и за дело!"}[v];
    }

    // ------------------------------------------------------------------ чеки

    private static float ticketX(CafeState s, int i) {
        int n = s.orders().size();
        return X + (W - n * TICKET_W - (n - 1) * TICKET_GAP) / 2 + i * (TICKET_W + TICKET_GAP);
    }

    private void tickets(Ui ui) {
        if (torn != null) {
            float t = Anim.progress(tornAt, 0, TEAR);
            if (t >= 1 || !animated()) {
                torn = null;
            } else {
                for (int i = 0; i < torn.orders().size(); i++) {
                    ui.push();
                    ui.setAlpha(1 - t);
                    ui.translate(ticketX(torn, i), TICKET_Y + 160 * t * t);
                    ui.m().rotate((i % 2 == 0 ? 0.05f : -0.05f) * t);
                    ticket(ui, torn.orders().get(i), i, false, false, -10);
                    ui.pop();
                }
                ui.setAlpha(1);
            }
        }
        for (int i = 0; i < state.orders().size(); i++) {
            CafeState.Order o = state.orders().get(i);
            float x = ticketX(state, i);
            float t = animated() ? Anim.progress(boardAt, i * DROP_STEP, DROP) : 1;
            if (t <= 0) continue;
            boolean live = t >= 1 && torn == null;
            boolean over = live && !help && inside(x, TICKET_Y, TICKET_W, TICKET_H);
            boolean can = o.ready() && state.deliver();
            float lift = spring("t" + i, over ? 1 : 0);
            ui.push();
            ui.setAlpha(Anim.clamp01(t * 2));
            ui.translate(x, TICKET_Y - 50 * (1 - Anim.ease(t)) - 4 * lift);
            if (!live) {
                // качнулся на рейке и замер
                ui.translate(TICKET_W / 2, 0);
                ui.m().rotate((float) Math.sin(t * Math.PI * 2) * 0.03f * (1 - t));
                ui.translate(-TICKET_W / 2, 0);
            }
            boolean hot = live && can && !help && inside(x + 16, TICKET_Y + 432, TICKET_W - 32, 66);
            ticket(ui, o, i, true, hot, stampAt[i]);
            ui.pop();
            ui.setAlpha(1);
            if (live && can && !pending()) {
                int order = i;
                hits.add(new Hit(x + 16, TICKET_Y + 432, TICKET_W - 32, 66, () -> deliver("deliver", order)));
            }
        }
    }

    /** Чек в своих координатах: (0, 0) — левый верхний угол. */
    private void ticket(Ui ui, CafeState.Order o, int index, boolean live, boolean hot, double stamp) {
        boolean closed = o.closed(), can = o.ready() && state.deliver();
        float cx = TICKET_W / 2, r = TICKET_W - PAD;
        int paper = can ? PAPER_READY : PAPER;
        ui.shadow(2, 14, TICKET_W - 4, TICKET_H, 18, 0x66000000);
        ui.round(0, 0, TICKET_W, TICKET_H, 1, paper);
        int teeth = 14;
        float tw = TICKET_W / teeth;
        for (int i = 0; i < teeth; i++) ui.image(TOOTH, i * tw, TICKET_H - 0.5f, tw, 10, paper);
        ui.round(cx - 23, 0, 46, 16, 8, 0xFF3C2D52);
        ui.round(cx - 23, 0, 46, 8, 1, 0xFF3C2D52);

        float a = ui.alpha();
        if (closed) ui.setAlpha(a * 0.45f);
        boolean when = !o.when().isEmpty();
        ui.text(o.rarityTitle(), cx, 38, Font.TEXT, 18, rarity(o.rarity()), 0.5f);
        float fs = when ? 96 : 112;
        ui.image(o.fish(), cx - fs / 2, 54, fs, fs, 0xFFFFFFFF);
        name(ui, o.name(), cx, when ? 176 : 189, TICKET_W - 24);
        float wy = when ? 216 : 232;
        float ws = Math.min(18, 18 * (TICKET_W - 24 - 36) / Math.max(1, ui.measure(o.waterTitle(), Font.TEXT, 18)));
        float ww = 36 + ui.measure(o.waterTitle(), Font.TEXT, ws);
        ui.image(o.water(), cx - ww / 2, wy - 14, 28, 28, 0xFFFFFFFF);
        ui.text(o.waterTitle(), cx - ww / 2 + 36, wy, Font.TEXT, ws, INK, 0);
        if (when) ui.text(o.when(), cx, 242, Font.TEXT, 17, 0xFF9A5B00, 0.5f);
        row(ui, 258, "Вес", o.weight(), INK, false);
        row(ui, 290, "За штуку", o.from() == o.to() ? num(o.from()) : num(o.from()) + "–" + num(o.to()), INK, true);
        row(ui, 322, "К скупщику", o.premium(), 0xFF1D7D45, false);
        ui.setAlpha(a);

        // прогресс: деление на рыбу
        float shown = live ? spring("p" + index, o.done()) : o.done();
        float gap = o.max() > 14 ? 1.5f : 3, sw = (r - PAD - gap * (o.max() - 1)) / o.max();
        for (int i = 0; i < o.max(); i++) {
            float sx = PAD + i * (sw + gap), fill = Anim.clamp01(shown - i);
            ui.round(sx, 366, sw, 12, 3, i < o.done() + o.take() && !closed ? AMBER : SLOT);
            if (fill > 0.02f) ui.round(sx, 366, sw * fill, 12, 3, GREEN);
        }
        ui.text(o.done() + " из " + o.max(), PAD, 394, Font.TEXT, 17, INK, 0);
        ui.text(closed ? "всё сдано" : o.done() > 0 || o.need() == 1 ? "можно по одной" : "мин. " + o.need() + " за раз",
                r, 394, Font.TEXT, 17, INK_SOFT, 1);

        button(ui, o, closed, can, hot);
        if (closed) stamp(ui, cx, stamp);
    }

    private void button(Ui ui, CafeState.Order o, boolean closed, boolean can, boolean hot) {
        float x = 16, y = 436, w = TICKET_W - 32, h = 58, cy = y + h / 2;
        if (closed) {
            ui.round(x, y, w, h, 14, 0xFFD5ECD9);
            ui.text("Повар доволен", x + w / 2, cy, Font.TEXT, 18, 0xFF1D6B3D, 0.5f);
            return;
        }
        if (can) {
            float a = ui.alpha();
            if (pending()) ui.setAlpha(a * 0.55f);
            ui.round(x, y + 5, w, h, 14, RED_DEEP);
            ui.round(x, y + (hot ? 1 : 0), w, h, 14, hot ? 0xFFE8425F : RED);
            float ty = cy + (hot ? 1 : 0);
            String give = "Сдать " + o.take(), pay = "+" + num(o.pay());
            float size = Math.min(21, 21 * (w - 28 - 23 - 10) / (ui.measure(give, Font.TEXT, 21) + ui.measure(pay, Font.TEXT, 21)));
            ui.text(give, x + 14, ty, Font.TEXT, size, 0xFFFFFFFF, 0);
            coinText(ui, pay, x + w - 14, ty, size, 0xFFFFFFFF, 1);
            ui.setAlpha(a);
            return;
        }
        ui.round(x, y, w, h, 14, IDLE);
        if (!state.deliver()) {
            fit(ui, "Сдать у повара на спавне", x + w / 2, cy, Font.TEXT, 18, INK_SOFT, 0.5f, w - 16);
            return;
        }
        int lack = o.need() - o.fits();
        String left, right;
        if (o.fits() > 0) {
            left = "Ещё " + lack + " " + plural(lack, "рыба", "рыбы", "рыб");
            right = "есть " + o.fits();
        } else if (o.done() > 0) {
            left = "Налови ещё";
            right = "до " + (o.max() - o.done()) + " шт.";
        } else {
            left = (lack == 1 ? "Нужна " : "Нужно ") + lack;
            right = "нет с собой";
        }
        ui.text(left, x + 14, cy, Font.TEXT, 18, INK_SOFT, 0);
        ui.text(right, x + w - 14, cy, Font.TEXT, 18, INK_SOFT, 1);
    }

    private void stamp(Ui ui, float cx, double at) {
        float t = animated() ? Anim.progress(at, 0, 0.22) : 1;
        if (t <= 0) return;
        float a = ui.alpha();
        ui.push();
        ui.setAlpha(a * t);
        ui.translate(cx, 256);
        ui.m().rotate(-0.21f);
        float s = 1 + 0.9f * (1 - Anim.ease(t));
        ui.m().scale(s, s);
        ui.round(-110, -30, 220, 60, 12, 0xD9FDF0DF);
        ui.outline(-110, -30, 220, 60, 12, 5, GREEN);
        ui.text("Закрыт", 0, 0, Font.DISPLAY, 26, GREEN, 0.5f);
        ui.pop();
        ui.setAlpha(a);
    }

    private void row(Ui ui, float y, String key, String value, int color, boolean coin) {
        for (float x = PAD; x < TICKET_W - PAD - 1; x += 11) ui.rect(x, y, Math.min(7, TICKET_W - PAD - x), 2, LINE);
        ui.text(key, PAD, y + 17, Font.TEXT, 18, INK_SOFT, 0);
        float max = TICKET_W - 2 * PAD - ui.measure(key, Font.TEXT, 18) - 10 - (coin ? 23 : 0);
        float size = Math.min(20, 20 * max / ui.measure(value, Font.TEXT, 20));
        if (coin) coinText(ui, value, TICKET_W - PAD, y + 17, size, color, 1);
        else ui.text(value, TICKET_W - PAD, y + 17, Font.TEXT, size, color, 1);
    }

    /** Число и монетка после него. */
    private void coinText(Ui ui, String s, float x, float cy, float size, int color, float align) {
        float tw = ui.measure(s, Font.TEXT, size), w = tw + 23;
        float x0 = x - w * align;
        ui.text(s, x0, cy, Font.TEXT, size, color, 0);
        coin(ui, x0 + tw + 14.5f, cy, 8.5f);
    }

    private static void coin(Ui ui, float cx, float cy, float r) {
        ui.circle(cx, cy, r, 0xFFD08A12);
        ui.circle(cx, cy, r * 0.65f, 0xFFFFC93C);
    }

    /** Название рыбы: целиком в строку, если влезает, иначе в две. */
    private static void name(Ui ui, String name, float cx, float cy, float max) {
        int cut = name.indexOf(' ');
        if (cut < 0 || ui.measure(name, Font.DISPLAY, 20) <= max) {
            fit(ui, name, cx, cy, Font.DISPLAY, 20, INK, 0.5f, max);
            return;
        }
        fit(ui, name.substring(0, cut), cx, cy - 12, Font.DISPLAY, 20, INK, 0.5f, max);
        fit(ui, name.substring(cut + 1), cx, cy + 12, Font.DISPLAY, 20, INK, 0.5f, max);
    }

    /** Текст, который ужимается, если не помещается в max. */
    private static void fit(Ui ui, String s, float x, float cy, Font font, float size, int color, float align, float max) {
        float w = ui.measure(s, font, size);
        ui.text(s, x, cy, font, w > max ? size * max / w : size, color, align);
    }

    // ------------------------------------------------------------------ нижняя полоса

    private void bag(Ui ui) {
        ui.panel(BAG_X, BAG_Y, BAG_W, BAG_H, 18, DARK, EDGE, 1.5f);
        if (state.bag().isEmpty()) {
            ui.text("Рыбы с собой нет", BAG_X + BAG_W / 2, BAG_Y + 44, Font.TEXT, 21, 0xFFD9CBE8, 0.5f);
            ui.text("Поймай ту, что на чеках, и возвращайся", BAG_X + BAG_W / 2, BAG_Y + 72, Font.TEXT, 17, 0xFFB8A6CC, 0.5f);
            return;
        }
        ui.text("Рыба с собой: в зелёной рамке та, что подходит к заказам", BAG_X + 18, BAG_Y + 22, Font.TEXT, 17, 0xFFB8A6CC, 0);
        float x0 = BAG_X + 18, y = BAG_Y + 40, h = 56, view = BAG_W - 36;
        float total = -12;
        for (CafeState.Bag b : state.bag()) total += chipWidth(ui, b) + 12;
        bagMax = Math.max(0, total - view);
        bagScroll = Math.max(0, Math.min(bagMax, bagScroll));
        float scroll = spring("scroll", bagScroll);
        ui.ctx.enableScissor(Math.round(x0 - 2), Math.round(y - 2), Math.round(x0 + view + 2), Math.round(y + h + 2));
        float x = x0 - scroll;
        for (CafeState.Bag b : state.bag()) {
            float w = chipWidth(ui, b);
            boolean good = b.why().isEmpty();
            boolean can = good && state.deliver() && state.orders().get(b.order()).ready() && !pending();
            float vx = Math.max(x, x0), vw = Math.min(x + w, x0 + view) - vx;
            boolean hot = can && !help && vw > 0 && inside(vx, y, vw, h);
            ui.panel(x, y, w, h, 12, hot ? 0xFF3A2A56 : 0xFF2A1E3E, good ? Colors.RIND : EDGE, 2);
            ui.image(b.fish(), x + 8, y + 6, 44, 44, good ? 0xFFFFFFFF : 0x8CFFFFFF);
            ui.text(chipText(b), x + 60, y + h / 2, Font.TEXT, 18, good ? 0xFFFFF1E2 : 0xFFB8A6CC, 0);
            if (can && vw > 0) hits.add(new Hit(vx, y, vw, h, () -> deliver("deliver", b.order())));
            x += w + 12;
        }
        ui.ctx.disableScissor();
        if (bagMax > 0) {
            float bw = view * view / total;
            ui.round(x0, BAG_Y + BAG_H - 9, view, 3, 1.5f, 0x30FFFFFF);
            ui.round(x0 + (view - bw) * scroll / bagMax, BAG_Y + BAG_H - 9, bw, 3, 1.5f, 0xFFB8A6CC);
        }
    }

    private static String chipText(CafeState.Bag b) {
        if (b.why().isEmpty()) return "×" + b.count();
        return b.count() > 1 ? "×" + b.count() + " " + b.why() : b.why();
    }

    private static float chipWidth(Ui ui, CafeState.Bag b) {
        return 74 + ui.measure(chipText(b), Font.TEXT, 18);
    }

    private void all(Ui ui) {
        int orders = 0, fish = 0;
        long pay = 0;
        for (CafeState.Order o : state.orders()) {
            if (o.ready()) {
                orders++;
                fish += o.take();
                pay += o.pay();
            }
        }
        float cx = ALL_X + ALL_W / 2;
        if (orders == 0 || !state.deliver()) {
            ui.panel(ALL_X, BAG_Y, ALL_W, BAG_H, 20, 0xFF2A1E3E, EDGE, 1.5f);
            ui.text("Сдать всё", cx, BAG_Y + 42, Font.DISPLAY, 26, 0xFF8F7DA6, 0.5f);
            ui.text(state.deliver() ? "пока нечего" : "у повара на спавне", cx, BAG_Y + 75, Font.TEXT, 19, 0xFFB8A6CC, 0.5f);
            return;
        }
        boolean hot = !help && !pending() && inside(ALL_X, BAG_Y, ALL_W, BAG_H);
        if (pending()) ui.setAlpha(0.55f);
        float y = BAG_Y + (hot ? 1 : 0);
        ui.round(ALL_X, BAG_Y + 7, ALL_W, BAG_H, 20, RED_DEEP);
        ui.round(ALL_X, y, ALL_W, BAG_H, 20, hot ? 0xFFE8425F : RED);
        ui.text("Сдать всё", cx, y + 42, Font.DISPLAY, 26, 0xFFFFFFFF, 0.5f);
        String sum = orders + " " + plural(orders, "заказ", "заказа", "заказов") + ", " + fish + " "
                + plural(fish, "рыба", "рыбы", "рыб") + ", +" + num(pay);
        coinText(ui, sum, cx, y + 75, Math.min(20, 20 * (ALL_W - 50) / ui.measure(sum, Font.TEXT, 20)), 0xFFFFFFFF, 0.5f);
        ui.setAlpha(1);
        if (!pending()) hits.add(new Hit(ALL_X, BAG_Y, ALL_W, BAG_H, () -> deliver("all", -1)));
    }

    private void flyingCoins(Ui ui) {
        double now = Anim.now();
        coins.removeIf(c -> now - c.at > COIN_TIME);
        for (Coin c : coins) {
            float t = Anim.clamp01((float) ((now - c.at) / COIN_TIME));
            if (t <= 0) continue;
            float k = Anim.easeInOut(t);
            coin(ui, c.x + (1430 - c.x) * k, c.y + (210 - c.y) * k - (float) Math.sin(t * Math.PI) * 60, 11 - 2 * t);
        }
    }

    private void help(Ui ui) {
        hits.clear();
        hits.add(new Hit(ui.fullX, ui.fullY, ui.fullW, ui.fullH, () -> help = false));
        ui.rect(ui.fullX - 1, ui.fullY - 1, ui.fullW + 2, ui.fullH + 2, 0xB00B0812);
        List<String> lines = new ArrayList<>(List.of(
                "Выбери заказ: на чеке написано, какая рыба нужна, откуда и какого веса.",
                "Налови и принеси повару на спавн.",
                "В первый раз нужен минимум штук, потом можно доносить по одной.",
                "Заказы одни на всех, но максимум у каждого рыбака свой."));
        if (state.fresh() > 0) lines.add("Рыба нужна свежая: не старше " + state.fresh() + " ч.");
        lines.add("В начале каждого часа повар меняет заказы.");
        lines.add("Кафе всегда платит больше, чем скупщик.");
        float w = 860, h = 140 + lines.size() * 42, x = (ui.w - w) / 2, y = (ui.h - h) / 2;
        ui.shadow(x, y + 16, w, h, 40, 0xAA000000);
        ui.panel(x, y, w, h, 24, 0xFF251A38, EDGE, 2);
        ui.text("Как это работает", x + 44, y + 50, Font.DISPLAY, 28, 0xFFFFF1E2, 0);
        for (int i = 0; i < lines.size(); i++) {
            ui.circle(x + 50, y + 104 + i * 42, 5, Colors.MELON);
            fit(ui, lines.get(i), x + 72, y + 104 + i * 42, Font.TEXT, 21, 0xFFE8DDF2, 0, w - 116);
        }
        ui.text("Нажми, чтобы вернуться", x + w / 2, y + h - 30, Font.TEXT, 17, 0xFFB8A6CC, 0.5f);
    }

    // ------------------------------------------------------------------ повар

    /** Живой повар с головой по плечи; если его нет рядом — такой же житель-рыбак. */
    private void portrait(Ui ui, float x1, float y1, float x2, float y2) {
        LivingEntity chef = chef();
        if (chef == null) return;
        EntityRenderer<? super LivingEntity, ?> renderer = client.getEntityRenderDispatcher().getRenderer(chef);
        EntityRenderState st = renderer.getAndUpdateRenderState(chef, 1f);
        st.light = 15728880;
        st.shadowPieces.clear();
        st.outlineColor = 0;
        st.displayName = null;
        if (st instanceof LivingEntityRenderState ls) {
            float dx = Math.max(-1, Math.min(1, (mx - (x1 + x2) / 2) / 900)), dy = Math.max(-1, Math.min(1, (my - (y1 + y2) / 2) / 700));
            ls.bodyYaw = 180;
            ls.relativeHeadYaw = 28 * dx;
            ls.pitch = 18 * dy;
            ls.baseScale = 1;
        }
        int size = Math.max(1, Math.round(88 * ui.ls / ui.gui));
        Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI);
        ui.ctx.addEntity(st, size, new Vector3f(0, chef.getStandingEyeHeight() + 0.02f, 0), rot, new Quaternionf(),
                ui.toGuiX(x1), ui.toGuiY(y1), ui.toGuiX(x2), ui.toGuiY(y2));
    }

    private LivingEntity chef() {
        Entity e = state.chef() < 0 ? null : client.world.getEntityById(state.chef());
        if (e instanceof LivingEntity l) return l;
        if (standIn == null) {
            VillagerEntity v = new VillagerEntity(EntityType.VILLAGER, client.world);
            v.setVillagerData(v.getVillagerData().withProfession(Registries.VILLAGER_PROFESSION.getOrThrow(VillagerProfession.FISHERMAN)));
            standIn = v;
        }
        return standIn;
    }

    // ------------------------------------------------------------------ мелочи

    private static int rarity(String key) {
        return switch (key) {
            case "uncommon" -> 0xFF21804A;
            case "rare" -> 0xFF2470B3;
            case "epic" -> 0xFF8A4FD0;
            case "legendary" -> 0xFFA66300;
            default -> 0xFF75678A;
        };
    }

    private static String num(long n) {
        return String.format(Locale.ROOT, "%,d", n).replace(',', ' ');
    }

    private static String plural(long n, String one, String few, String many) {
        long a = n % 100, b = n % 10;
        if (a > 10 && a < 20) return many;
        return b == 1 ? one : b >= 2 && b <= 4 ? few : many;
    }

    private float spring(String id, float target) {
        Anim.Spring s = springs.computeIfAbsent(id, k -> new Anim.Spring(target, 220, 28));
        if (!animated()) {
            s.snap(target);
            return target;
        }
        return s.update(target);
    }

    private boolean inside(Hit h) {
        return inside(h.x, h.y, h.w, h.h);
    }

    private boolean inside(float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ------------------------------------------------------------------ ввод

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0) {
            Ui ui = new Ui(null, client);
            mx = ui.mx(click.x());
            my = ui.my(click.y());
            for (int i = hits.size() - 1; i >= 0; i--) {
                if (inside(hits.get(i))) {
                    hits.get(i).action.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        if (bagMax <= 0 || help) return false;
        bagScroll = Math.max(0, Math.min(bagMax, bagScroll - (float) (dy + dx) * 90));
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE || client.options.inventoryKey.matchesKey(input)) {
            if (help) help = false;
            else close();
            return true;
        }
        return super.keyPressed(input);
    }
}
