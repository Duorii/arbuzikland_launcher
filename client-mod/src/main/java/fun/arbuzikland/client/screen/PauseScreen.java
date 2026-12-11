package fun.arbuzikland.client.screen;

import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.HudState;
import fun.arbuzikland.client.data.ServerState;
import fun.arbuzikland.client.data.SessionStats;
import fun.arbuzikland.client.hud.HudEditorScreen;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Theme;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.cursor.StandardCursors;
import net.minecraft.client.gui.screen.ConfirmLinkScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.advancement.AdvancementsScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.option.VideoOptionsScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Арбузное меню паузы (вариант 3, по примеру Виталия).
 *
 * Слева — пиксельный логотип, «Продолжить» и список пунктов; по центру — герой на травяном островке,
 * следит за курсором, броня колонкой справа от него; справа — онлайн, сезон, профиль, «Быстрый доступ»
 * и карточка сезона. На фоне плавают арбузные блоки, светлячки и семечки. Три цветовые темы (кружки внизу слева).
 *
 * Всё рисуется в макете 1920×1080 (см. {@link Ui}). Наследуемся от GameMenuScreen, чтобы игра и моды
 * считали это обычным меню паузы.
 */
public class PauseScreen extends GameMenuScreen {
    // ----------------------------------------------------------------- раскладка (дизайн-пиксели)
    private static final float LX = 90, LW = 520;                     // левая колонка
    private static final float LOGO_Y = 60;
    private static final float CONT_Y = 352, CONT_H = 100;
    private static final float MENU_Y = 476, ITEM_H = 68, ITEM_STEP = 80;
    private static final float BAR_Y = 990, BAR_H = 64;
    private static final float MODEL_X = 1010, FLOOR_Y = 760;
    private static final float SLOT_X = 1262, SLOT_Y = 210, SLOT = 100, SLOT_STEP = 116;
    private static final float RX = 1440, RW = 420;                   // правая колонка
    private static final float TOP_Y = 40, PILL_H = 84;

    // Рисованные иконки (tools/gen_icons.py)
    private static final Identifier I_TROPHY = icon("trophy"), I_CHART = icon("chart"), I_DISPLAY = icon("display"),
            I_GEAR = icon("gear"), I_EXIT = icon("exit"), I_PEOPLE = icon("people"), I_CLOCK = icon("clock"),
            I_HOURGLASS = icon("hourglass"), I_BALLOT = icon("ballot"), I_GLOBE = icon("globe"), I_LAYOUT = icon("layout"),
            I_HELMET = icon("helmet"), I_CHEST = icon("chestplate"), I_LEGS = icon("leggings"), I_BOOTS = icon("boots"),
            I_MELON = icon("melon"), I_BOLT = icon("bolt"), I_HEART = icon("heart"), I_USER = icon("user"),
            I_SCROLL = icon("scroll"), I_LIST = icon("list"), I_SPARKLES = icon("sparkles"),
            I_SWORDS = icon("swords"), I_SKULL = icon("skull"), I_PICK = icon("pickaxe"), I_STEPS = icon("steps");

    private static Identifier icon(String name) {
        return Identifier.of(ArbuzikClient.MOD_ID, "textures/gui/icon/" + name + ".png");
    }

    private static final ItemStack MELON_BLOCK = new ItemStack(Items.MELON);
    private static final ItemStack GRASS = new ItemStack(Items.GRASS_BLOCK);
    private static final ItemStack DIRT = new ItemStack(Items.DIRT);
    private static final ItemStack LANTERN = new ItemStack(Items.LANTERN);
    private static final ItemStack POPPY = new ItemStack(Items.POPPY);
    private static final ItemStack DANDELION = new ItemStack(Items.DANDELION);
    private static final ItemStack ICON_MELON = new ItemStack(Items.MELON_SLICE);

    private static final String[] MENU_IDS = {"options", "video", "adv", "stats", "exit"};
    private static final String[] MENU_LABELS = {"Настройки", "Графика и FPS", "Достижения", "Статистика", "Выход"};
    private static final Identifier[] MENU_ICONS = {Ui.pix("gear"), Ui.pix("monitor"), Ui.pix("trophy"), Ui.pix("chart"), Ui.pix("exit")};
    private static final int[] MENU_COLORS = {0xFFB79BFF, Colors.FROST, Colors.LAMP, 0xFF8FA8FF, Colors.MELON};

    private static final String[] QUICK_IDS = {"q_friends", "q_slices", "q_menu", "q_hud", "q_rules", "q_cabinet", "q_donate", "q_site"};
    private static final String[] QUICK_LABELS = {"Друзья", "Ломтики", "Меню сервера", "Hud", "Правила", "Кабинет", "Донат", "Сайт"};
    private static final Identifier[] QUICK_ICONS = {Ui.pix("friends"), Ui.pix("slice"), Ui.pix("menu"), Ui.pix("hud"),
            Ui.pix("book"), Ui.pix("person"), Ui.pix("heart"), Ui.pix("globe")};
    private static final int[] QUICK_COLORS = {Colors.RIND, Colors.MELON, 0xFFFFB347, Colors.LAMP, 0xFFB79BFF, 0xFF8FA8FF, 0xFFFF7FB0, 0xFF5FD0C8};

    private static final String[] EXIT_IDS = {"ex_reconnect", "ex_stay", "ex_quit"};

    // ----------------------------------------------------------------- состояние
    private double openedAt = -1;
    private double closingAt = -1;
    private Runnable afterClose;
    private boolean exitOpen;
    private final Anim.Spring exitSpring = new Anim.Spring(0, 320, 28);

    private record Hit(String id, float x1, float y1, float x2, float y2, int layer, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Anim.Spring> hover = new HashMap<>();
    private final Map<String, Anim.Spring> press = new HashMap<>();
    private String hovered;
    private String pressedId;
    private String focused;
    private Runnable slotTip;
    private final Anim.Counter cKills = new Anim.Counter(0.9), cDeaths = new Anim.Counter(0.9), cMined = new Anim.Counter(0.9), cDist = new Anim.Counter(0.9);
    private final Anim.Spring animToggle = new Anim.Spring(ClientConfig.get().animations ? 1 : 0, 300, 24);
    /** Панель «Эффекты» над нижней плашкой. */
    private boolean fxOpen;
    private float[] fxAnchor = {0, 0};
    private final Anim.Spring fxSpring = new Anim.Spring(0, 260, 22);
    private final java.util.Map<String, Anim.Spring> fxToggles = new java.util.HashMap<>();

    // герой следит за курсором
    private final Anim.Spring lookYawSpring = new Anim.Spring(0, 70, 14), lookHeadSpring = new Anim.Spring(0, 90, 15), lookPitchSpring = new Anim.Spring(0, 90, 15);
    private float[] modelRectGui = new float[4];

    // тема (с плавным переходом) и параллакс фона
    private Theme theme = Theme.current();
    private Theme themeFrom = theme;
    private double themeChangedAt = -10;
    private final Anim.Spring parSpringX = new Anim.Spring(0, 40, 14), parSpringY = new Anim.Spring(0, 40, 14);

    private int mouseX, mouseY;

    public PauseScreen() {
        super(true);
    }

    private static boolean animated() {
        return ClientConfig.get().animations;
    }

    @Override
    protected void init() {
        if (openedAt < 0) {
            openedAt = animated() ? Anim.now() : Anim.now() - 10;
            SessionStats.request();
            ServerState.refreshAsync();
            if (animated()) client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_TOAST_IN, 1.35F, 0.45F));
        }
    }

    @Override
    public void tick() {
        // ванильный GameMenuScreen показывает «сейчас играет» — нам не нужно
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }

    // ================================================================= ввод

    @Override
    public boolean keyPressed(KeyInput input) {
        int k = input.key();
        if (k == GLFW.GLFW_KEY_ESCAPE) {
            if (exitOpen) setExit(false);
            else resume();
            return true;
        }
        if (k == GLFW.GLFW_KEY_DOWN || k == GLFW.GLFW_KEY_UP || k == GLFW.GLFW_KEY_TAB) {
            moveFocus(k == GLFW.GLFW_KEY_UP || (k == GLFW.GLFW_KEY_TAB && input.hasShift()) ? -1 : 1);
            return true;
        }
        if ((k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER || k == GLFW.GLFW_KEY_SPACE) && focused != null) {
            int layer = exitOpen ? 1 : fxOpen ? 2 : 0;
            for (Hit h : hits) {
                if (h.id.equals(focused) && h.layer == layer && h.action != null) {
                    click();
                    h.action.run();
                    return true;
                }
            }
        }
        return super.keyPressed(input);
    }

    private void moveFocus(int dir) {
        String[] order = exitOpen ? EXIT_IDS : new String[]{"continue", "options", "video", "adv", "stats", "exit",
                "fx", "q_friends", "q_slices", "q_menu", "q_hud", "q_rules", "q_cabinet", "q_donate", "q_site"};
        int i = -1;
        for (int j = 0; j < order.length; j++) if (order[j].equals(focused)) i = j;
        i = i < 0 ? (dir > 0 ? 0 : order.length - 1) : Math.floorMod(i + dir, order.length);
        focused = order[i];
        client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK.value(), 1.6F, 0.25F));
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (Math.abs(x - mouseX) + Math.abs(y - mouseY) > 2) focused = null;
        super.mouseMoved(x, y);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (closingAt >= 0) return true;
        Hit h = hitAt(click.x(), click.y());
        if (click.button() == 0) {
            if (h != null) {
                pressedId = h.id;
                return true;
            }
            if (exitOpen) {
                setExit(false);
                return true;
            }
            if (fxOpen) {
                fxOpen = false;
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (pressedId != null) {
            Hit h = hitAt(click.x(), click.y());
            String id = pressedId;
            pressedId = null;
            if (h != null && h.id.equals(id) && h.action != null) {
                click();
                h.action.run();
            }
            return true;
        }
        return super.mouseReleased(click);
    }

    private void click() {
        client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private Hit hitAt(double x, double y) {
        int layer = exitOpen ? 1 : fxOpen ? 2 : 0;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.layer == layer && x >= h.x1 && x < h.x2 && y >= h.y1 && y < h.y2) return h;
        }
        return null;
    }

    // ================================================================= действия

    private void resume() {
        closeThen(() -> client.setScreen(null));
    }

    private void closeThen(Runnable r) {
        if (closingAt >= 0) return;
        if (!animated()) {
            r.run();
            return;
        }
        closingAt = Anim.now();
        afterClose = r;
    }

    private void open(Screen s) {
        client.setScreen(s);
    }

    /** Команда на сервер: меню закрывается, ответ сервера виден в чате. */
    private void command(String cmd) {
        closeThen(() -> {
            client.setScreen(null);
            if (client.player != null) client.player.networkHandler.sendChatCommand(cmd);
        });
    }

    private void link(String path) {
        ConfirmLinkScreen.open(this, ArbuzikClient.SITE + path, true);
    }

    /** Открыть диалог выхода (используется и тестом скриншотов). */
    public void showExitDialog() {
        setExit(true);
    }

    private void setExit(boolean open) {
        exitOpen = open;
        if (focused != null) focused = open ? EXIT_IDS[0] : "exit";
        if (!animated()) exitSpring.snap(open ? 1 : 0);
    }

    private Runnable action(String id) {
        return switch (id) {
            case "options" -> () -> open(new OptionsScreen(this, client.options));
            case "video" -> () -> open(new VideoOptionsScreen(this, client, client.options));
            case "adv" -> () -> open(new AdvancementsScreen(client.player.networkHandler.getAdvancementHandler(), this));
            case "stats" -> () -> open(new ArbuzStatsScreen(this));
            case "exit" -> () -> setExit(true);
            case "q_friends" -> () -> command("friends");
            case "q_slices" -> () -> command("slices");
            case "q_menu" -> () -> command("menu");
            case "q_hud" -> () -> open(new HudEditorScreen(this));
            case "q_rules" -> () -> link("/rules.html");
            case "q_cabinet" -> () -> link("/cabinet.html");
            case "q_donate" -> () -> link("/donate.html");
            case "q_site" -> () -> link("");
            default -> null;
        };
    }

    // ================================================================= тема

    private float themeMix() {
        return animated() ? Anim.ease(Anim.progress(themeChangedAt, 0, 0.6)) : 1f;
    }

    private int acc() {
        return Colors.lerp(themeFrom.accent, theme.accent, themeMix());
    }

    private int acc2() {
        return Colors.lerp(themeFrom.accent2, theme.accent2, themeMix());
    }

    private int tint() {
        return Colors.lerp(themeFrom.tint, theme.tint, themeMix());
    }

    private int soft() {
        return Colors.lerp(themeFrom.soft, theme.soft, themeMix());
    }

    private void setTheme(Theme t) {
        if (t == theme) return;
        themeFrom = theme;
        theme = t;
        themeChangedAt = Anim.now();
        Theme.set(t);
        if (animated()) client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.4F, 0.8F));
    }

    private void glass(Ui ui, float x, float y, float w, float h, float r, float edge) {
        ui.glass(x, y, w, h, r, tint(), acc(), Colors.RIND, edge);
    }

    // ================================================================= рисование

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        this.applyBlur(context);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        Ui ui = new Ui(context, client);
        hits.clear();

        float close = closingAt < 0 ? 0 : Anim.ease(Anim.progress(closingAt, 0, 0.2));
        float open = Anim.progress(openedAt, 0, 0.45);
        float base = 1 - close;

        ui.begin();
        drawBackdrop(ui, Anim.ease(open) * base);

        ui.push();
        if (close > 0) ui.scaleAt(1 - 0.03f * close, 960, 540);
        drawLeft(ui, base);
        drawBottomBar(ui, base);
        drawCenter(ui, base);
        drawRight(ui, base);
        ui.pop();

        // ближние хлопья — поверх всего, крупные и полупрозрачные
        if (animated() && ClientConfig.get().fxSnow) {
            ui.ctx.createNewRootLayer();
            ui.setAlpha(0.42f * Anim.ease(open) * base);
            float fpx = parSpringX.value, fpy = parSpringY.value;
            drawSnow(ui, ui.fullX, ui.fullY, ui.fullW, ui.fullH, t(), fpx, fpy, 16, 1.25f, 1.6f);
            ui.setAlpha(1);
        }

        if (slotTip != null && !exitOpen) {
            ui.ctx.createNewRootLayer();
            slotTip.run();
        }
        slotTip = null;
        drawFxPanel(ui, base);
        drawExitDialog(ui, base);
        ui.end();

        Hit h = hitAt(mouseX, mouseY);
        hovered = h == null ? null : h.id;
        if (h != null && h.action != null) context.setCursor(StandardCursors.POINTING_HAND);

        if (closingAt >= 0 && Anim.now() - closingAt > 0.2) {
            Runnable r = afterClose;
            afterClose = null;
            closingAt = -1;
            if (r != null) r.run();
        }
    }

    private void hit(Ui ui, String id, float x, float y, float w, float h, int layer, Runnable action) {
        Vector2f a = ui.m().transformPosition(new Vector2f(x, y));
        Vector2f b = ui.m().transformPosition(new Vector2f(x + w, y + h));
        hits.add(new Hit(id, Math.min(a.x, b.x), Math.min(a.y, b.y), Math.max(a.x, b.x), Math.max(a.y, b.y), layer, action));
    }

    private float hov(String id) {
        boolean on = (id.equals(hovered) || id.equals(focused)) && closingAt < 0;
        Anim.Spring s = hover.computeIfAbsent(id, k -> new Anim.Spring(0));
        if (!animated()) {
            s.snap(on ? 1 : 0);
            return s.value;
        }
        return s.update(on ? 1 : 0);
    }

    private float prs(String id) {
        boolean on = id.equals(pressedId) && id.equals(hovered);
        Anim.Spring s = press.computeIfAbsent(id, k -> new Anim.Spring(0, 600, 30));
        if (!animated()) {
            s.snap(on ? 1 : 0);
            return s.value;
        }
        return s.update(on ? 1 : 0);
    }

    private float enter(double delay, double dur) {
        return Anim.ease(Anim.progress(openedAt, delay, dur));
    }

    private double t() {
        return animated() ? Anim.now() - openedAt : 0;
    }

    // ----------------------------------------------------------------- фон

    private void drawBackdrop(Ui ui, float a) {
        ui.setAlpha(a);
        float x = ui.fullX, y = ui.fullY, w = ui.fullW, h = ui.fullH;
        ui.gradientV(x, y, w, h, 0x8017121F, 0xD917121F);
        double t = t();
        boolean par = animated() && ClientConfig.get().fxParallax;
        float px = par ? parSpringX.update(MathHelper.clamp((ui.mx(mouseX) - 960) / 960f, -1, 1)) : parSpringX.update(0);
        float py = par ? parSpringY.update(MathHelper.clamp((ui.my(mouseY) - 540) / 540f, -1, 1)) : parSpringY.update(0);
        float breathe = (float) (0.5 + 0.5 * Math.sin(t * 0.8));
        // закатное небо: тёплый свет снизу, цвет темы сверху, мягкие лучи от центра
        ui.glow(1010 - px * 20, 980 - py * 10, 900, 420, Colors.alpha(acc2(), 0.16f + 0.05f * breathe));
        ui.glow(1500 - px * 30, 0 - py * 20, 800, 460, Colors.alpha(acc(), 0.16f + 0.05f * (1 - breathe)));
        ui.glow(300 - px * 30, 120 - py * 20, 520, 360, Colors.alpha(Colors.DUSK, 0.40f));
        if (animated()) {
            for (int i = 0; i < 5; i++) {
                float ang = (float) (-1.2 + i * 0.45 + Math.sin(t * 0.15 + i) * 0.06);
                ui.push();
                ui.translate(1010 - px * 12, 260 - py * 8);
                ui.m().rotate(ang);
                ui.glow(0, 520, 46, 560, Colors.alpha(acc(), 0.035f + 0.02f * (float) Math.sin(t * 0.7 + i * 1.3)));
                ui.pop();
            }
        }
        ui.gradientV(x, y, w, 180, 0x66080510, 0x00080510);
        ui.gradientV(x, y + h - 220, w, 220, 0x00080510, 0x99080510);
        if (animated()) {
            ClientConfig cf = ClientConfig.get();
            if (cf.fxMelons) drawFloatingMelons(ui, t, px, py);
            if (cf.fxParticles) drawFireflies(ui, x, y, w, h, t, px, py);
            if (cf.fxSnow) drawSnow(ui, x, y, w, h, t, px, py, 110, 0.4f, 1.0f);
        }
        ui.setAlpha(1);
    }

    /** Арбузные блоки медленно плавают и крутятся, как в примере. */
    private void drawFloatingMelons(Ui ui, double t, float px, float py) {
        float[][] spots = {{60, 560, 64}, {700, 120, 42}, {1340, 900, 48}, {700, 960, 36}, {1880, 520, 56}, {1300, 70, 30}};
        for (int i = 0; i < spots.length; i++) {
            float[] s = spots[i];
            float depth = s[2] / 64f;
            float bx = s[0] - px * 40 * depth, by = s[1] + (float) Math.sin(t * 0.9 + i * 1.7) * 14 - py * 26 * depth;
            float rot = (float) Math.sin(t * 0.5 + i) * 0.35f;
            ui.glow(bx, by, s[2] * 1.1f, s[2] * 1.1f, Colors.alpha(Colors.MELON, 0.10f));
            ui.push();
            ui.translate(bx, by);
            ui.m().rotate(rot);
            ui.item(MELON_BLOCK, -s[2] / 2, -s[2] / 2, s[2]);
            ui.pop();
        }
    }

    // ----------------------------------------------------------------- панель «Эффекты»

    private static final String[][] FX = {
            {"fx_anim", "Анимации интерфейса", "плавные переходы и пружинки"},
            {"fx_snow", "Снегопад", "снег в меню паузы"},
            {"fx_particles", "Частицы", "светлячки, семечки, искорки"},
            {"fx_melons", "Летающие арбузы", "арбузы плавают на фоне"},
            {"fx_parallax", "Параллакс", "фон чуть следует за мышкой"},
            {"fx_tabsnow", "Снег в TAB", "снежинки в списке игроков"},
    };

    /** Для скриншот-тестов: открыть панель «Эффекты». */
    public void showFx(boolean open) {
        fxOpen = open;
    }

    private boolean fxGet(String id) {
        ClientConfig c = ClientConfig.get();
        return switch (id) {
            case "fx_anim" -> c.animations;
            case "fx_snow" -> c.fxSnow;
            case "fx_particles" -> c.fxParticles;
            case "fx_melons" -> c.fxMelons;
            case "fx_parallax" -> c.fxParallax;
            default -> c.fxTabSnow;
        };
    }

    private void fxToggle(String id) {
        ClientConfig c = ClientConfig.get();
        switch (id) {
            case "fx_anim" -> c.animations = !c.animations;
            case "fx_snow" -> c.fxSnow = !c.fxSnow;
            case "fx_particles" -> c.fxParticles = !c.fxParticles;
            case "fx_melons" -> c.fxMelons = !c.fxMelons;
            case "fx_parallax" -> c.fxParallax = !c.fxParallax;
            default -> c.fxTabSnow = !c.fxTabSnow;
        }
        ClientConfig.save();
    }

    /** Всплывает над кнопкой «Эффекты»: переключатели с подписями, всё сохраняется сразу. */
    private void drawFxPanel(Ui ui, float base) {
        float p = animated() ? fxSpring.update(fxOpen ? 1 : 0) : (fxOpen ? 1 : 0);
        if (!animated()) fxSpring.snap(fxOpen ? 1 : 0);
        if (p < 0.01f) return;
        ui.ctx.createNewRootLayer();
        float w = 420, rowH = 62, h = 70 + FX.length * rowH;
        float x = fxAnchor[0] - 40, y = fxAnchor[1] - h - 16;
        ui.setAlpha(Math.min(1, p) * base);
        ui.push();
        ui.scaleAt(0.94f + 0.06f * Math.min(1, p), x + 90, y + h);
        ui.translate(0, 12 * (1 - Math.min(1, p)));
        ui.shadow(x, y + 10, w, h, 28, 0x88000000);
        ui.round(x, y, w, h, 24, 0xF2171120);
        ui.glass(x, y, w, h, 24, tint(), acc(), Colors.RIND, 0.7f);
        ui.image(I_SPARKLES, x + 24, y + 22, 28, 28, Colors.LAMP_SOFT);
        ui.text("Эффекты", x + 62, y + 36, Font.DISPLAY, 21, Colors.SNOW, 0);
        ui.hairline(x + 22, y + 62, w - 44, 1.5f, Colors.alpha(acc(), 0.35f));
        for (int i = 0; i < FX.length; i++) {
            String id = FX[i][0];
            float ry = y + 70 + i * rowH;
            float hv = hov(id);
            if (hv > 0.01f) ui.round(x + 12, ry + 4, w - 24, rowH - 8, 14, Colors.alpha(acc(), 0.10f * hv));
            ui.text(FX[i][1], x + 28, ry + 22, Font.TEXT, 18, Colors.SNOW, 0);
            ui.text(FX[i][2], x + 28, ry + 44, Font.TEXT, 13.5f, Colors.MUTED, 0);
            boolean on = fxGet(id);
            Anim.Spring sp = fxToggles.computeIfAbsent(id, k -> new Anim.Spring(on ? 1 : 0, 300, 24));
            float o = animated() ? sp.update(on ? 1 : 0) : (on ? 1 : 0);
            if (!animated()) sp.snap(on ? 1 : 0);
            float swx = x + w - 28 - 56, sww = 56, swh = 30, scy = ry + rowH / 2;
            ui.round(swx, scy - swh / 2, sww, swh, 15, Colors.lerp(0xFF3A3346, Colors.RIND_DEEP, o));
            ui.outline(swx, scy - swh / 2, sww, swh, 15, 1.2f, Colors.alpha(Colors.lerp(0xFFFFFFFF, Colors.RIND, o), 0.25f + 0.35f * o + 0.2f * hv));
            ui.circle(swx + 15 + (sww - 30) * o, scy, 11 + hv, 0xFFFFF6EC);
            hit(ui, id, x + 12, ry + 4, w - 24, rowH - 8, 2, () -> fxToggle(id));
        }
        ui.pop();
        ui.setAlpha(1);
    }

    /**
     * Снегопад: хлопья падают с разной скоростью и глубиной, покачиваются и сдвигаются за мышкой (параллакс).
     * minDepth..maxDepth — диапазон глубины (дальние — мелкие и медленные, ближние — крупные).
     */
    private void drawSnow(Ui ui, float x0, float y0, float w, float h, double t, float px, float py, int count, float minDepth, float maxDepth) {
        for (int i = 0; i < count; i++) {
            float r1 = hash(i * 5 + 900), r2 = hash(i * 5 + 901), r3 = hash(i * 5 + 902);
            float depth = minDepth + (maxDepth - minDepth) * r3;
            float speed = 30 + 70 * depth;
            float total = h + 60;
            float fy = y0 - 30 + (float) ((r1 * total + t * speed) % total) - py * 14 * depth;
            float fx = x0 + r2 * w + (float) Math.sin(t * (0.5 + r1) + i * 1.7) * 18 * depth - px * 26 * depth;
            float size = 2.2f + 4.5f * depth * depth;
            float a = Math.min(1, 0.35f + 0.5f * depth);
            ui.glow(fx, fy, size * 2.6f, size * 2.6f, Colors.alpha(0xFFEAF2FF, 0.12f * a));
            ui.circle(fx, fy, size / 2, Colors.alpha(0xFFF7FAFF, a));
        }
    }

    /** Светлячки бродят по экрану и мерцают; среди них — падающие семечки. */
    private void drawFireflies(Ui ui, float x0, float y0, float w, float h, double t, float px, float py) {
        for (int i = 0; i < 46; i++) {
            float r1 = hash(i * 3 + 1), r2 = hash(i * 3 + 2), r3 = hash(i * 3 + 3);
            float depth = 0.4f + r3 * 0.8f;
            if (i % 5 == 0) {
                float speed = 24 + 20 * r2, size = 11 + 6 * r3;
                float sx = x0 + r1 * w + (float) Math.sin(t * (0.4 + r3 * 0.6) + i) * 22 - px * 24 * depth;
                float sy = y0 - 40 + (float) ((r3 * (h + 80) + t * speed) % (h + 80)) - py * 16 * depth;
                float fade = MathHelper.clamp(Math.min(sy - y0 + 40, y0 + h + 40 - sy) / 160f, 0, 1);
                ui.imageRotated(Ui.SEED, sx, sy, size, (float) (t * (0.6 + r1) + i), Colors.alpha(Colors.SEED, 0.6f * fade));
                continue;
            }
            float fx = x0 + w * ((r1 + (float) Math.sin(t * 0.05 * (1 + r2) + i) * 0.06f + 1) % 1f) - px * 30 * depth;
            float fy = y0 + h * (0.15f + 0.8f * ((r2 + (float) Math.cos(t * 0.07 * (1 + r3) + i * 2) * 0.05f + 1) % 1f)) - py * 20 * depth;
            float tw = (float) (0.5 + 0.5 * Math.sin(t * (1.2 + r3 * 2) + i * 2.3));
            int c = i % 3 == 0 ? acc() : Colors.LAMP_SOFT;
            ui.glow(fx, fy, 16 * depth, 16 * depth, Colors.alpha(c, 0.25f * tw));
            ui.circle(fx, fy, 2.2f * depth, Colors.alpha(c, 0.4f + 0.5f * tw));
        }
    }

    // ----------------------------------------------------------------- пиксельный текст

    /**
     * Текст пиксельным шрифтом Minecraft с тёмной обводкой и «объёмной» тенью снизу.
     * Масштаб подбирается кратно физическим пикселям — буквы остаются чёткими.
     * px — высота «пикселя» шрифта в дизайн-пикселях; top/bottom — цвет верхней и нижней половины букв.
     */
    private float pixelText(Ui ui, String s, float x, float y, float px, int top, int bottom, float align) {
        return ui.pixel(s, x, y, px, top, bottom, align);
    }

    // ----------------------------------------------------------------- левая колонка

    private void drawLeft(Ui ui, float base) {
        float p = enter(0.02, 0.6);
        ui.push();
        ui.translate(-70 * (1 - p), 0);
        ui.setAlpha(p * base);
        double t = t();

        // логотип сервера: арбузный блок в шапке + «Arbuzik Land»; покачивается, по клику — хруст
        float lh = hov("logo"), lp = prs("logo");
        float bob = animated() ? (float) Math.sin(t * 2.1) * 4 : 0;
        float wob = animated() ? (float) Math.sin(t * 1.6) * 0.012f : 0;
        float pop = burstPop();
        float bw = 540, bh = bw / Ui.BRAND_ASPECT;
        float bx = LX - 10, by = LOGO_Y + 40;
        float lcx = bx + bw * 0.17f, lcy = by + bh * 0.6f;
        ui.glow(lcx, lcy, 140, 110, Colors.alpha(acc(), 0.16f + 0.12f * lh));
        ui.glow(bx + bw * 0.62f, by + bh * 0.5f, 220, 90, Colors.alpha(acc(), 0.07f));
        ui.push();
        ui.translate(bx + bw / 2, by + bh / 2 + bob);
        ui.m().rotate(wob + 0.03f * pop * (float) Math.sin(t * 30));
        float sc = 1 + 0.025f * lh - 0.03f * lp + 0.06f * pop;
        ui.m().scale(sc, sc);
        ui.image(Ui.BRAND, -bw / 2, -bh / 2, bw, bh, 0xFFFFFFFF);
        ui.pop();
        hit(ui, "logo", bx, by, bw, bh, 0, this::burst);

        // «Продолжить»
        float pi = enter(0.1, 0.55);
        ui.push();
        ui.translate(-30 * (1 - pi), 0);
        ui.setAlpha(pi * base);
        primaryButton(ui, "continue", LX, CONT_Y, LW, CONT_H, this::resume);
        ui.pop();

        // пункты
        for (int i = 0; i < MENU_IDS.length; i++) {
            float ip = enter(0.14 + 0.045 * i, 0.5);
            ui.push();
            ui.translate(-26 * (1 - ip), 0);
            ui.setAlpha(ip * base);
            float y = MENU_Y + i * ITEM_STEP + (i == MENU_IDS.length - 1 ? 14 : 0);
            menuItem(ui, MENU_IDS[i], LX + 20, y, LW - 40, ITEM_H, MENU_LABELS[i], MENU_ICONS[i], MENU_COLORS[i], i == MENU_IDS.length - 1);
            ui.pop();
        }

        ui.setAlpha(p * base);
        drawBurst(ui, lcx, lcy);
        ui.pop();
        ui.setAlpha(1);
    }

    /** Главная кнопка: объёмная, как блок — светлая грань сверху, тёмная снизу. */
    private void primaryButton(Ui ui, String id, float x, float y, float w, float h, Runnable action) {
        float hv = hov(id), pr = prs(id);
        double t = t();
        float breathe = animated() ? (float) (0.5 + 0.5 * Math.sin(t * 2.4)) : 0.5f;
        float a = ui.alpha();
        ui.push();
        ui.scaleAt(1 + 0.015f * hv, x + w / 2, y + h / 2);
        float sink = 6 * pr;
        ui.shadow(x + 10, y + 18, w - 20, h - 10, 36 + 8 * hv, Colors.alpha(acc(), 0.30f + 0.16f * breathe + 0.18f * hv));
        // «бок» кнопки
        ui.round(x, y + 8, w, h, 22, Colors.lerp(acc(), 0xFF000000, 0.45f));
        ui.roundGradientH(x, y + sink, w, h - 2, 22, Colors.lerp(acc(), 0xFFFFFFFF, 0.1f * hv), Colors.lerp(acc2(), 0xFFFFFFFF, 0.1f * hv));
        ui.roundV(x + 3, y + sink + 3, w - 6, h * 0.45f, 19, 0x38FFFFFF, 0x00FFFFFF);
        ui.outlineV(x, y + sink, w, h - 2, 22, 1.6f, 0x90FFFFFF, 0x10FFFFFF);
        if (animated()) {
            float sweep = (float) ((t % 4.0) / 1.1);
            if (sweep < 1) {
                float sx = x - 120 + (w + 240) * Anim.easeInOut(sweep);
                ui.ctx.enableScissor(Math.round(x), Math.round(y + sink), Math.round(x + w), Math.round(y + sink + h));
                ui.glow(sx, y + sink + h / 2, 70, h * 0.9f, 0x40FFFFFF);
                ui.ctx.disableScissor();
            }
        }
        ui.snowCap(x, y + sink, w, 22);
        // пиксельный треугольник «играть»
        float ix = x + 52 + 4 * hv, iy = y + sink + h / 2;
        ui.push();
        ui.translate(ix, iy);
        float bounce = animated() ? (float) Math.max(0, Math.sin(t * 3)) * 3 : 0;
        ui.translate(bounce, 0);
        for (int r = 0; r < 9; r++) {
            float len = (9 - Math.abs(r - 4) * 2) * 5;
            ui.rect(-16 + 2, -22 + r * 5 + 2, len, 5, 0x55000000);
            ui.rect(-16, -22 + r * 5, len, 5, 0xFFFFFFFF);
        }
        ui.pop();
        pixelText(ui, "Продолжить", x + w / 2 + 30 + 4 * hv, y + sink + h / 2 - 14, 3.5f, 0xFFFFFFFF, 0xFFF4EEF8, 0.5f);
        ui.pop();
        ui.setAlpha(a);
        hit(ui, id, x, y, w, h, 0, action);
    }

    private void menuItem(Ui ui, String id, float x, float y, float w, float h, String label, Identifier icon, int color, boolean danger) {
        float hv = hov(id), pr = prs(id);
        int hi = danger ? Colors.MELON : acc();
        ui.push();
        ui.scaleAt(1 - 0.02f * pr, x + w / 2, y + h / 2);
        ui.translate(8 * hv, 0);
        if (hv > 0.01f) ui.shadow(x + 6, y + 8, w - 12, h - 8, 22, Colors.alpha(hi, 0.25f * hv));
        int top = danger ? Colors.lerp(0xE6301626, 0xF0451A2C, hv) : Colors.alpha(Colors.lerp(tint(), hi, 0.08f + 0.18f * hv), 0.92f);
        int bot = danger ? 0xE6200E18 : Colors.alpha(Colors.lerp(tint(), 0xFF0B0812, 0.45f), 0.94f);
        ui.roundV(x, y, w, h, 18, top, bot);
        ui.outlineV(x, y, w, h, 18, 1.6f, Colors.lerp(danger ? 0x77FF5A6E : Colors.alpha(acc(), 0.45f), Colors.alpha(hi, 0.95f), hv),
                Colors.lerp(Colors.alpha(Colors.RIND, 0.45f), Colors.alpha(Colors.RIND, 0.85f), hv));
        // значок слева: тёмная плитка и цветная пиксельная иконка
        float bx = x + 42, by = y + h / 2;
        ui.glow(bx, by, 34, 34, Colors.alpha(color, 0.18f + 0.25f * hv));
        ui.roundV(bx - 26, by - 26, 52, 52, 14, 0x66000000, 0x33000000);
        float bounce = (float) Math.sin(hv * Math.PI) * -3;
        ui.image(icon, bx - 20, by - 20 + bounce, 40, 40, 0xFFFFFFFF);
        ui.text(label, x + 88, y + h / 2, Font.TEXT, 25, danger ? Colors.lerp(Colors.MELON, 0xFFFF8A98, hv) : Colors.SNOW, 0);
        if (!danger) ui.image(Ui.CHEVRON, x + w - 42 + 4 * hv, y + h / 2 - 11, 22, 22, Colors.lerp(Colors.alpha(Colors.MUTED, 0.3f), hi, hv));
        ui.pop();
        hit(ui, id, x, y, w, h, 0, action(id));
    }

    // ----- пасхалка: фонтан семечек из логотипа

    private record Seed(float x, float y, float vx, float vy, float spin, double born, boolean star) {}

    private final List<Seed> seeds = new ArrayList<>();
    private double lastBurst = -10;
    private int crunches;

    private void burst() {
        double now = Anim.now();
        lastBurst = now;
        crunches++;
        for (int i = 0; i < 24; i++) {
            float ang = (float) (-Math.PI / 2 + (Math.random() - 0.5) * 2.6);
            float sp = 260 + (float) Math.random() * 380;
            seeds.add(new Seed(0, 0, (float) Math.cos(ang) * sp, (float) Math.sin(ang) * sp, (float) (Math.random() * 12 - 6), now, i % 3 == 0));
        }
        client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.ENTITY_GENERIC_EAT.value(), 0.9F + (float) Math.random() * 0.3F, 0.7F));
    }

    private float burstPop() {
        if (!animated()) return 0;
        float k = (float) ((Anim.now() - lastBurst) / 0.35);
        return k < 0 || k > 1 ? 0 : (float) Math.sin(k * Math.PI);
    }

    private void drawBurst(Ui ui, float cx, float cy) {
        double now = Anim.now();
        seeds.removeIf(s -> now - s.born > 1.6);
        for (Seed s : seeds) {
            float tt = (float) (now - s.born);
            float x = cx + s.vx * tt, y = cy + s.vy * tt + 900 * tt * tt;
            float fade = 1 - tt / 1.6f;
            if (s.star) ui.imageRotated(Ui.STAR, x, y, 22, s.spin * tt, Colors.alpha(acc(), fade));
            else ui.imageRotated(Ui.SEED, x, y, 22, s.spin * tt, Colors.alpha(0xFF1E1218, fade));
        }
        float since = (float) (now - lastBurst);
        if (crunches > 0 && since < 1.2f) {
            float a = ui.alpha();
            ui.setAlpha(a * (1 - since / 1.2f));
            ui.text(crunches == 1 ? "хрум!" : "хрум ×" + crunches, cx, cy - 90 - since * 40, Font.DISPLAY, 20, soft(), 0.5f);
            ui.setAlpha(a);
        }
    }

    // ----------------------------------------------------------------- нижняя полоса слева

    /** Пинг, время в игре, переключатель анимаций и кружки тем. */
    private void drawBottomBar(Ui ui, float base) {
        float p = enter(0.3, 0.55);
        ui.push();
        ui.translate(0, 40 * (1 - p));
        ui.setAlpha(p * base);
        float x = LX - 30, y = BAR_Y, w = LW + 60, h = BAR_H;
        glass(ui, x, y, w, h, 22, 0.35f);
        float cy = y + h / 2;

        int ping = ping();
        int pc = ping < 0 ? Colors.DIM : ping < 80 ? Colors.RIND : ping < 180 ? Colors.LAMP : Colors.MELON;
        float pulse = animated() ? (float) ((t() * 0.8) % 1.0) : 0;
        ui.circle(x + 30, cy, 8 + 10 * pulse, Colors.alpha(pc, 0.35f * (1 - pulse)));
        ui.circle(x + 30, cy, 8, pc);
        ui.text(ping < 0 ? "— мс" : ping + " мс", x + 50, cy, Font.TEXT, 20, Colors.SNOW, 0);

        ui.hairlineV(x + 136, y + 14, 1.5f, h - 28, Colors.alpha(acc(), 0.4f));
        ui.image(I_CLOCK, x + 152, cy - 12, 24, 24, Colors.LAMP);
        ui.text(duration(SessionStats.sessionMillis()), x + 184, cy, Font.TEXT, 20, Colors.SNOW, 0);

        // эффекты: кнопка открывает панель переключателей (анимации, снег, частицы…)
        ui.hairlineV(x + 256, y + 14, 1.5f, h - 28, Colors.alpha(acc(), 0.4f));
        String fid = "fx";
        float fh = Math.max(hov(fid), fxOpen ? 1 : 0);
        ui.round(x + 266, cy - 20, 106, 40, 14, Colors.alpha(Colors.lerp(0xFF2A2036, acc(), 0.25f * fh), 0.9f));
        ui.outline(x + 266, cy - 20, 106, 40, 14, 1.2f, Colors.alpha(acc(), 0.2f + 0.6f * fh));
        float spin = animated() ? (float) Math.sin(t() * 2) * 0.15f : 0;
        ui.imageRotated(I_SPARKLES, x + 286, cy, 22, spin, Colors.lerp(Colors.LAMP_SOFT, 0xFFFFFFFF, fh));
        ui.text("Эффекты", x + 300, cy, Font.TEXT, 14, Colors.SNOW, 0);
        hit(ui, fid, x + 266, cy - 20, 106, 40, 0, () -> fxOpen = !fxOpen);
        fxAnchor = new float[]{x + 268, y};

        // темы
        ui.hairlineV(x + 376, y + 14, 1.5f, h - 28, Colors.alpha(acc(), 0.4f));
        ui.text("Тема", x + 392, cy, Font.TEXT, 18, Colors.MUTED, 0);
        Theme[] all = Theme.values();
        for (int i = 0; i < all.length; i++) {
            Theme th = all[i];
            float dcx = x + 460 + i * 34;
            String id = "theme_" + th.id;
            float hv = hov(id);
            boolean sel = th == theme;
            float rr = 9 + 2 * hv;
            if (sel) {
                ui.glow(dcx, cy, 22, 22, Colors.alpha(th.accent, 0.45f));
                ui.ring(dcx, cy, 15, Colors.alpha(th.accent, 0.95f));
            } else if (hv > 0.01f) {
                ui.ring(dcx, cy, 15, Colors.alpha(th.accent, 0.45f * hv));
            }
            ui.circle(dcx, cy, rr, th.accent);
            ui.ctx.enableScissor(Math.round(dcx - rr), Math.round(cy), Math.round(dcx + rr), Math.round(cy + rr));
            ui.circle(dcx, cy, rr, th.accent2);
            ui.ctx.disableScissor();
            hit(ui, id, dcx - 15, cy - 15, 30, 30, 0, () -> setTheme(th));
            if (hv > 0.02f) {
                float a = ui.alpha();
                ui.setAlpha(a * Math.min(1, hv));
                float tw = ui.measure(th.title, Font.TEXT, 16) + 28;
                float tx = dcx - tw / 2, ty = y - 46 - 6 * (1 - hv);
                ui.shadow(tx, ty + 6, tw, 34, 16, 0x99060210);
                ui.round(tx, ty, tw, 34, 12, 0xF5201828);
                ui.outline(tx, ty, tw, 34, 12, 1.2f, Colors.alpha(th.accent, 0.7f));
                ui.text(th.title, tx + tw / 2, ty + 17, Font.TEXT, 16, Colors.SNOW, 0.5f);
                ui.setAlpha(a);
            }
        }
        ui.pop();
        ui.setAlpha(1);
    }

    private int ping() {
        if (client.getNetworkHandler() == null || client.player == null) return -1;
        if (client.isInSingleplayer()) return 0;
        PlayerListEntry e = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
        return e == null ? -1 : e.getLatency();
    }

    // ----------------------------------------------------------------- центр

    private void drawCenter(Ui ui, float base) {
        float pc = Anim.progress(openedAt, 0.08, 0.7);
        float sp = animated() ? Anim.spring(pc) : 1;
        ui.push();
        ui.scaleAt(0.94f + 0.06f * sp, MODEL_X, 600);
        ui.setAlpha(Anim.ease(pc) * base);
        double t = t();

        // свет за героем
        ui.glow(MODEL_X, 470, 260, 380, Colors.alpha(acc(), 0.10f));
        // травяной островок: блоки травы, земля, фонарь, цветы и арбуз
        float isl = animated() ? (float) Math.sin(t * 0.9) * 5 : 0;
        ui.push();
        ui.translate(0, isl - 78);   // верх островка — прямо под ногами героя
        // 2×2 блока травы в изометрии; герой стоит на стыке, под ними — земля
        float B = 170, ix = 0.47f * B, iy = 0.235f * B;
        float ox = MODEL_X - B / 2, oy = FLOOR_Y - 0.5f * B;
        ui.glow(MODEL_X, FLOOR_Y + 150, 260, 70, 0x66000000);
        ui.item(DIRT, ox, oy + 2 * iy + 0.48f * B, B);
        ui.item(DIRT, ox - ix * 0.9f, oy + iy + 0.40f * B, B * 0.9f);
        ui.item(DIRT, ox + ix * 0.9f + 0.1f * B, oy + iy + 0.42f * B, B * 0.9f);
        ui.item(GRASS, ox, oy, B);                  // дальний
        ui.item(GRASS, ox - ix, oy + iy, B);        // левый
        ui.item(MELON_BLOCK, ox + ix + 0.2f * B, oy + iy - 0.32f * B, B * 0.5f);
        ui.item(GRASS, ox + ix, oy + iy, B);        // правый
        ui.item(GRASS, ox, oy + 2 * iy, B);         // ближний
        // снег на травке
        float[][] patches = {{ox + 0.18f * B, oy + 0.12f * B, 0.42f}, {ox - ix + 0.52f * B, oy + iy + 0.16f * B, 0.36f},
                {ox + ix + 0.30f * B, oy + iy + 0.20f * B, 0.40f}, {ox + 0.42f * B, oy + 2 * iy + 0.10f * B, 0.46f},
                {ox + 0.16f * B, oy + 2 * iy + 0.24f * B, 0.3f}};
        for (float[] pt : patches) ui.image(Ui.SNOWPATCH, pt[0] + pt[2] * B * 0.15f, pt[1] + 4, pt[2] * B * 0.7f, pt[2] * B * 0.3f, 0xE6FFFFFF);
        ui.item(POPPY, ox - ix + 0.3f * B, oy + iy - 0.12f * B, 46);
        ui.item(DANDELION, ox - ix + 0.52f * B, oy + iy - 0.02f * B, 40);
        // фонарь на столбике покачивается
        float sway = animated() ? (float) Math.sin(t * 1.3) * 0.06f : 0;
        ui.push();
        ui.translate(MODEL_X - 150, FLOOR_Y - 40);
        ui.m().rotate(sway);
        ui.glow(0, 20, 70, 70, Colors.alpha(Colors.LAMP, 0.35f + 0.08f * (float) Math.sin(t * 3.1)));
        ui.item(LANTERN, -28, -10, 56);
        ui.pop();
        ui.pop();

        // искорки поднимаются с островка
        if (animated() && ClientConfig.get().fxParticles) {
            for (int i = 0; i < 10; i++) {
                float r1 = hash(i * 7 + 100), r2 = hash(i * 7 + 101);
                float ph = (float) ((t * (0.25 + 0.2 * r2) + r1) % 1.0);
                float sx = MODEL_X + (r1 - 0.5f) * 300, sy = FLOOR_Y - 10 - ph * 320;
                float a = (float) Math.sin(ph * Math.PI);
                ui.image(Ui.STAR, sx - 6, sy - 6, 12, 12, Colors.alpha(i % 2 == 0 ? acc() : Colors.LAMP_SOFT, 0.55f * a));
            }
        }

        // броня — колонкой справа от героя
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        String[] names = {"Шлем", "Нагрудник", "Поножи", "Ботинки"};
        Identifier[] sil = {I_HELMET, I_CHEST, I_LEGS, I_BOOTS};
        for (int i = 0; i < 4; i++) {
            float ip = enter(0.2 + 0.05 * i, 0.5);
            ui.push();
            ui.translate(30 * (1 - ip), 0);
            float a0 = ui.alpha();
            ui.setAlpha(a0 * ip);
            drawSlot(ui, SLOT_X, SLOT_Y + i * SLOT_STEP, names[i], sil[i], slots[i]);
            ui.setAlpha(a0);
            ui.pop();
        }
        ui.pop();
        ui.setAlpha(1);

        // модель: следит за курсором (голова сильнее, корпус чуть-чуть)
        float alpha = Anim.ease(pc) * base;
        if (alpha > 0.6f && client.player != null) {
            float top = 150, bottom = FLOOR_Y + isl - 30;
            float mx1 = MODEL_X - 200, mx2 = MODEL_X + 200;
            int gx1 = ui.toGuiX(mx1), gy1 = ui.toGuiY(top), gx2 = ui.toGuiX(mx2), gy2 = ui.toGuiY(bottom);
            modelRectGui = new float[]{gx1, gy1, gx2, gy2};
            float headY = top + (bottom - top) * 0.14f;
            float dx = ui.mx(mouseX) - MODEL_X, dy = ui.my(mouseY) - headY;
            float lookYaw = exitOpen ? 0 : (float) Math.toDegrees(Math.atan(dx / 260f));
            float lookPitch = exitOpen ? 0 : (float) Math.toDegrees(Math.atan(dy / 260f));
            float bodyT = lookYaw * 0.45f, headT = MathHelper.clamp(lookYaw * 0.65f, -40, 40), pitchT = MathHelper.clamp(lookPitch * 0.7f, -25, 25);
            float body = animated() ? lookYawSpring.update(bodyT) : bodyT;
            float head = animated() ? lookHeadSpring.update(headT) : headT;
            float pitch = animated() ? lookPitchSpring.update(pitchT) : pitchT;
            int size = Math.round((gy2 - gy1) / 2.5f * (0.94f + 0.06f * sp));
            drawPlayer(ui.ctx, gx1, gy1, gx2, gy2, size, body, head, pitch, client.player);
        }
    }

    private void drawSlot(Ui ui, float x, float y, String label, Identifier silhouette, EquipmentSlot slot) {
        ItemStack st = client.player == null ? ItemStack.EMPTY : client.player.getEquippedStack(slot);
        boolean has = !st.isEmpty();
        String id = "slot_" + label;
        float hv = hov(id);
        float s = SLOT;
        ui.push();
        ui.scaleAt(1 + 0.05f * hv, x + s / 2, y + s / 2);
        ui.shadow(x, y + 8, s, s, 22, has ? Colors.alpha(acc(), 0.12f + 0.2f * hv) : 0x66060210);
        ui.roundV(x, y, s, s, 20, Colors.alpha(Colors.lerp(tint(), 0xFFFFFFFF, 0.04f + 0.05f * hv), 0.88f), Colors.alpha(Colors.lerp(tint(), 0xFF0B0812, 0.4f), 0.92f));
        int edge = has ? acc() : Colors.lerp(acc(), 0xFFFFECDC, 0.4f);
        ui.outlineV(x, y, s, s, 20, 1.8f, Colors.alpha(edge, has ? 0.9f : 0.5f + 0.4f * hv), Colors.alpha(Colors.RIND, has ? 0.7f : 0.4f + 0.3f * hv));
        if (has) {
            ui.glow(x + s / 2, y + s / 2, s * 0.55f, s * 0.55f, Colors.alpha(acc(), 0.22f));
            ui.item(st, x + s / 2 - 30, y + s / 2 - 30, 60);
            if (st.isDamaged()) {
                float frac = st.getItemBarStep() / 13f;
                ui.round(x + 18, y + s - 14, s - 36, 5, 2.5f, 0x66000000);
                ui.round(x + 18, y + s - 14, (s - 36) * frac, 5, 2.5f, 0xFF000000 | st.getItemBarColor());
            }
        } else {
            ui.image(silhouette, x + s / 2 - 25, y + s / 2 - 25, 50, 50, Colors.alpha(Colors.lerp(0xFFB9A4E8, acc(), 0.3f * hv), 0.75f + 0.25f * hv));
        }
        ui.pop();
        if (hv > 0.02f) {
            String text = has ? st.getName().getString() : label + ": пусто";
            float a = ui.alpha() * Math.min(1, hv);
            float shift = 8 * (1 - hv);
            slotTip = () -> {
                ui.setAlpha(a);
                float lw = ui.measure(text, Font.TEXT, 16) + 28;
                float lx = x + s / 2 - lw / 2, ly = y - 44 - shift;
                ui.shadow(lx, ly + 6, lw, 34, 16, 0x99060210);
                ui.round(lx, ly, lw, 34, 12, 0xF5201828);
                ui.outline(lx, ly, lw, 34, 12, 1.2f, Colors.alpha(acc(), 0.7f));
                ui.text(text, lx + lw / 2, ly + 17, Font.TEXT, 16, Colors.SNOW, 0.5f);
                ui.setAlpha(1);
            };
        }
        hit(ui, id, x, y, s, s, 0, null);
    }

    // ----------------------------------------------------------------- правая колонка

    private float cardIn(Ui ui, int index, float base) {
        float p = enter(0.1 + 0.07 * index, 0.6);
        ui.push();
        ui.translate(60 * (1 - p), 0);
        ui.setAlpha(p * base);
        return p;
    }

    private void cardOut(Ui ui) {
        ui.pop();
        ui.setAlpha(1);
    }

    private void drawRight(Ui ui, float base) {
        double t = t();

        // онлайн
        cardIn(ui, 0, base);
        float ow = 246;
        glass(ui, RX, TOP_Y, ow, PILL_H, 24, 0.5f);
        int online = client.getNetworkHandler() == null ? 0 : client.getNetworkHandler().getPlayerList().size();
        float cy = TOP_Y + PILL_H / 2;
        float pulse = animated() ? (float) ((t * 0.7) % 1.0) : 0;
        ui.circle(RX + 34, cy, 9 + 12 * pulse, Colors.alpha(Colors.RIND, 0.35f * (1 - pulse)));
        ui.circle(RX + 34, cy, 9, Colors.RIND);
        ui.text("Онлайн", RX + 60, cy - 16, Font.TEXT, 17, Colors.MUTED, 0);
        String on = Integer.toString(online);
        ui.text(on, RX + 60, cy + 14, Font.DISPLAY, 26, Colors.SNOW, 0);
        if (HudState.maxPlayers > 0) ui.text(" / " + HudState.maxPlayers, RX + 60 + ui.measure(on, Font.DISPLAY, 26), cy + 15, Font.TEXT, 22, Colors.MUTED, 0);
        cardOut(ui);

        // сезон
        cardIn(ui, 1, base);
        float sx = RX + ow + 14, sw = RW - ow - 14;
        glass(ui, sx, TOP_Y, sw, PILL_H, 24, 0.5f);
        ui.image(Ui.pix("hourglass"), sx + 16, cy - 20, 40, 40, 0xFFFFFFFF);
        ui.text(ServerState.season > 0 ? "Сезон" : "Версия", sx + 62, cy - 16, Font.TEXT, 17, Colors.MUTED, 0);
        ui.text(ServerState.season > 0 ? Integer.toString(ServerState.season) : "1.21.11", sx + 62, cy + 14, Font.DISPLAY, 24, Colors.SNOW, 0);
        cardOut(ui);

        // профиль: аватар в кольце цвета ранга, ник, «в сети», ранг и подписка, затем 2×2 счётчика сессии
        cardIn(ui, 2, base);
        float py = TOP_Y + PILL_H + 18, ph = 290;
        int rc = ServerState.rankColor;
        glass(ui, RX, py, RW, ph, 26, 0.55f);
        ui.glow(RX + 70, py + 66, 80, 70, Colors.alpha(rc, 0.20f));
        // аватар: подложка, лицо скина, кольцо и зелёная точка «в сети»
        float ax = RX + 26, ay = py + 24, as = 88;
        float ring = animated() ? 0.5f + 0.5f * (float) Math.sin(t * 2.0) : 0.7f;
        ui.roundV(ax - 4, ay - 4, as + 8, as + 8, 22, Colors.lerp(rc, 0xFFFFFFFF, 0.25f), Colors.lerp(rc, 0xFF000000, 0.35f));
        ui.round(ax, ay, as, as, 18, 0xFF1A1424);
        if (client.player != null) {
            PlayerSkinDrawer.draw(ui.ctx, client.player.getSkin(), Math.round(ax + 8), Math.round(ay + 8), Math.round(as - 16));
        }
        ui.outline(ax - 7, ay - 7, as + 14, as + 14, 25, 1.2f, Colors.alpha(rc, 0.15f + 0.25f * ring));
        ui.circle(ax + as - 2, ay + as - 2, 12, 0xFF1A1424);
        ui.glow(ax + as - 2, ay + as - 2, 14, 14, Colors.alpha(Colors.RIND, 0.25f + 0.25f * ring));
        ui.circle(ax + as - 2, ay + as - 2, 8, Colors.RIND);
        // ник и статус
        float nx = ax + as + 22;
        String name = client.getSession().getUsername();
        int ns = 28;
        while (ns > 18 && ui.measure(name, Font.DISPLAY, ns) > RX + RW - 24 - nx) ns -= 2;
        ui.text(name, nx, py + 46, Font.DISPLAY, ns, Colors.SNOW, 0);
        ui.text("в сети на Arbuzik Land", nx, py + 74, Font.TEXT, 15, Colors.lerp(Colors.RIND, Colors.SNOW, 0.35f), 0);
        // ранг и подписка — капсулы
        String rank = ServerState.rank.toUpperCase();
        float cy0 = py + 92, chH = 28;
        float rw = ui.measure(rank, Font.DISPLAY, 13) + 46;
        ui.roundV(nx, cy0, rw, chH, 14, Colors.lerp(0xFF1C1628, rc, 0.45f), Colors.lerp(0xFF1C1628, rc, 0.2f));
        ui.outline(nx, cy0, rw, chH, 14, 1.2f, Colors.alpha(rc, 0.9f));
        ui.image(Ui.pix("star"), nx + 7, cy0 + 4, 20, 20, 0xFFFFFFFF);
        ui.text(rank, nx + 30, cy0 + chH / 2, Font.DISPLAY, 13, Colors.lerp(rc, 0xFFFFFFFF, 0.5f), 0);
        String sub = ServerState.subscription;
        if (sub != null) {
            int sc = ServerState.subscriptionColor;
            String su = sub.toUpperCase();
            float subW = ui.measure(su, Font.DISPLAY, 13) + 44;
            float bx = nx + rw + 8;
            ui.roundGradientH(bx, cy0, subW, chH, 14, Colors.lerp(sc, Colors.MELON, 0.35f), sc);
            ui.outlineV(bx, cy0, subW, chH, 14, 1.2f, 0x99FFFFFF, 0x22FFFFFF);
            ui.image(Ui.pix("star"), bx + 7, cy0 + 4, 20, 20, 0xFFFFFFFF);
            ui.text(su, bx + 30, cy0 + chH / 2, Font.DISPLAY, 13, 0xFFFFFFFF, 0);
        }
        // за эту сессию: 2×2
        ui.hairline(RX + 24, py + 136, RW - 48, 1.5f, Colors.alpha(acc(), 0.3f));
        ui.text("За эту сессию", RX + 28, py + 156, Font.TEXT, 15, Colors.MUTED, 0);
        SessionStats.Snapshot ss = SessionStats.session();
        String[] vals = new String[4];
        if (ss == null) java.util.Arrays.fill(vals, "…");
        else {
            vals[0] = fmt((long) cKills.get(ss.mobKills() + ss.playerKills()));
            vals[1] = fmt((long) cDeaths.get(ss.deaths()));
            vals[2] = fmt((long) cMined.get(ss.mined()));
            double m = cDist.get(ss.distanceCm() / 100.0);
            vals[3] = m >= 1000 ? String.format("%.1f км", m / 1000.0).replace('.', ',') : Math.round(m) + " м";
        }
        Identifier[] sic = {Ui.pix("sword"), Ui.pix("skull"), Ui.pix("pickaxe"), Ui.pix("boots")};
        String[] slab = {"Убийства", "Смерти", "Добыто блоков", "Пройдено"};
        int[] scol = {Colors.MELON, Colors.MUTED, Colors.FROST, Colors.RIND};
        float stw = (RW - 48 - 12) / 2f, sth = 50;
        for (int i = 0; i < 4; i++) {
            float stx = RX + 24 + (i % 2) * (stw + 12), sty = py + 172 + (i / 2) * (sth + 10);
            String sid = "stat" + i;
            float hv = hov(sid);
            ui.roundV(stx, sty, stw, sth, 14, Colors.lerp(0xF0231B30, Colors.lerp(0xFF231B30, scol[i], 0.18f), hv), 0xF0181220);
            ui.outline(stx, sty, stw, sth, 14, 1.2f, Colors.alpha(scol[i], 0.2f + 0.5f * hv));
            ui.round(stx + 7, sty + 6, 38, 38, 10, Colors.lerp(0xFF1A1424, scol[i], 0.22f));
            ui.image(sic[i], stx + 8 - hv * 1.5f, sty + 7 - hv * 1.5f, 36 + 3 * hv, 36 + 3 * hv, 0xFFFFFFFF);
            ui.text(vals[i], stx + 54, sty + 18, Font.DISPLAY, 20, Colors.SNOW, 0);
            ui.text(slab[i], stx + 54, sty + 38, Font.TEXT, 14, Colors.MUTED, 0);
            hit(ui, sid, stx, sty, stw, sth, 0, null);
        }
        cardOut(ui);

        // быстрый доступ
        cardIn(ui, 3, base);
        float qy = py + ph + 18, qh = 82 + 2 * 136 + 12 + 20;
        glass(ui, RX, qy, RW, qh, 26, 0.6f);
        ui.glow(RX + 46, qy + 42, 30, 30, Colors.alpha(Colors.LAMP, 0.4f));
        float zap = animated() ? (float) Math.max(0, Math.sin(t * 2.6)) : 0;
        ui.image(Ui.pix("bolt"), RX + 28, qy + 24 - 3 * zap, 36, 36, 0xFFFFFFFF);
        ui.text("Быстрый доступ", RX + 76, qy + 42, Font.DISPLAY, 22, Colors.SNOW, 0);
        ui.hairline(RX + 24, qy + 76, RW - 48, 1.5f, Colors.alpha(acc(), 0.3f));
        float tw = (RW - 48 - 3 * 12) / 4f, th = 136;
        for (int i = 0; i < QUICK_IDS.length; i++) {
            float ip = enter(0.25 + 0.035 * i, 0.5);
            int rowN = Math.min(4, QUICK_IDS.length - (i / 4) * 4);
            float rowShift = (4 - rowN) * (tw + 12) / 2f; // неполный ряд — по центру
            float tx = RX + 24 + rowShift + (i % 4) * (tw + 12), ty = qy + 90 + (i / 4) * (th + 12) + 16 * (1 - ip);
            float a0 = ui.alpha();
            ui.setAlpha(a0 * ip);
            quickTile(ui, QUICK_IDS[i], tx, ty, tw, th, QUICK_LABELS[i], QUICK_ICONS[i], QUICK_COLORS[i]);
            ui.setAlpha(a0);
        }
        cardOut(ui);

        // сезон: сколько прошло и когда вайп, голосование за продление
        cardIn(ui, 4, base);
        float wy = qy + qh + 18, wh = BAR_Y + BAR_H - wy;
        glass(ui, RX, wy, RW, wh, 26, 0.5f);
        long now = System.currentTimeMillis();
        float frac = 0;
        if (ServerState.wipeAt > 0) {
            long start = ServerState.seasonStartAt > 0 ? ServerState.seasonStartAt : ServerState.wipeAt - 30L * 86_400_000L;
            frac = MathHelper.clamp((now - start) / (float) Math.max(1, ServerState.wipeAt - start), 0, 1);
        }
        float tick = animated() ? (float) Math.sin(t * Math.PI) * 0.12f : 0;
        float gb = animated() ? (float) Math.abs(Math.sin(t * 2.2)) * -4 : 0;
        ui.glow(RX + 56, wy + 52, 46, 46, Colors.alpha(Colors.MELON, 0.25f));
        ui.roundV(RX + 26, wy + 22, 60, 60, 16, 0x55000000, 0x22000000);
        ui.image(Ui.pix("gift"), RX + 30, wy + 26 + gb, 52, 52, 0xFFFFFFFF);
        ui.text("До вайпа", RX + 98, wy + 36, Font.TEXT, 17, Colors.MUTED, 0);
        String left = ServerState.wipeAt > 0 ? (ServerState.wipeAt - now > 0 ? countdown(ServerState.wipeAt - now) : "уже скоро!") : "уточняем…";
        ui.text(left, RX + 98, wy + 66, Font.DISPLAY, 28, Colors.SNOW, 0);
        float bw = RW - 56, shown = frac * enter(0.35, 1.0), barY = wy + 100;
        ui.round(RX + 28, barY, bw, 12, 6, 0xFF2A2236);
        if (shown > 0) {
            float fw = Math.max(12, bw * shown);
            ui.shadow(RX + 28, barY, fw, 12, 10, Colors.alpha(acc(), 0.35f));
            ui.roundGradientH(RX + 28, barY, fw, 12, 6, Colors.RIND, acc());
            if (animated()) ui.glow(RX + 28 + fw * (float) ((t * 0.5) % 1.0), barY + 6, 22, 8, 0x66FFFFFF);
        }
        String vote;
        if (ServerState.wipeAt == 0) vote = "Продли сезон голосованием в лаунчере";
        else if (ServerState.voteOpen) vote = "Голосование открыто! Голосуй в лаунчере";
        else if (ServerState.voteOpensAt > now) vote = "Голосование через " + countdown(ServerState.voteOpensAt - now);
        else vote = "Голосование закрыто";
        ui.image(I_BALLOT, RX + 28, wy + wh - 50, 26, 26, Colors.lerp(acc2(), Colors.SNOW, 0.2f));
        float vs = 17;
        while (vs > 12 && ui.measure(vote, Font.TEXT, vs) > RW - 92) vs -= 0.5f;
        ui.text(vote, RX + 64, wy + wh - 37, Font.TEXT, vs, Colors.lerp(acc2(), Colors.SNOW, 0.25f), 0);
        cardOut(ui);
    }

    private void quickTile(Ui ui, String id, float x, float y, float w, float h, String label, Identifier icon, int color) {
        float hv = hov(id), pr = prs(id);
        ui.push();
        ui.scaleAt(1 + 0.04f * hv - 0.05f * pr, x + w / 2, y + h / 2);
        ui.translate(0, -4 * hv);
        if (hv > 0.01f) ui.shadow(x, y + 8, w, h, 20, Colors.alpha(color, 0.3f * hv));
        ui.roundV(x, y, w, h, 18, Colors.lerp(0xF0231B30, Colors.lerp(0xFF231B30, color, 0.22f), hv), 0xF0181220);
        ui.outlineV(x, y, w, h, 18, 1.4f, Colors.alpha(color, 0.25f + 0.65f * hv), Colors.alpha(color, 0.05f + 0.3f * hv));
        float bcx = x + w / 2, bcy = y + 48;
        ui.glow(bcx, bcy, 36, 36, Colors.alpha(color, 0.18f + 0.25f * hv));
        ui.roundV(bcx - 32, bcy - 32, 64, 64, 16, 0x55000000, 0x22000000);
        float bob = (float) Math.sin(hv * Math.PI) * -4;
        float tilt = hv * 0.12f * (float) Math.sin(t() * 9);
        ui.push();
        ui.translate(bcx, bcy + bob);
        ui.m().rotate(tilt);
        ui.image(icon, -26, -26, 52, 52, 0xFFFFFFFF);
        ui.pop();
        int lc = Colors.lerp(Colors.SNOW, 0xFFFFFFFF, hv);
        int sp = label.indexOf(' ');
        if (sp > 0 && ui.measure(label, Font.TEXT, 16) > w - 10) {
            // длинная подпись («Меню сервера») — в две строки
            ui.text(label.substring(0, sp), bcx, y + h - 29, Font.TEXT, 15, lc, 0.5f);
            ui.text(label.substring(sp + 1), bcx, y + h - 13, Font.TEXT, 15, lc, 0.5f);
        } else {
            float size = 16;
            while (size > 12 && ui.measure(label, Font.TEXT, size) > w - 10) size -= 0.5f;
            ui.text(label, bcx, y + h - 20, Font.TEXT, size, lc, 0.5f);
        }
        ui.pop();
        hit(ui, id, x, y, w, h, 0, action(id));
    }

    /** Круглый значок: градиентный кружок цвета с белой нарисованной иконкой. */
    private void badge(Ui ui, float cx, float cy, float r, Identifier icon, int color) {
        ui.glow(cx, cy, r * 1.6f, r * 1.6f, Colors.alpha(color, 0.3f));
        ui.roundV(cx - r, cy - r, r * 2, r * 2, r, Colors.lerp(0xFF2A2036, color, 0.55f), Colors.lerp(0xFF2A2036, color, 0.25f));
        ui.ring(cx, cy, r, Colors.alpha(color, 0.85f));
        ui.image(icon, cx - r * 0.6f, cy - r * 0.6f, r * 1.2f, r * 1.2f, 0xFFFFFFFF);
    }

    // ----------------------------------------------------------------- прочее


    private static ItemStack icon(String id, ItemStack fallback) {
        try {
            Identifier ident = Identifier.of(id);
            if (!Registries.ITEM.containsId(ident)) return fallback;
            return new ItemStack(Registries.ITEM.get(ident));
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String fmt(long n) {
        String s = Long.toString(Math.abs(n));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) b.append(' ');
            b.append(s.charAt(i));
        }
        return (n < 0 ? "-" : "") + b;
    }

    private static String duration(long ms) {
        long min = ms / 60_000;
        return (min / 60) + ":" + String.format("%02d", min % 60);
    }

    /** «13 д 23 ч», «5 ч 12 мин», «3 мин». */
    private static String countdown(long ms) {
        long min = Math.max(0, ms / 60_000);
        long d = min / 1440, hrs = (min % 1440) / 60, m = min % 60;
        if (d > 0) return d + " д " + hrs + " ч";
        if (hrs > 0) return hrs + " ч " + m + " мин";
        return Math.max(1, m) + " мин";
    }

    /** Как InventoryScreen.drawEntity, но корпус, голова и взгляд поворачиваются отдельно (герой следит за курсором). */
    private static void drawPlayer(DrawContext ctx, int x1, int y1, int x2, int y2, int size, float bodyYaw, float headYaw, float pitchDeg, LivingEntity entity) {
        Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf cam = new Quaternionf().rotateX(0);
        rot.mul(cam);
        EntityRenderManager mgr = MinecraftClient().getEntityRenderDispatcher();
        @SuppressWarnings("unchecked")
        EntityRenderer<? super LivingEntity, ?> renderer = mgr.getRenderer(entity);
        EntityRenderState state = renderer.getAndUpdateRenderState(entity, 1.0F);
        state.light = 15728880;
        state.shadowPieces.clear();
        state.outlineColor = 0;
        if (state instanceof LivingEntityRenderState ls) {
            ls.bodyYaw = 180.0F - bodyYaw;
            ls.relativeHeadYaw = -headYaw;
            ls.pitch = ls.pose != EntityPose.GLIDING ? pitchDeg : 0;
            ls.width = ls.width / ls.baseScale;
            ls.height = ls.height / ls.baseScale;
            ls.baseScale = 1.0F;
        }
        Vector3f translation = new Vector3f(0.0F, state.height / 2.0F + 0.0625F, 0.0F);
        ctx.addEntity(state, size, translation, rot, cam, x1, y1, x2, y2);
    }

    private static net.minecraft.client.MinecraftClient MinecraftClient() {
        return net.minecraft.client.MinecraftClient.getInstance();
    }

    private void reconnect() {
        ServerInfo info = client.getCurrentServerEntry();
        if (info == null || client.isInSingleplayer()) {
            disconnect();
            return;
        }
        client.world.disconnect(ClientWorld.QUITTING_MULTIPLAYER_TEXT);
        client.disconnectWithProgressScreen();
        ConnectScreen.connect(new MultiplayerScreen(new TitleScreen()), client, ServerAddress.parse(info.address), info, false, null);
    }

    private void disconnect() {
        client.getAbuseReportContext().tryShowDraftScreen(client, this, () -> client.disconnect(ClientWorld.QUITTING_MULTIPLAYER_TEXT), true);
    }

    private static float hash(int n) {
        int x = n * 374761393 + 668265263;
        x = (x ^ (x >>> 13)) * 1274126177;
        return ((x ^ (x >>> 16)) & 0xFFFFFF) / (float) 0x1000000;
    }

    private void drawExitDialog(Ui ui, float base) {
        float target = exitOpen ? 1 : 0;
        float s = animated() ? exitSpring.update(target) : target;
        if (s < 0.005f && !exitOpen) return;
        float a = MathHelper.clamp(s, 0, 1) * base;
        ui.ctx.createNewRootLayer();
        ui.setAlpha(a);
        ui.rect(ui.fullX, ui.fullY, ui.fullW, ui.fullH, 0x99100A16);
        float w = 560, h = 400, x = 960 - w / 2, y = 540 - h / 2;
        ui.push();
        ui.scaleAt(0.9f + 0.1f * s, 960, 540);
        ui.shadow(x, y + 24, w, h, 60, 0xCC060210);
        glass(ui, x, y, w, h, 30, 0.7f);
        ui.roundV(x, y, w, h, 30, 0x60120D1C, 0x80120D1C);
        ui.glow(960, y + 10, 300, 120, Colors.alpha(acc(), 0.16f));
        badge(ui, 960, y + 56, 30, I_EXIT, Colors.MELON);
        ui.text("Уже уходишь?", 960, y + 112, Font.DISPLAY, 28, Colors.SNOW, 0.5f);
        ui.text("Арбузы будут скучать. Возвращайся скорее!", 960, y + 148, Font.TEXT, 18, Colors.MUTED, 0.5f);

        boolean sp = client.isInSingleplayer();
        // на сервере — только «Переподключиться» и «Закрыть игру» (в главное меню не выходим)
        String[] labels = {sp ? "Сохранить и выйти в меню" : "Переподключиться", "Остаться", "Закрыть игру"};
        Runnable[] acts = {
                sp ? this::disconnect : this::reconnect,
                () -> setExit(false),
                () -> client.scheduleStop(),
        };
        float by = y + 186;
        for (int i = 0; i < 3; i++) {
            String id = EXIT_IDS[i];
            float hv = hov(id), pr = prs(id);
            float bx = x + 40, bw = w - 80, bh = 54;
            boolean danger = i == 2;
            ui.push();
            ui.scaleAt(1 + 0.015f * hv - 0.03f * pr, bx + bw / 2, by + bh / 2);
            if (i == 0) {
                ui.shadow(bx + 8, by + 10, bw - 16, bh - 8, 26, Colors.alpha(acc(), 0.25f + 0.2f * hv));
                ui.roundGradientH(bx, by, bw, bh, 18, acc(), acc2());
                ui.outlineV(bx, by, bw, bh, 18, 1.4f, 0x80FFFFFF, 0x10FFFFFF);
                ui.text(labels[i], bx + bw / 2, by + bh / 2, Font.TEXT, 21, 0xFFFFFFFF, 0.5f);
            } else {
                int hc = danger ? Colors.MELON : acc();
                if (hv > 0.01f) ui.shadow(bx + 8, by + 8, bw - 16, bh - 8, 20, Colors.alpha(hc, 0.2f * hv));
                ui.roundV(bx, by, bw, bh, 18, Colors.lerp(0xFF2A2238, Colors.lerp(0xFF2A2238, hc, 0.2f), hv), 0xFF1E1829);
                ui.outlineV(bx, by, bw, bh, 18, 1.3f, Colors.alpha(hc, 0.2f + 0.7f * hv), Colors.alpha(hc, 0.05f + 0.25f * hv));
                ui.text(labels[i], bx + bw / 2, by + bh / 2, Font.TEXT, 21, danger ? Colors.lerp(Colors.MELON, 0xFFFF8A98, hv) : Colors.SNOW, 0.5f);
            }
            ui.pop();
            if (exitOpen) hit(ui, id, bx, by, bw, bh, 1, acts[i]);
            by += bh + 12;
        }
        ui.pop();
        ui.setAlpha(1);
    }
}
