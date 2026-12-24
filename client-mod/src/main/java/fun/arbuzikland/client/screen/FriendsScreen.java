package fun.arbuzikland.client.screen;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.HudState;
import fun.arbuzikland.client.net.HudActionPayload;
import fun.arbuzikland.client.render.FriendArmor;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.cursor.StandardCursors;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.DyeColor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Окно друзей (Esc → «Друзья» или /friends): заявки, друзья, приглашение по нику и из списка игроков, выключатель
 * и цвет кожаной брони друзей. Списки приходят в arbuzik:hud, нажатия уходят в arbuzik:hud_action, решает всё сервер.
 * Координаты — дизайн-пиксели макета 1920×1080.
 */
public class FriendsScreen extends Screen {
    private static final float X = 340, Y = 110, W = 1240, H = 860;
    private static final float LIST_Y = 272, ROW = 76, ROW_GAP = 10;
    private static final float LEFT = 380, LEFT_W = 640, LEFT_H = 548;
    private static final float RIGHT = 1056, RIGHT_W = 484, INVITE_H = 64, ONLINE_Y = 408, ONLINE_H = 412;
    private static final float ARMOR_Y = 846, ARMOR_H = 92;
    /** Кружки цветов: центр первого и шаг. */
    private static final float DYE_X = 1118, DYE_STEP = 38;

    private static final int DARK = 0xFF120C1D, EDGE = 0xFF4B3A68, CARD = 0xFF2A1E3E, CREAM = 0xFFFFF1E2, SOFT = 0xFFB8A6CC;
    private static final int RED = 0xFFD93450, GREEN = 0xFF2F9A5B, AMBER = 0xFFFFC46B;

    private static final double NOTE_TIME = 5, SURE_TIME = 3;

    private record Hit(float x, float y, float w, float h, Runnable action) {}

    private final Screen parent;
    private String nick = "";
    private String note = "";
    private double noteAt = -10;
    /** Кого собираемся убрать из друзей: второе нажатие подтверждает. */
    private String sure = "";
    private double sureAt = -10;
    private float leftScroll, leftMax, onlineScroll, onlineMax;

    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Anim.Spring> springs = new HashMap<>();
    private float mx, my;

    public FriendsScreen(Screen parent) {
        super(Text.literal("Друзья"));
        this.parent = parent;
    }

    /** Знает ли сервер про друзей (стоит ли там ArbuzikLand_Hud). */
    public static boolean available() {
        return HudState.received && ClientPlayNetworking.canSend(HudActionPayload.ID);
    }

    /** Пакет arbuzik:friends: открыть окно или показать ответ сервера. */
    public static void apply(String json) {
        MinecraftClient mc = MinecraftClient.getInstance();
        try {
            JsonObject o = JsonParser.parseString(json).getAsJsonObject();
            if (o.has("open") && !(mc.currentScreen instanceof FriendsScreen)) mc.setScreen(new FriendsScreen(null));
            if (o.has("note") && mc.currentScreen instanceof FriendsScreen s) {
                s.note = o.get("note").getAsString();
                s.noteAt = Anim.now();
            }
        } catch (RuntimeException e) {
            ArbuzikClient.LOG.warn("Не понял arbuzik:friends: {}", json, e);
        }
    }

    private void send(String action, String name) {
        if (!ClientPlayNetworking.canSend(HudActionPayload.ID)) return;
        JsonObject o = new JsonObject();
        o.addProperty("action", action);
        o.addProperty("name", name);
        ClientPlayNetworking.send(new HudActionPayload(o.toString()));
    }

    private void invite() {
        if (nick.isEmpty()) return;
        send("friend_add", nick);
        nick = "";
    }

    private void remove(String name) {
        if (name.equals(sure) && Anim.now() - sureAt < SURE_TIME) {
            sure = "";
            send("friend_remove", name);
        } else {
            sure = name;
            sureAt = Anim.now();
        }
    }

    private static boolean animated() {
        return ClientConfig.get().animations;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        client.setScreen(parent);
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
        header(ui);
        people(ui);
        invitePanel(ui);
        online(ui);
        armor(ui);
        ui.end();
        for (Hit h : hits) {
            if (inside(h.x, h.y, h.w, h.h)) {
                ctx.setCursor(StandardCursors.POINTING_HAND);
                break;
            }
        }
    }

    private void header(Ui ui) {
        ui.image(Ui.pix("friends"), LEFT, 140, 72, 72, 0xFFFFFFFF);
        ui.text("Друзья", LEFT + 92, 160, Font.DISPLAY, 36, CREAM, 0);
        List<HudState.Friend> friends = HudState.friends;
        long on = friends.stream().filter(HudState.Friend::online).count();
        String sub = friends.isEmpty() ? "Вместе играть веселее" : "В игре " + on + " из " + friends.size();
        boolean fresh = Anim.now() - noteAt < NOTE_TIME;
        ui.text(fresh ? fit(ui, note, 21, W - 80 - 92) : sub, LEFT + 92, 200, Font.TEXT, 21, fresh ? AMBER : SOFT, 0);
        ui.text("Esc — назад", X + W - 40, 160, Font.TEXT, 19, SOFT, 1);
    }

    /** Слева: сначала заявки, потом друзья. */
    private void people(Ui ui) {
        List<String> requests = HudState.friendRequests;
        List<HudState.Friend> friends = HudState.friends;
        ui.text(requests.isEmpty() ? "Твои друзья" : "Заявки и друзья", LEFT, 248, Font.DISPLAY, 21, CREAM, 0);
        if (requests.isEmpty() && friends.isEmpty()) {
            ui.panel(LEFT, LIST_Y, LEFT_W, LEFT_H, 20, DARK, EDGE, 1.5f);
            ui.image(Ui.pix("friends"), LEFT + LEFT_W / 2 - 60, LIST_Y + 140, 120, 120, 0xFFFFFFFF);
            ui.text("Пока тут пусто", LEFT + LEFT_W / 2, LIST_Y + 300, Font.DISPLAY, 26, CREAM, 0.5f);
            ui.text("Впиши ник справа или выбери игрока из списка", LEFT + LEFT_W / 2, LIST_Y + 342, Font.TEXT, 21, SOFT, 0.5f);
            return;
        }
        leftMax = Math.max(0, (requests.size() + friends.size()) * (ROW + ROW_GAP) - ROW_GAP - LEFT_H);
        leftScroll = clamp(leftScroll, leftMax);
        float y = LIST_Y - spring("left", leftScroll);
        clip(ui, LEFT, LIST_Y, LEFT_W, LEFT_H);
        for (String name : requests) {
            if (visible(y, LIST_Y, LEFT_H)) requestRow(ui, name, y);
            y += ROW + ROW_GAP;
        }
        for (HudState.Friend f : friends) {
            if (visible(y, LIST_Y, LEFT_H)) friendRow(ui, f, y);
            y += ROW + ROW_GAP;
        }
        ui.ctx.disableScissor();
        bar(ui, LEFT + LEFT_W + 6, LIST_Y, LEFT_H, leftScroll, leftMax);
    }

    private void requestRow(Ui ui, String name, float y) {
        ui.panel(LEFT, y, LEFT_W, ROW, 18, 0xFF3A2A34, Colors.alpha(AMBER, 0.7f), 1.5f);
        head(ui, name, LEFT + 14, y + 14, true);
        ui.text(name, LEFT + 80, y + 27, Font.TEXT, 24, CREAM, 0);
        ui.text("Зовёт тебя в друзья", LEFT + 80, y + 53, Font.TEXT, 18, AMBER, 0);
        button(ui, "Нет", LEFT + LEFT_W - 14 - 90, y + 14, 90, 48, CARD, LIST_Y, LEFT_H, () -> send("friend_deny", name));
        button(ui, "Принять", LEFT + LEFT_W - 14 - 90 - 10 - 136, y + 14, 136, 48, GREEN, LIST_Y, LEFT_H, () -> send("friend_accept", name));
    }

    private void friendRow(Ui ui, HudState.Friend f, float y) {
        ui.panel(LEFT, y, LEFT_W, ROW, 18, f.online() ? CARD : DARK, EDGE, 1.5f);
        head(ui, f.name(), LEFT + 14, y + 14, f.online());
        ui.circle(LEFT + 60, y + 60, 9, f.online() ? CARD : DARK);
        ui.circle(LEFT + 60, y + 60, 6, f.online() ? Colors.RIND : 0xFF6D5F80);
        ui.text(f.name(), LEFT + 80, y + 27, Font.TEXT, 24, f.online() ? CREAM : SOFT, 0);
        boolean ranked = f.online() && f.rank() != null && !f.rank().isEmpty();
        ui.text(f.online() ? ranked ? f.rank() : "В игре" : "Не в игре", LEFT + 80, y + 53, Font.TEXT, 18,
                ranked ? f.rankColor() : f.online() ? Colors.RIND : 0xFF8A7A9C, 0);
        boolean ask = f.name().equals(sure) && Anim.now() - sureAt < SURE_TIME;
        button(ui, ask ? "Точно?" : "Убрать", LEFT + LEFT_W - 14 - 116, y + 14, 116, 48, ask ? RED : DARK, LIST_Y, LEFT_H, () -> remove(f.name()));
        if (f.online()) {
            button(ui, "Написать", LEFT + LEFT_W - 14 - 116 - 10 - 142, y + 14, 142, 48, DARK, LIST_Y, LEFT_H,
                    () -> client.setScreen(new ChatScreen("/msg " + f.name() + " ", false)));
        }
    }

    private void invitePanel(Ui ui) {
        ui.text("Позвать в друзья", RIGHT, 248, Font.DISPLAY, 21, CREAM, 0);
        float w = RIGHT_W - 150;
        ui.panel(RIGHT, LIST_Y, w, INVITE_H, 18, DARK, nick.isEmpty() ? EDGE : Colors.RIND, 2);
        float ty = LIST_Y + INVITE_H / 2;
        ui.text(nick.isEmpty() ? "Ник игрока" : nick, RIGHT + 22, ty, Font.TEXT, 24, nick.isEmpty() ? 0xFF8A7A9C : CREAM, 0);
        if ((long) (Anim.now() * 2) % 2 == 0) {
            ui.rect(RIGHT + 20 + (nick.isEmpty() ? -4 : ui.measure(nick, Font.TEXT, 24) + 3), ty - 14, 2.5f, 28, CREAM);
        }
        button(ui, "Позвать", RIGHT + w + 12, LIST_Y, 138, INVITE_H, nick.isEmpty() ? CARD : GREEN, LIST_Y, INVITE_H, this::invite);
    }

    /** Справа: кто сейчас на сервере и ещё не в друзьях. */
    private void online(Ui ui) {
        ui.text("Сейчас на сервере", RIGHT, 384, Font.DISPLAY, 21, CREAM, 0);
        String me = client.player == null ? "" : client.player.getGameProfile().name();
        List<String> names = client.getNetworkHandler() == null ? List.of() : client.getNetworkHandler().getPlayerList().stream()
                .map(e -> e.getProfile().name())
                .filter(n -> !n.equals(me) && HudState.player(n) != null && !HudState.player(n).friend())
                .filter(n -> !HudState.friendRequests.contains(n)) // эти уже слева, в заявках
                .filter(n -> nick.isEmpty() || n.toLowerCase(Locale.ROOT).contains(nick.toLowerCase(Locale.ROOT)))
                .sorted(Comparator.comparing(n -> n.toLowerCase(Locale.ROOT))).toList();
        if (names.isEmpty()) {
            ui.panel(RIGHT, ONLINE_Y, RIGHT_W, 96, 18, DARK, EDGE, 1.5f);
            ui.text(nick.isEmpty() ? "Больше никого нет, но можно" : "Такого ника в игре нет, но заявку", RIGHT + RIGHT_W / 2, ONLINE_Y + 36, Font.TEXT, 20, SOFT, 0.5f);
            ui.text(nick.isEmpty() ? "позвать друга по нику" : "можно отправить и заранее", RIGHT + RIGHT_W / 2, ONLINE_Y + 62, Font.TEXT, 20, SOFT, 0.5f);
            onlineMax = 0;
            return;
        }
        onlineMax = Math.max(0, names.size() * (ROW + ROW_GAP) - ROW_GAP - ONLINE_H);
        onlineScroll = clamp(onlineScroll, onlineMax);
        float y = ONLINE_Y - spring("online", onlineScroll);
        clip(ui, RIGHT, ONLINE_Y, RIGHT_W, ONLINE_H);
        for (String name : names) {
            if (visible(y, ONLINE_Y, ONLINE_H)) {
                HudState.PlayerInfo info = HudState.player(name);
                ui.panel(RIGHT, y, RIGHT_W, ROW, 18, CARD, EDGE, 1.5f);
                head(ui, name, RIGHT + 14, y + 14, true);
                ui.text(name, RIGHT + 80, y + 27, Font.TEXT, 24, CREAM, 0);
                if (info.rank() != null) ui.text(info.rank(), RIGHT + 80, y + 53, Font.TEXT, 18, info.rankColor(), 0);
                if (info.requested()) {
                    ui.text("Ждём ответа", RIGHT + RIGHT_W - 20, y + ROW / 2, Font.TEXT, 19, AMBER, 1);
                } else {
                    button(ui, "Позвать", RIGHT + RIGHT_W - 14 - 130, y + 14, 130, 48, GREEN, ONLINE_Y, ONLINE_H, () -> send("friend_add", name));
                }
            }
            y += ROW + ROW_GAP;
        }
        ui.ctx.disableScissor();
        bar(ui, RIGHT + RIGHT_W + 6, ONLINE_Y, ONLINE_H, onlineScroll, onlineMax);
    }

    /** Внизу: броня друзей кожаная или своя, и каким цветом её красить. */
    private void armor(Ui ui) {
        boolean on = ClientConfig.get().friendArmor;
        DyeColor color = FriendArmor.color();
        float w = W - 80;
        boolean hot = inside(LEFT, ARMOR_Y, w, ARMOR_H);
        ui.panel(LEFT, ARMOR_Y, w, ARMOR_H, 20, hot ? 0xFF33254B : CARD, on ? Colors.lerp(0xFF000000 | color.getEntityColor(), 0xFFFFFFFF, 0.15f) : EDGE, 2);
        ui.item(on ? FriendArmor.leather(false) : new ItemStack(Items.IRON_CHESTPLATE), LEFT + 26, ARMOR_Y + 18, 56);
        ui.text("Друзья в кожаной броне", LEFT + 108, ARMOR_Y + 34, Font.TEXT, 25, CREAM, 0);
        ui.text("Броня друзей видна тебе кожаной, цвет выбери справа", LEFT + 108, ARMOR_Y + 63, Font.TEXT, 19, SOFT, 0);
        float p = spring("armor", on ? 1 : 0), sx = LEFT + w - 26 - 76, sy = ARMOR_Y + ARMOR_H / 2;
        ui.round(sx, sy - 20, 76, 40, 20, Colors.lerp(0xFF4B3A68, Colors.RIND_DEEP, p));
        ui.circle(sx + 20 + 36 * p, sy, 15, CREAM);
        hits.add(new Hit(LEFT, ARMOR_Y, w, ARMOR_H, () -> {
            ClientConfig.get().friendArmor = !on;
            ClientConfig.save();
        }));
        // выбор цвета заодно включает подмену: иначе непонятно, почему ничего не поменялось
        DyeColor[] dyes = DyeColor.values();
        for (int i = 0; i < dyes.length; i++) {
            DyeColor dye = dyes[i];
            float cx = DYE_X + i % 8 * DYE_STEP, cy = sy + (i / 8 == 0 ? -19 : 19);
            boolean picked = on && dye == color, over = inside(cx - 19, cy - 19, DYE_STEP, DYE_STEP);
            if (picked || over) ui.circle(cx, cy, 17, picked ? CREAM : 0x80FFF1E2);
            ui.circle(cx, cy, 14, CARD);
            ui.circle(cx, cy, picked ? 12.5f : 13.5f, Colors.alpha(0xFF000000 | dye.getEntityColor(), on || over ? 1 : 0.45f));
            hits.add(new Hit(cx - 19, cy - 19, DYE_STEP, DYE_STEP, () -> {
                ClientConfig.get().friendArmor = true;
                ClientConfig.get().friendArmorColor = dye.getId();
                ClientConfig.save();
            }));
        }
    }

    // ------------------------------------------------------------------ детали

    /** Голова игрока; у тех, кого нет в игре, скина под рукой нет — рисуем первую букву ника. */
    private void head(Ui ui, String name, float x, float y, boolean online) {
        PlayerListEntry e = online && client.getNetworkHandler() != null ? client.getNetworkHandler().getPlayerListEntry(name) : null;
        ui.round(x - 2, y - 2, 52, 52, 8, 0x66000000);
        if (e != null) {
            PlayerSkinDrawer.draw(ui.ctx, e.getSkinTextures(), Math.round(x), Math.round(y), 48, 0xFFFFFFFF);
        } else {
            ui.round(x, y, 48, 48, 8, EDGE);
            ui.text(name.substring(0, 1).toUpperCase(Locale.ROOT), x + 24, y + 24, Font.DISPLAY, 22, SOFT, 0.5f);
        }
    }

    /** Кнопка в списке: нажимается только её видимая часть (от top на h вниз). */
    private void button(Ui ui, String label, float x, float y, float w, float bh, int color, float top, float h, Runnable action) {
        float vy = Math.max(y, top), vh = Math.min(y + bh, top + h) - vy;
        boolean hot = vh > 0 && inside(x, vy, w, vh);
        ui.panel(x, y, w, bh, 14, hot ? Colors.lerp(color, 0xFFFFFFFF, 0.14f) : color, color == DARK || color == CARD ? EDGE : Colors.lerp(color, 0xFFFFFFFF, 0.25f), 1.5f);
        ui.text(label, x + w / 2, y + bh / 2, Font.TEXT, 21, CREAM, 0.5f);
        if (vh > 0) hits.add(new Hit(x, vy, w, vh, action));
    }

    private static void clip(Ui ui, float x, float y, float w, float h) {
        ui.ctx.enableScissor(Math.round(x - 2), Math.round(y), Math.round(x + w + 2), Math.round(y + h));
    }

    private static void bar(Ui ui, float x, float y, float h, float scroll, float max) {
        if (max <= 0) return;
        float bh = h * h / (h + max);
        ui.round(x, y, 5, h, 2.5f, 0x30FFFFFF);
        ui.round(x, y + (h - bh) * scroll / max, 5, bh, 2.5f, SOFT);
    }

    private static String fit(Ui ui, String s, float size, float w) {
        if (ui.measure(s, Font.TEXT, size) <= w) return s;
        while (!s.isEmpty() && ui.measure(s + "…", Font.TEXT, size) > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static boolean visible(float y, float top, float h) {
        return y + ROW > top && y < top + h;
    }

    private static float clamp(float v, float max) {
        return Math.max(0, Math.min(max, v));
    }

    private float spring(String id, float target) {
        Anim.Spring s = springs.computeIfAbsent(id, k -> new Anim.Spring(target, 300, 28));
        if (!animated()) {
            s.snap(target);
            return s.value;
        }
        return s.update(target);
    }

    private boolean inside(float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ------------------------------------------------------------------ ввод

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (inside(h.x, h.y, h.w, h.h)) {
                    client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    h.action.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double dx, double dy) {
        float by = (float) dy * -90;
        if (mx < RIGHT) leftScroll = clamp(leftScroll + by, leftMax);
        else onlineScroll = clamp(onlineScroll + by, onlineMax);
        return true;
    }

    @Override
    public boolean charTyped(CharInput input) {
        type(input.asString());
        return true;
    }

    /** В нике бывают только латиница, цифры и подчёркивание, не больше 16 знаков. */
    private void type(String s) {
        String t = nick + s.replaceAll("[^A-Za-z0-9_]", "");
        nick = t.substring(0, Math.min(16, t.length()));
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        switch (input.key()) {
            case GLFW.GLFW_KEY_ESCAPE -> close();
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> invite();
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (!nick.isEmpty()) nick = nick.substring(0, nick.length() - 1);
            }
            default -> {
                if (!input.isPaste()) return super.keyPressed(input);
                type(client.keyboard.getClipboard());
            }
        }
        return true;
    }
}
