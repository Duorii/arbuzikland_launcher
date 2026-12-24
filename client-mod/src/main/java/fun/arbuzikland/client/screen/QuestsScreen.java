package fun.arbuzikland.client.screen;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.QuestsState;
import fun.arbuzikland.client.data.QuestsState.Progress;
import fun.arbuzikland.client.data.QuestsState.Quest;
import fun.arbuzikland.client.net.QuestsActionPayload;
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
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Задания Деда Арбузыча: слева он сам в своём дворике, справа вкладки и карточки с картинками. Экран только показывает
 * присланное сервером и сообщает о нажатиях: прогресс и награды считает плагин ArbuzikLand_Quests.
 * Координаты — дизайн-пиксели макета 1920×1080.
 */
public class QuestsScreen extends Screen {
    private static final float X = 200, Y = 80, W = 1520, H = 920;
    private static final float YARD_X = 224, YARD_Y = 104, YARD_W = 356, YARD_H = 872;
    private static final float RIGHT = 610, RIGHT_W = 1084;
    private static final float CARD_Y = 292, CARD_H = 542, SCENE_H = 236, GAP = 22, CARD_MAX = 420;
    private static final float FOOT_Y = 860, FOOT_H = 112;

    private static final int DARK = 0xFF120C1D, EDGE = 0xFF4B3A68, CARD = 0xFF2A1E3E, CREAM = 0xFFFFF1E2, SOFT = 0xFFB8A6CC;
    private static final int RED = 0xFFD93450, RED_HOT = 0xFFE8425F, RED_DEEP = 0xFF9C1F38, SLICE = 0xFFFF7A8C;

    private static final Identifier CLOCK = Identifier.of("arbuzik", "textures/item/fishing/ui/cafe_clock.png");

    /** Сервер не ответил за это время (секунды) — снова даём нажимать. */
    private static final double PENDING_TIMEOUT = 1.5;
    private static final double RISE = 0.28, RISE_STEP = 0.05, NOTE_TIME = 5, FLY_TIME = 0.6;

    private enum Tab {
        DAILY("daily", "Ежедневные", Colors.LAMP),
        WEEKLY("weekly", "Недельные", SLICE),
        SPECIAL("special", "Особые", Colors.FROST);

        final String kind, title;
        final int color;

        Tab(String kind, String title, int color) {
            this.kind = kind;
            this.title = title;
            this.color = color;
        }
    }

    private record Hit(float x, float y, float w, float h, Runnable action) {}

    /** Монетка или ломтик, летящие в кошелёк. */
    private record Fly(float x, float y, boolean slice, double at) {}

    private QuestsState state;
    private Tab tab;
    private double tabAt = Anim.now();
    /** Когда сменятся задания, по часам клиента (секунды Anim.now()). */
    private double dailyAt, weeklyAt;
    private double pendingAt = -10;
    private String note = "";
    private double noteAt = -10;
    private double walletAt = -10, coinsFrom, slicesFrom;
    private float coinsX, slicesX;
    private LivingEntity standIn;

    private final Map<String, Optional<LivingEntity>> mobs = new HashMap<>();
    private final List<Fly> flying = new ArrayList<>();
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Anim.Spring> springs = new HashMap<>();
    private float mx, my;

    private QuestsScreen(QuestsState state) {
        super(Text.literal("Задания"));
        this.state = state;
        this.coinsFrom = state.coins();
        this.slicesFrom = state.slices();
        // открываем там, где ждёт награда
        this.tab = Tab.DAILY;
        for (Tab t : Tab.values()) {
            if (state.waiting(t.kind) > 0) {
                this.tab = t;
                break;
            }
        }
    }

    /** Пакет arbuzik:quests_state: открыть окно, обновить открытое или закрыть. */
    public static void apply(String json) {
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            QuestsScreen open = mc.currentScreen instanceof QuestsScreen s ? s : null;
            if (o.has("close")) {
                if (open != null) mc.setScreen(null);
                return;
            }
            QuestsState next = QuestsState.parse(o);
            if (open == null) {
                if (!o.has("open")) return;
                open = new QuestsScreen(next);
                mc.setScreen(open);
                open.sound(SoundEvents.ITEM_BOOK_PAGE_TURN, 1f);
            } else {
                open.update(next);
            }
            JsonObject left = o.getAsJsonObject("left");
            open.dailyAt = Anim.now() + left.get("daily").getAsLong() / 1000.0;
            open.weeklyAt = Anim.now() + left.get("weekly").getAsLong() / 1000.0;
            if (o.has("note")) {
                open.note = o.get("note").getAsString();
                open.noteAt = Anim.now();
            }
        } catch (RuntimeException e) {
            ArbuzikClient.LOG.warn("Не понял arbuzik:quests_state: {}", json, e);
        }
    }

    /** Что сейчас в окне (для скриншот-теста). */
    public QuestsState state() {
        return state;
    }

    private void update(QuestsState next) {
        double now = Anim.now();
        pendingAt = -10;
        if (next.coins() != state.coins() || next.slices() != state.slices()) {
            coinsFrom = shown(coinsFrom, state.coins());
            slicesFrom = shown(slicesFrom, state.slices());
            walletAt = now;
        }
        List<Quest> cards = next.of(tab.kind);
        for (int i = 0; animated() && i < cards.size(); i++) {
            Quest q = cards.get(i);
            if (q.state() != Progress.CLAIMED || state.quests().stream().noneMatch(o -> o.key().equals(q.key()) && o.state() == Progress.DONE)) continue;
            float x = cardX(cards.size(), i) + cardW(cards.size()) / 2;
            for (int k = 0; q.coins() > 0 && k < 7; k++) flying.add(new Fly(x, CARD_Y + 420, false, now + k * 0.05));
            for (int k = 0; k < Math.min(10, q.slices()); k++) flying.add(new Fly(x, CARD_Y + 420, true, now + 0.1 + k * 0.05));
        }
        if (animated() && next.bonus() == Progress.CLAIMED && state.bonus() == Progress.DONE) {
            for (int k = 0; k < 8; k++) flying.add(new Fly(RIGHT + 60, FOOT_Y + FOOT_H / 2, false, now + k * 0.05));
        }
        // задания сменились, пока окно открыто
        if (!next.quests().stream().map(Quest::key).toList().equals(state.quests().stream().map(Quest::key).toList())) {
            tabAt = now;
            springs.clear();
        }
        state = next;
    }

    private double shown(double from, long to) {
        float p = animated() ? Anim.ease(Anim.progress(walletAt, 0.35, 0.6)) : 1;
        return from + (to - from) * p;
    }

    private void sound(SoundEvent s, float pitch) {
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(s, pitch));
    }

    private void send(String action, String key) {
        if (!ClientPlayNetworking.canSend(QuestsActionPayload.ID)) return;
        JsonObject o = new JsonObject();
        o.addProperty("action", action);
        if (key != null) o.addProperty("key", key);
        ClientPlayNetworking.send(new QuestsActionPayload(o.toString()));
    }

    private void press(String action, String key) {
        if (pending()) return;
        pendingAt = Anim.now();
        sound(SoundEvents.UI_BUTTON_CLICK.value(), 1f);
        send(action, key);
    }

    private boolean pending() {
        return Anim.now() - pendingAt < PENDING_TIMEOUT;
    }

    private void select(Tab t) {
        if (t == tab) return;
        tab = t;
        tabAt = Anim.now();
        springs.clear();
        sound(SoundEvents.ITEM_BOOK_PAGE_TURN, 1.1f);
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
        send("close", null);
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
        ui.shadow(X, Y + 24, W, H, 60, 0xAA000000);
        ui.round(X - 2, Y - 2, W + 4, H + 4, 28, EDGE);
        ui.roundV(X, Y, W, H, 26, 0xFF251A38, 0xFF171024);
        yard(ui);
        header(ui);
        tabs(ui);
        cards(ui);
        footer(ui);
        fly(ui);
        ui.end();
        for (Hit h : hits) {
            if (inside(h.x, h.y, h.w, h.h)) {
                ctx.setCursor(StandardCursors.POINTING_HAND);
                break;
            }
        }
    }

    // ------------------------------------------------------------------ Дед

    private void yard(Ui ui) {
        ui.rect(YARD_X - 3, YARD_Y - 3, YARD_W + 6, YARD_H + 6, 0xFF6B5490);
        ui.image(scene("yard"), YARD_X, YARD_Y, YARD_W, YARD_H, 0xFFFFFFFF);
        entity(ui, grandpa(), YARD_X, YARD_Y + 430, YARD_X + YARD_W, YARD_Y + YARD_H - 76, 172, true);

        // реплика в облачке над избушкой
        List<String> lines = wrap(ui, Anim.now() - noteAt < NOTE_TIME ? note : phrase(), 21, YARD_W - 88);
        float h = 36 + lines.size() * 28, y = YARD_Y + 158;
        ui.shadow(YARD_X + 22, y + 8, YARD_W - 44, h, 14, 0x66000000);
        ui.round(YARD_X + 22, y, YARD_W - 44, h, 18, 0xFFFDF0DF);
        for (int i = 0; i < 4; i++) ui.rect(YARD_X + YARD_W / 2 - 16 + i * 4, y + h - 1 + i * 4, 32 - i * 8, 5, 0xFFFDF0DF);
        for (int i = 0; i < lines.size(); i++) {
            ui.text(lines.get(i), YARD_X + YARD_W / 2, y + 32 + i * 28, Font.TEXT, 21, 0xFF2B1C38, 0.5f);
        }
        ui.rect(YARD_X, YARD_Y + YARD_H - 64, YARD_W, 64, 0xD9120C1D);
        ui.text("Дед Арбузыч", YARD_X + YARD_W / 2, YARD_Y + YARD_H - 32, Font.DISPLAY, 25, Colors.LAMP, 0.5f);
    }

    private String phrase() {
        if (state.waiting(tab.kind) > 0) return "Молодец! Награда уже ждёт, забирай";
        List<Quest> quests = state.of(tab.kind);
        if (!quests.isEmpty() && quests.stream().allMatch(q -> q.state() == Progress.CLAIMED)) {
            return tab == Tab.SPECIAL ? "Все праздничные дела сделаны. Спасибо!" : "Всё сделано! Отдохни, скоро придумаю новое";
        }
        return switch (tab) {
            case DAILY -> "Дела на сегодня. Они у всех одни, зови друзей!";
            case WEEKLY -> "Работа посерьёзнее. За неё даю арбузные ломтики";
            case SPECIAL -> "Тут праздники и важные дела. Не пропусти!";
        };
    }

    private LivingEntity grandpa() {
        Entity e = state.npc() < 0 ? null : client.world.getEntityById(state.npc());
        if (e instanceof LivingEntity l) return l;
        if (standIn == null) {
            VillagerEntity v = new VillagerEntity(EntityType.VILLAGER, client.world);
            v.setVillagerData(v.getVillagerData().withProfession(Registries.VILLAGER_PROFESSION.getOrThrow(VillagerProfession.FARMER)));
            standIn = v;
        }
        return standIn;
    }

    /** Моб в прямоугольнике, ногами к нижнему краю. scale — пикселей макета на блок; big — следит за курсором. */
    private void entity(Ui ui, LivingEntity mob, float x1, float y1, float x2, float y2, float scale, boolean big) {
        EntityRenderer<? super LivingEntity, ?> renderer = client.getEntityRenderDispatcher().getRenderer(mob);
        EntityRenderState st = renderer.getAndUpdateRenderState(mob, 1f);
        st.light = 15728880;
        st.shadowPieces.clear();
        st.outlineColor = 0;
        st.displayName = null;
        if (st instanceof LivingEntityRenderState ls) {
            float dx = Anim.clamp01((mx - (x1 + x2) / 2) / 1800 + 0.5f) * 2 - 1, dy = Anim.clamp01((my - (y1 + y2) / 2) / 1400 + 0.5f) * 2 - 1;
            ls.bodyYaw = big ? 180 + 12 * dx : 205;
            ls.relativeHeadYaw = big ? 24 * dx : -14;
            ls.pitch = big ? 16 * dy : 0;
            ls.baseScale = 1;
        }
        float px = scale * ui.ls / ui.gui;
        Quaternionf tilt = new Quaternionf().rotateX(big ? 0 : 0.12f);
        Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI).mul(tilt);
        float half = (y2 - y1) / 2 / scale;
        ui.ctx.addEntity(st, Math.max(1, Math.round(px)), new Vector3f(0, half, 0), rot, tilt,
                ui.toGuiX(x1), ui.toGuiY(y1), ui.toGuiX(x2), ui.toGuiY(y2));
    }

    // ------------------------------------------------------------------ шапка и вкладки

    private void header(Ui ui) {
        ui.text("Задания", RIGHT, 140, Font.DISPLAY, 40, CREAM, 0);
        float right = RIGHT + RIGHT_W;
        right = wallet(ui, right, true, num(Math.round(shown(slicesFrom, state.slices()))));
        wallet(ui, right - 14, false, num(Math.round(shown(coinsFrom, state.coins()))));
    }

    private float wallet(Ui ui, float right, boolean slice, String value) {
        float w = 76 + ui.measure(value, Font.DISPLAY, 22), x = right - w;
        ui.panel(x, 112, w, 56, 18, DARK, EDGE, 1.5f);
        ui.image(slice ? Ui.pix("slice") : Ui.COIN, x + 16, 124, 32, 32, 0xFFFFFFFF);
        ui.text(value, x + 58, 140, Font.DISPLAY, 22, slice ? SLICE : Colors.LAMP, 0);
        if (slice) slicesX = x + 32;
        else coinsX = x + 32;
        return x;
    }

    private void tabs(Ui ui) {
        float x = RIGHT;
        for (Tab t : Tab.values()) {
            float w = ui.measure(t.title, Font.DISPLAY, 21) + 52;
            boolean on = t == tab, hot = !on && inside(x, 200, w, 62);
            ui.panel(x, 200, w, 62, 18, on ? 0xFF3A2A56 : hot ? 0xFF2A1E3E : DARK, on ? t.color : EDGE, on ? 2.5f : 1.5f);
            ui.text(t.title, x + w / 2, 231, Font.DISPLAY, 21, on ? t.color : hot ? CREAM : SOFT, 0.5f);
            int n = state.waiting(t.kind);
            if (n > 0) {
                ui.circle(x + w - 6, 204, 16, RED);
                ui.text(Integer.toString(n), x + w - 6, 204, Font.TEXT, 20, 0xFFFFFFFF, 0.5f);
            }
            if (!on) hits.add(new Hit(x, 200, w, 62, () -> select(t)));
            x += w + 14;
        }
        if (tab == Tab.SPECIAL) return;
        long left = Math.max(0, (long) Math.ceil((tab == Tab.DAILY ? dailyAt : weeklyAt) - Anim.now()));
        String time = left >= 86400 ? left / 86400 + " д " + left % 86400 / 3600 + " ч"
                : String.format(Locale.ROOT, "%d:%02d:%02d", left / 3600, left % 3600 / 60, left % 60);
        float right = RIGHT + RIGHT_W, tw = ui.measure(time, Font.DISPLAY, 21);
        ui.text(time, right, 242, Font.DISPLAY, 21, left <= 3600 ? 0xFFFF6B7E : CREAM, 1);
        ui.text("Новые через", right, 215, Font.TEXT, 18, SOFT, 1);
        ui.image(CLOCK, right - Math.max(tw, ui.measure("Новые через", Font.TEXT, 18)) - 50, 210, 40, 40, 0xFFFFFFFF);
    }

    // ------------------------------------------------------------------ карточки

    private static float cardW(int n) {
        return Math.min(CARD_MAX, (RIGHT_W - GAP * (n - 1)) / n);
    }

    private static float cardX(int n, int i) {
        float w = cardW(n);
        return RIGHT + (RIGHT_W - w * n - GAP * (n - 1)) / 2 + i * (w + GAP);
    }

    private void cards(Ui ui) {
        List<Quest> quests = state.of(tab.kind);
        if (quests.isEmpty()) {
            ui.text("Пока пусто", RIGHT + RIGHT_W / 2, 540, Font.DISPLAY, 28, SOFT, 0.5f);
            ui.text("Загляни позже, Дед что-нибудь придумает", RIGHT + RIGHT_W / 2, 582, Font.TEXT, 21, SOFT, 0.5f);
            return;
        }
        float w = cardW(quests.size());
        for (int i = 0; i < quests.size(); i++) {
            float t = animated() ? Anim.ease(Anim.progress(tabAt, i * RISE_STEP, RISE)) : 1;
            if (t <= 0) continue;
            ui.setAlpha(t);
            card(ui, quests.get(i), cardX(quests.size(), i), CARD_Y + 30 * (1 - t), w, t >= 1);
            ui.setAlpha(1);
        }
    }

    private void card(Ui ui, Quest q, float x, float y, float w, boolean live) {
        boolean done = q.state() == Progress.DONE, claimed = q.state() == Progress.CLAIMED;
        float cx = x + w / 2, pad = 20, inner = w - pad * 2;
        if (done) ui.shadow(x, y, w, CARD_H, 26, 0x885FD08A);
        else ui.shadow(x, y + 12, w, CARD_H, 20, 0x66000000);
        ui.panel(x, y, w, CARD_H, 20, CARD, done ? Colors.RIND : EDGE, done ? 3 : 2);

        // картинка: сцена и герой задания
        float sx = x + 10, sy = y + 10, sw = w - 20;
        picture(ui, q, sx, sy, sw, claimed, live);
        if (!q.until().isEmpty()) {
            float uw = ui.measure(q.until(), Font.TEXT, 17) + 24;
            ui.round(sx + sw - uw - 8, sy + 8, uw, 30, 12, 0xD9120C1D);
            ui.text(q.until(), sx + sw - uw / 2 - 8, sy + 23, Font.TEXT, 17, CREAM, 0.5f);
        }

        float a = ui.alpha();
        if (claimed) ui.setAlpha(a * 0.5f);
        fit(ui, q.name(), cx, y + 278, Font.DISPLAY, 22, CREAM, inner);
        List<String> text = wrap(ui, q.text(), 19, inner);
        for (int i = 0; i < Math.min(2, text.size()); i++) {
            ui.text(text.get(i), cx, y + (text.size() > 1 ? 308 : 318) + i * 24, Font.TEXT, 19, SOFT, 0.5f);
        }
        float shown = spring(q.key(), q.done() / (float) q.amount());
        ui.round(x + pad, y + 354, inner, 14, 7, DARK);
        if (shown > 0.001f) ui.round(x + pad, y + 354, Math.max(14, inner * shown), 14, 7, q.state() == Progress.ACTIVE ? tab.color : Colors.RIND);
        ui.text(num(q.done()) + " из " + num(q.amount()), cx, y + 388, Font.TEXT, 19, CREAM, 0.5f);
        reward(ui, q, cx, y + 430, inner);
        ui.setAlpha(a);
        button(ui, q, x + pad, y + CARD_H - 78, inner, live);
    }

    private void picture(Ui ui, Quest q, float x, float y, float w, boolean claimed, boolean live) {
        float ih = w * 0.75f;
        if (ih < SCENE_H) ih = SCENE_H;
        float iw = ih / 0.75f;
        ui.ctx.enableScissor(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + SCENE_H));
        ui.image(scene(q.scene()), x - (iw - w) / 2, y - (ih - SCENE_H) * 0.7f, iw, ih, 0xFFFFFFFF);
        ui.ctx.disableScissor();
        float cx = x + w / 2;
        String[] icon = q.icon().split(":", 2);
        String id = icon.length > 1 ? icon[1] : "";
        LivingEntity mob = icon[0].equals("entity") ? mob(id) : null;
        if (mob != null) {
            // 3D-модель не умеет быть полупрозрачной, поэтому ждёт, пока карточка появится
            if (live) {
                float scale = Math.min(170 / mob.getHeight(), 150 / mob.getWidth());
                entity(ui, mob, x, y + 8, x + w, y + SCENE_H - 18, scale, false);
            }
        } else {
            float bob = animated() ? (float) Math.sin(Anim.now() * 1.8 + x) * 3 : 0, s = 128, top = y + (SCENE_H - s) / 2 + bob;
            ui.glow(cx, top + s / 2, 120, 110, 0x80FFF1C4);
            if (icon[0].equals("fish")) ui.image(Identifier.of("arbuzik", "textures/item/fishing/fish/" + id + ".png"), cx - s / 2, top, s, s, 0xFFFFFFFF);
            else ui.item(item(id), cx - s / 2, top, s);
        }
        if (claimed && live) {
            // поверх предмета и моба
            ui.ctx.createNewRootLayer();
            ui.rect(x, y, w, SCENE_H, 0x99120C1D);
            ui.circle(cx, y + SCENE_H / 2, 44, Colors.RIND);
            ui.image(Ui.CHECK, cx - 28, y + SCENE_H / 2 - 28, 56, 56, 0xFFFFFFFF);
        }
    }

    private static ItemStack item(String id) {
        Identifier key = Identifier.tryParse(id);
        return new ItemStack(key == null ? Items.MELON_SLICE : Registries.ITEM.getOptionalValue(key).orElse(Items.MELON_SLICE));
    }

    /** Моб для картинки; null — такого нет, тогда рисуем дольку арбуза. */
    private LivingEntity mob(String id) {
        return mobs.computeIfAbsent(id, k -> {
            Identifier key = Identifier.tryParse(k);
            Entity e = key == null ? null : Registries.ENTITY_TYPE.getOptionalValue(key).map(t -> t.create(client.world, SpawnReason.LOAD)).orElse(null);
            return e instanceof LivingEntity l ? Optional.of(l) : Optional.empty();
        }).orElse(null);
    }

    /** Награда по центру: монеты и ломтики. */
    private void reward(Ui ui, Quest q, float cx, float cy, float max) {
        String coins = q.coins() > 0 ? num(q.coins()) : "", slices = q.slices() > 0 ? Long.toString(q.slices()) : "";
        float size = 23, icon = 30, gap = 26;
        float w = (coins.isEmpty() ? 0 : icon + 8 + ui.measure(coins, Font.DISPLAY, size))
                + (slices.isEmpty() ? 0 : icon + 8 + ui.measure(slices, Font.DISPLAY, size)) + (coins.isEmpty() || slices.isEmpty() ? 0 : gap);
        ui.push();
        if (w > max) ui.scaleAt(max / w, cx, cy);
        float x = cx - w / 2;
        if (!coins.isEmpty()) {
            ui.image(Ui.COIN, x, cy - icon / 2, icon, icon, 0xFFFFFFFF);
            ui.text(coins, x + icon + 8, cy, Font.DISPLAY, size, Colors.LAMP, 0);
            x += icon + 8 + ui.measure(coins, Font.DISPLAY, size) + gap;
        }
        if (!slices.isEmpty()) {
            ui.image(Ui.pix("slice"), x, cy - icon / 2, icon, icon, 0xFFFFFFFF);
            ui.text(slices, x + icon + 8, cy, Font.DISPLAY, size, SLICE, 0);
        }
        ui.pop();
    }

    private void button(Ui ui, Quest q, float x, float y, float w, boolean live) {
        if (q.state() == Progress.DONE) {
            action(ui, "Забрать", x, y, w, 58, live, () -> press("claim", q.key()));
            return;
        }
        if (q.carried() > 0 && state.near()) {
            action(ui, "Отдать " + q.carried(), x, y, w, 58, live, () -> press("deliver", q.key()));
            return;
        }
        String text = q.state() == Progress.CLAIMED ? "Получено" : q.carried() < 0 ? "В процессе"
                : q.carried() == 0 ? "Нет с собой" : "Отнеси Деду на спавн";
        ui.round(x, y, w, 58, 14, q.state() == Progress.CLAIMED ? 0xFF23382F : 0xFF1D152C);
        fit(ui, text, x + w / 2, y + 29, Font.TEXT, 20, q.state() == Progress.CLAIMED ? Colors.RIND : SOFT, w - 20);
    }

    private void action(Ui ui, String text, float x, float y, float w, float h, boolean live, Runnable run) {
        boolean on = live && !pending(), hot = on && inside(x, y, w, h);
        float a = ui.alpha();
        if (pending()) ui.setAlpha(a * 0.55f);
        ui.round(x, y + 5, w, h, 14, RED_DEEP);
        ui.round(x, y + (hot ? 1 : 0), w, h, 14, hot ? RED_HOT : RED);
        fit(ui, text, x + w / 2, y + h / 2 + (hot ? 1 : 0), Font.DISPLAY, 20, 0xFFFFFFFF, w - 20);
        ui.setAlpha(a);
        if (on) hits.add(new Hit(x, y, w, h, run));
    }

    // ------------------------------------------------------------------ низ

    private void footer(Ui ui) {
        boolean ready = tab == Tab.DAILY && state.bonus() == Progress.DONE;
        ui.panel(RIGHT, FOOT_Y, RIGHT_W, FOOT_H, 20, DARK, ready ? Colors.RIND : EDGE, ready ? 3 : 1.5f);
        float cy = FOOT_Y + FOOT_H / 2, tx = RIGHT + 124;
        if (tab != Tab.DAILY || state.bonusCoins() <= 0) {
            boolean weekly = tab == Tab.WEEKLY;
            ui.image(Ui.pix(weekly ? "slice" : tab == Tab.DAILY ? "friends" : "star"), RIGHT + 34, cy - 32, 64, 64, 0xFFFFFFFF);
            ui.text(weekly ? "За недельные дают ломтики" : tab == Tab.DAILY ? "Задания у всех одинаковые" : "Каждое можно выполнить один раз",
                    tx, cy - 16, Font.DISPLAY, 21, CREAM, 0);
            ui.text(weekly ? "Не успел забрать награду? Дед отдаст её сам, ничего не пропадёт"
                    : tab == Tab.DAILY ? "Зови друзей и делайте их вместе" : "Праздничные задания вернутся в следующем году",
                    tx, cy + 17, Font.TEXT, 20, SOFT, 0);
            return;
        }
        List<Quest> quests = state.of("daily");
        long done = quests.stream().filter(q -> q.state() != Progress.ACTIVE).count();
        float hop = ready && animated() ? (float) Math.abs(Math.sin(Anim.now() * 3)) * 6 : 0;
        ui.item(new ItemStack(Items.CHEST), RIGHT + 24, cy - 40 - hop, 80);
        ui.text("Подарок дня", tx, cy - 16, Font.DISPLAY, 21, CREAM, 0);
        String hint = switch (state.bonus()) {
            case ACTIVE -> "Выполни все задания: готово " + done + " из " + quests.size();
            case DONE -> "Все задания выполнены, забирай!";
            case CLAIMED -> "Подарок уже у тебя. Завтра будет новый";
        };
        ui.text(hint, tx, cy + 17, Font.TEXT, 20, SOFT, 0);
        float right = RIGHT + RIGHT_W - 28;
        if (ready) {
            action(ui, "Забрать", right - 200, cy - 31, 200, 58, true, () -> press("bonus", null));
            right -= 226;
        }
        float a = state.bonus() == Progress.CLAIMED ? 0.5f : 1;
        String coins = num(state.bonusCoins());
        ui.setAlpha(a);
        ui.text(coins, right, cy, Font.DISPLAY, 26, Colors.LAMP, 1);
        ui.image(Ui.COIN, right - ui.measure(coins, Font.DISPLAY, 26) - 44, cy - 17, 34, 34, 0xFFFFFFFF);
        ui.setAlpha(1);
    }

    private void fly(Ui ui) {
        double now = Anim.now();
        flying.removeIf(c -> now - c.at > FLY_TIME);
        if (flying.isEmpty()) return;
        ui.ctx.createNewRootLayer();
        for (Fly c : flying) {
            float t = Anim.clamp01((float) ((now - c.at) / FLY_TIME));
            if (t <= 0) continue;
            float k = Anim.easeInOut(t), x = c.x + ((c.slice ? slicesX : coinsX) - c.x) * k;
            float y = c.y + (140 - c.y) * k - (float) Math.sin(t * Math.PI) * 60;
            ui.image(c.slice ? Ui.pix("slice") : Ui.COIN, x - 16, y - 16, 32, 32, 0xFFFFFFFF);
        }
    }

    // ------------------------------------------------------------------ мелочи

    private static final Set<String> SCENES = Set.of("field", "forest", "cave", "night", "water", "village",
            "snow", "nether", "road", "yard");

    private static Identifier scene(String name) {
        return Identifier.of(ArbuzikClient.MOD_ID, "textures/gui/quests/" + (SCENES.contains(name) ? name : "field") + ".png");
    }

    private static String num(long n) {
        return String.format(Locale.ROOT, "%,d", n).replace(',', ' ');
    }

    /** Текст по центру, который ужимается, если не помещается в max. */
    private static void fit(Ui ui, String s, float cx, float cy, Font font, float size, int color, float max) {
        float w = ui.measure(s, font, size);
        ui.text(s, cx, cy, font, w > max ? size * max / w : size, color, 0.5f);
    }

    private static List<String> wrap(Ui ui, String s, float size, float max) {
        List<String> out = new ArrayList<>();
        String line = "";
        for (String word : s.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && ui.measure(next, Font.TEXT, size) > max) {
                out.add(line);
                line = word;
            } else {
                line = next;
            }
        }
        out.add(line);
        return out;
    }

    private float spring(String id, float target) {
        Anim.Spring s = springs.computeIfAbsent(id, k -> new Anim.Spring(0, 120, 22));
        if (!animated()) {
            s.snap(target);
            return target;
        }
        return Anim.clamp01(s.update(target));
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
                Hit h = hits.get(i);
                if (inside(h.x, h.y, h.w, h.h)) {
                    h.action.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE || client.options.inventoryKey.matchesKey(input)) {
            close();
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_LEFT || input.key() == GLFW.GLFW_KEY_RIGHT) {
            int step = input.key() == GLFW.GLFW_KEY_LEFT ? -1 : 1;
            select(Tab.values()[Math.floorMod(tab.ordinal() + step, Tab.values().length)]);
            return true;
        }
        return super.keyPressed(input);
    }
}
