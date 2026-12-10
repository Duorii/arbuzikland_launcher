package fun.arbuzikland.client.screen;

import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.ServerState;
import fun.arbuzikland.client.data.SessionStats;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Theme;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.cursor.StandardCursors;
import net.minecraft.client.gui.screen.ConfirmLinkScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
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
 * Арбузное меню паузы.
 *
 * Слева — меню, по центру — игрок в полный рост с бронёй, справа — сессия, задания, вайп.
 * Всё рисуется в макете 1920×1080 (см. {@link Ui}); кнопки — свои, с пружинными наведениями.
 *
 * Наследуемся от GameMenuScreen, чтобы игра и другие моды считали это обычным меню паузы
 * (одиночная игра ставится на паузу, моды, которые проверяют instanceof GameMenuScreen, работают).
 */
public class PauseScreen extends GameMenuScreen {
    // ----------------------------------------------------------------- раскладка (дизайн-пиксели)
    private static final float LX = 80, LY = 64, LW = 480, LH = 852;          // левая панель
    private static final float CX = 640, CW = 640;                             // центр
    private static final float RX = 1380, RW = 460;                            // правая колонка

    private static final ItemStack ICON_ADV = new ItemStack(Items.KNOWLEDGE_BOOK);
    private static final ItemStack ICON_STATS = new ItemStack(Items.FILLED_MAP);
    private static final ItemStack ICON_VIDEO = new ItemStack(Items.SPYGLASS);
    private static final ItemStack ICON_OPTIONS = new ItemStack(Items.COMPARATOR);
    private static final ItemStack ICON_ANIM = new ItemStack(Items.FIREWORK_ROCKET);
    private static final ItemStack ICON_EXIT = new ItemStack(Items.OAK_DOOR);
    private static final ItemStack ICON_BOOK = new ItemStack(Items.WRITABLE_BOOK);
    private static final ItemStack ICON_SWORD = new ItemStack(Items.IRON_SWORD);
    private static final ItemStack ICON_BONE = new ItemStack(Items.BONE);
    private static final ItemStack ICON_PICK = new ItemStack(Items.DIAMOND_PICKAXE);
    private static final ItemStack ICON_BOOTS = new ItemStack(Items.LEATHER_BOOTS);
    private static final ItemStack ICON_MELON = new ItemStack(Items.MELON_SLICE);
    private static final ItemStack ICON_CLOCK = new ItemStack(Items.CLOCK);
    private static final ItemStack ICON_EMERALD = new ItemStack(Items.EMERALD);
    private static final ItemStack ICON_GLISTER = new ItemStack(Items.GLISTERING_MELON_SLICE);
    private static final ItemStack ICON_HEAD = new ItemStack(Items.PLAYER_HEAD);

    // ----------------------------------------------------------------- состояние
    private double openedAt = -1;
    private double closingAt = -1;
    private Runnable afterClose;
    private boolean exitOpen;
    private double exitChangedAt;
    private final Anim.Spring exitSpring = new Anim.Spring(0, 320, 28);

    private record Hit(String id, float x1, float y1, float x2, float y2, int layer, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Anim.Spring> hover = new HashMap<>();
    private final Map<String, Anim.Spring> press = new HashMap<>();
    private String hovered;
    private String pressedId;

    private final Anim.Counter cMobs = new Anim.Counter(0.9), cDeaths = new Anim.Counter(0.9), cMined = new Anim.Counter(0.9), cDist = new Anim.Counter(0.9);
    private final Anim.Spring animToggle = new Anim.Spring(ClientConfig.get().animations ? 1 : 0, 300, 24);

    // вращение модели: мышью можно крутить игрока
    private float modelYaw = 0;
    private float dragLastX = Float.NaN;
    private boolean draggingModel;
    private final Anim.Spring yawSpring = new Anim.Spring(0, 90, 18);

    private int mouseX, mouseY;

    // тема (с плавным переходом), параллакс фона и фокус с клавиатуры
    private Theme theme = Theme.current();
    private Theme themeFrom = theme;
    private double themeChangedAt = -10;
    private final Anim.Spring parSpringX = new Anim.Spring(0, 40, 14), parSpringY = new Anim.Spring(0, 40, 14);
    private String focused;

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
            if (animated()) {
                client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_TOAST_IN, 1.35F, 0.45F));
            }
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
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            if (exitOpen) {
                setExit(false);
            } else {
                resume();
            }
            return true;
        }
        int k = input.key();
        if (k == GLFW.GLFW_KEY_DOWN || k == GLFW.GLFW_KEY_UP || k == GLFW.GLFW_KEY_TAB) {
            boolean back = k == GLFW.GLFW_KEY_UP || (k == GLFW.GLFW_KEY_TAB && input.hasShift());
            moveFocus(back ? -1 : 1);
            return true;
        }
        if ((k == GLFW.GLFW_KEY_ENTER || k == GLFW.GLFW_KEY_KP_ENTER || k == GLFW.GLFW_KEY_SPACE) && focused != null) {
            int layer = exitOpen ? 1 : 0;
            for (Hit h : hits) {
                if (h.id.equals(focused) && h.layer == layer && h.action != null) {
                    client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    h.action.run();
                    return true;
                }
            }
        }
        return super.keyPressed(input);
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
            if (inModel(click.x(), click.y())) {
                draggingModel = true;
                dragLastX = (float) click.x();
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseReleased(Click click) {
        draggingModel = false;
        if (pressedId != null) {
            Hit h = hitAt(click.x(), click.y());
            String id = pressedId;
            pressedId = null;
            if (h != null && h.id.equals(id) && h.action != null) {
                client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                h.action.run();
            }
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (draggingModel) {
            float x = (float) click.x();
            if (!Float.isNaN(dragLastX)) modelYaw += (x - dragLastX) * 2.2f;
            dragLastX = x;
            return true;
        }
        return super.mouseDragged(click, offsetX, offsetY);
    }

    /** Стрелки и Tab ходят по пунктам меню (или по кнопкам диалога выхода). */
    private void moveFocus(int dir) {
        String[] order = exitOpen ? EXIT_IDS : new String[]{"continue", "adv", "stats", "video", "options", "anim", "exit"};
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

    private Hit hitAt(double x, double y) {
        int layer = exitOpen ? 1 : 0;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (h.layer == layer && x >= h.x1 && x < h.x2 && y >= h.y1 && y < h.y2) return h;
        }
        return null;
    }

    private float[] modelRectGui = new float[4];

    private boolean inModel(double x, double y) {
        return x >= modelRectGui[0] && x < modelRectGui[2] && y >= modelRectGui[1] && y < modelRectGui[3];
    }

    // ================================================================= действия

    private void resume() {
        closeThen(() -> client.setScreen(null));
    }

    /** Красиво закрыться, потом выполнить действие. */
    private void closeThen(Runnable r) {
        if (closingAt >= 0) return;
        if (!animated()) {
            r.run();
            return;
        }
        closingAt = Anim.now();
        afterClose = r;
    }

    private void open(net.minecraft.client.gui.screen.Screen s) {
        client.setScreen(s);
    }

    /** Открыть диалог выхода (используется и тестом скриншотов). */
    public void showExitDialog() {
        setExit(true);
    }

    private void setExit(boolean open) {
        exitOpen = open;
        if (focused != null) focused = open ? EXIT_IDS[0] : "exit";
        exitChangedAt = Anim.now();
        if (!animated()) exitSpring.snap(open ? 1 : 0);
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

    // ================================================================= рисование

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        // мир позади размываем (если размытие меню не выключено в настройках Minecraft)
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
        float bgA = Anim.ease(open) * (1 - close);

        ui.begin();
        drawBackdrop(ui, bgA);

        ui.push();
        if (close > 0) ui.scaleAt(1 - 0.03f * close, 960, 540);
        float baseAlpha = 1 - close;

        drawLeft(ui, baseAlpha);
        drawStatusBar(ui, baseAlpha);
        drawCenter(ui, baseAlpha);
        drawRight(ui, baseAlpha);
        drawHints(ui, baseAlpha);
        ui.pop();

        drawExitDialog(ui, baseAlpha);
        ui.end();

        // курсор-«рука» над кнопками
        Hit h = hitAt(mouseX, mouseY);
        hovered = h == null ? null : h.id;
        if (h != null && h.action != null) context.setCursor(StandardCursors.POINTING_HAND);
        else if (inModel(mouseX, mouseY) && !exitOpen) context.setCursor(StandardCursors.RESIZE_EW);

        if (closingAt >= 0 && Anim.now() - closingAt > 0.2) {
            Runnable r = afterClose;
            afterClose = null;
            closingAt = -1;
            if (r != null) r.run();
        }
    }

    /** Регистрирует кликабельную область (координаты — текущие, с учётом матрицы). */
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

    // ----------------------------------------------------------------- тема

    /** Цвета темы с плавным перетеканием при переключении. */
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

    private float themeMix() {
        return animated() ? Anim.ease(Anim.progress(themeChangedAt, 0, 0.6)) : 1f;
    }

    private void setTheme(Theme t) {
        if (t == theme) return;
        themeFrom = theme;
        theme = t;
        themeChangedAt = Anim.now();
        Theme.set(t);
        if (animated()) client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.4F, 0.8F));
    }

    /** Стеклянная панель в цветах темы. */
    private void glass(Ui ui, float x, float y, float w, float h, float r, float edge) {
        ui.glass(x, y, w, h, r, tint(), acc(), edge);
    }

    // ----------------------------------------------------------------- фон

    private void drawBackdrop(Ui ui, float a) {
        ui.setAlpha(a);
        float x = ui.fullX, y = ui.fullY, w = ui.fullW, h = ui.fullH;
        ui.gradientV(x, y, w, h, 0x8C17121F, 0xE617121F);
        double t = t();
        // параллакс: свет и частицы чуть следуют за мышкой — меню «объёмное»
        float px = parX(ui), py = parY(ui);
        float breathe = (float) (0.5 + 0.5 * Math.sin(t * 0.8));
        ui.glow(140 - px * 30, 1040 - py * 20, 760, 520, Colors.alpha(acc2(), 0.14f + 0.04f * breathe));
        ui.glow(1800 - px * 30, 40 - py * 20, 700, 460, Colors.alpha(acc(), 0.14f + 0.04f * (1 - breathe)));
        ui.glow(960 - px * 14, 560 - py * 10, 640, 440, Colors.alpha(Colors.lerp(Colors.DUSK, tint(), 0.4f), 0.45f));
        // виньетка: края темнее, взгляд — в центр
        ui.gradientV(x, y, w, 160, 0x66080510, 0x00080510);
        ui.gradientV(x, y + h - 200, w, 200, 0x00080510, 0x8C080510);
        if (animated()) drawParticles(ui, x, y, w, h, t, px, py);
        ui.setAlpha(1);
    }

    private float parX(Ui ui) {
        if (!animated()) return 0;
        return parSpringX.update(MathHelper.clamp((ui.mx(mouseX) - 960) / 960f, -1, 1));
    }

    private float parY(Ui ui) {
        if (!animated()) return 0;
        return parSpringY.update(MathHelper.clamp((ui.my(mouseY) - 540) / 540f, -1, 1));
    }

    /** Падающие арбузные семечки, снежинки и искорки в цвет темы (как снег на сайте). */
    private void drawParticles(Ui ui, float x0, float y0, float w, float h, double t, float px, float py) {
        for (int i = 0; i < 40; i++) {
            float r1 = hash(i * 3 + 1), r2 = hash(i * 3 + 2), r3 = hash(i * 3 + 3);
            int kind = i % 4; // 0 — семечка, 1/2 — снежинка, 3 — искорка темы
            float depth = 0.4f + r3 * 0.8f;
            float speed = kind == 0 ? 26 + 20 * r2 : 18 + 26 * r2;
            float size = kind == 0 ? 10 + 6 * r3 : kind == 3 ? 8 + 8 * r3 : 7 + 9 * r3;
            float sx = x0 + r1 * w + (float) Math.sin(t * (0.4 + r3 * 0.6) + i) * (18 + 20 * r2) - px * 24 * depth;
            float sy = y0 - 40 + (float) ((r3 * (h + 80) + t * speed) % (h + 80)) - py * 16 * depth;
            float fade = MathHelper.clamp(Math.min(sy - y0 + 40, y0 + h + 40 - sy) / 160f, 0, 1);
            if (kind == 0) {
                ui.imageRotated(Ui.SEED, sx, sy, size, (float) (t * (0.6 + r1) + i), Colors.alpha(Colors.SEED, 0.55f * fade));
            } else if (kind == 3) {
                float tw = (float) (0.5 + 0.5 * Math.sin(t * (2 + r2 * 2) + i * 1.7));
                ui.imageRotated(Ui.STAR, sx, sy, size * (0.6f + 0.4f * tw), 0, Colors.alpha(acc(), (0.10f + 0.30f * tw) * fade));
            } else {
                ui.imageRotated(Ui.SPARK, sx, sy, size, (float) (t * 0.3 * (r1 - 0.5)), Colors.alpha(Colors.FROST, (0.14f + 0.18f * r2) * fade));
            }
        }
    }

    private static float hash(int n) {
        int x = n * 374761393 + 668265263;
        x = (x ^ (x >>> 13)) * 1274126177;
        return ((x ^ (x >>> 16)) & 0xFFFFFF) / (float) 0x1000000;
    }

    // ----------------------------------------------------------------- левая панель

    private static final String[] MENU_IDS = {"adv", "stats", "video", "options", "anim"};
    private static final String[] MENU_LABELS = {"Достижения", "Статистика", "Графика и FPS", "Настройки", "Анимации"};
    /** У каждого пункта свой цвет значка — меню читается с одного взгляда. */
    private static final int[] MENU_COLORS = {Colors.LAMP, Colors.FROST, Colors.RIND, 0xFFB79BFF, Colors.MELON};

    private static final String[] TIPS = {
            "Приват ставится изумрудной рудой: регион 12×12 до самого неба",
            "Крути своего героя мышкой прямо в этом меню",
            "Зажми TAB, чтобы увидеть, кто из друзей в сети",
            "Свой HUD двигается мышкой: кнопка «Свой HUD» под героем",
            "Меню слушается и клавиатуры: стрелки, Tab и Enter",
            "Во второй половине сезона можно голосовать за его продление",
            "Вайп раз в месяц: постройки уйдут, дружба останется",
            "Нажми на арбуз в логотипе. Просто нажми",
            "Кружки в углу меняют цвет меню. Выбери свой арбуз",
    };

    private void drawLeft(Ui ui, float base) {
        float p = enter(0.02, 0.6);
        ui.push();
        ui.translate(-70 * (1 - p), 0);
        ui.setAlpha(p * base);

        glass(ui, LX, LY, LW, LH, 28, 0.55f);
        // мягкий блик в шапке и светлая «кромка» под логотипом
        ui.glow(LX + 120, LY + 30, 260, 120, Colors.alpha(acc(), 0.10f));

        // логотип: долька арбуза покачивается; по клику — фонтан семечек
        double t = t();
        float lh = hov("logo"), lp = prs("logo");
        float wob = animated() ? (float) Math.sin(t * 1.6) * 0.06f : 0;
        float bob = animated() ? (float) Math.sin(t * 2.1) * 3 : 0;
        float pop = burstPop();
        float lsz = 92 * (1 + 0.06f * lh - 0.08f * lp + 0.12f * pop);
        ui.glow(LX + 84, LY + 90, 70, 60, Colors.alpha(acc(), 0.10f + 0.12f * lh));
        ui.imageRotated(Ui.LOGO, LX + 84, LY + 86 + bob, lsz, wob + 0.25f * pop * (float) Math.sin(t * 30), 0xFFFFFFFF);
        hit(ui, "logo", LX + 38, LY + 40, 92, 92, 0, this::burst);
        ui.text("Arbuzik", LX + 146, LY + 70, Font.DISPLAY, 38, Colors.SNOW, 0);
        ui.text("Land", LX + 146, LY + 114, Font.DISPLAY, 38, Colors.lerp(acc(), Colors.SNOW, 0.08f), 0);
        float landW = ui.measure("Land", Font.DISPLAY, 38);
        float chipX = LX + 146 + landW + 14, chipW = ui.measure(season(), Font.TEXT, 15) + 26;
        ui.round(chipX, LY + 100, chipW, 28, 14, Colors.alpha(Colors.RIND, 0.16f));
        ui.outline(chipX, LY + 100, chipW, 28, 14, 1.2f, Colors.alpha(Colors.RIND, 0.45f));
        ui.text(season(), chipX + chipW / 2, LY + 114, Font.TEXT, 15, Colors.RIND, 0.5f);

        drawThemeDots(ui, LX + LW - 34, LY + 34);

        // разделитель
        ui.hairline(LX + 30, LY + 158, LW - 60, 1.5f, Colors.alpha(acc(), 0.35f));

        // «Продолжить» — главная кнопка, градиент темы, как «Играть» в лаунчере
        float py = LY + 182;
        float pi = enter(0.1, 0.55);
        ui.push();
        ui.translate(-30 * (1 - pi), 0);
        ui.setAlpha(pi * base);
        primaryButton(ui, "continue", LX + 24, py, LW - 48, 84, this::resume);
        ui.pop();

        // пункты меню — каждый в своей капсуле с контуром
        Runnable[] actions = {
                () -> open(new AdvancementsScreen(client.player.networkHandler.getAdvancementHandler(), this)),
                () -> open(new ArbuzStatsScreen(this)),
                () -> open(new VideoOptionsScreen(this, client, client.options)),
                () -> open(new OptionsScreen(this, client.options)),
                () -> {
                    ClientConfig.get().animations = !ClientConfig.get().animations;
                    ClientConfig.save();
                },
        };
        ItemStack[] icons = {ICON_ADV, ICON_STATS, ICON_VIDEO, ICON_OPTIONS, ICON_ANIM};
        float y = py + 84 + 22;
        for (int i = 0; i < MENU_IDS.length; i++) {
            float ip = enter(0.14 + 0.045 * i, 0.5);
            ui.push();
            ui.translate(-26 * (1 - ip), 0);
            ui.setAlpha(ip * base);
            menuItem(ui, MENU_IDS[i], LX + 24, y, LW - 48, 64, MENU_LABELS[i], icons[i], MENU_COLORS[i], actions[i], false, i == MENU_IDS.length - 1);
            ui.pop();
            y += 76;
        }

        // совет от Арбузика — меняется каждые 7 секунд
        float tp = enter(0.4, 0.5);
        ui.push();
        ui.translate(-26 * (1 - tp), 0);
        ui.setAlpha(tp * base);
        drawTip(ui, LX + 24, y - 4, LW - 48, 62);
        ui.pop();

        // разделитель с ромбиком
        float sy = LY + LH - 108;
        ui.setAlpha(p * base);
        ui.hairline(LX + 30, sy, LW / 2 - 50, 1.5f, Colors.alpha(acc(), 0.4f));
        ui.hairline(LX + LW / 2 + 20, sy, LW / 2 - 50, 1.5f, Colors.alpha(acc(), 0.4f));
        float spin = animated() ? (float) (t * 0.8) : 0;
        ui.imageRotated(Ui.STAR, LX + LW / 2 - 6 + 6, sy, 20, spin, Colors.alpha(acc(), 0.85f));

        float ep = enter(0.42, 0.5);
        ui.push();
        ui.translate(-26 * (1 - ep), 0);
        ui.setAlpha(ep * base);
        menuItem(ui, "exit", LX + 24, LY + LH - 84, LW - 48, 64, "Выход", ICON_EXIT, Colors.MELON, () -> setExit(true), true, false);
        ui.pop();

        drawBurst(ui);
        drawThemeTooltip(ui, LX + LW - 34, LY + 34);

        ui.pop();
        ui.setAlpha(1);
    }

    /** Три кружка-темы в шапке. Выбранный — с кольцом, при наведении — подсказка с названием. */
    private void drawThemeDots(Ui ui, float rightX, float cy) {
        Theme[] all = Theme.values();
        for (int i = 0; i < all.length; i++) {
            Theme th = all[all.length - 1 - i];
            float cx = rightX - i * 28;
            String id = "theme_" + th.id;
            float hv = hov(id);
            boolean sel = th == theme;
            float rr = 8 + 2 * hv;
            if (sel) {
                ui.glow(cx, cy, 20, 20, Colors.alpha(th.accent, 0.45f));
                ui.ring(cx, cy, 13, Colors.alpha(th.accent, 0.9f));
            } else if (hv > 0.01f) {
                ui.ring(cx, cy, 13, Colors.alpha(th.accent, 0.4f * hv));
            }
            ui.circle(cx, cy, rr, th.accent);
            // половинка второго цвета — как долька
            ui.push();
            ui.ctx.enableScissor(Math.round(cx - rr), Math.round(cy), Math.round(cx + rr), Math.round(cy + rr));
            ui.circle(cx, cy, rr, th.accent2);
            ui.ctx.disableScissor();
            ui.pop();
            hit(ui, id, cx - 13, cy - 13, 26, 26, 0, () -> setTheme(th));
        }
    }

    private void drawThemeTooltip(Ui ui, float rightX, float cy) {
        for (Theme th : Theme.values()) {
            float hv = hov("theme_" + th.id);
            if (hv < 0.02f) continue;
            float a = ui.alpha();
            ui.setAlpha(a * Math.min(1, hv));
            float w = ui.measure(th.title, Font.TEXT, 16) + 28;
            float x = rightX + 14 - w, y = cy - 76 - 6 * (1 - hv);
            ui.shadow(x, y + 6, w, 34, 18, 0x99060210);
            ui.round(x, y, w, 34, 12, 0xF5201828);
            ui.outline(x, y, w, 34, 12, 1.2f, Colors.alpha(th.accent, 0.7f));
            ui.text(th.title, x + w / 2, y + 17, Font.TEXT, 16, Colors.SNOW, 0.5f);
            ui.setAlpha(a);
        }
    }

    private void drawTip(Ui ui, float x, float y, float w, float h) {
        double t = animated() ? Anim.now() : 0;
        int idx = (int) ((t / 7.0) % TIPS.length);
        float ph = (float) ((t / 7.0) % 1.0);
        // мягкая смена: исчезает в конце и появляется в начале своего «окна»
        float vis = animated() ? MathHelper.clamp(Math.min(ph * 7f / 0.4f, (1 - ph) * 7f / 0.4f), 0, 1) : 1;
        ui.round(x, y, w, h, 18, Colors.alpha(acc(), 0.06f));
        ui.outline(x, y, w, h, 18, 1.2f, Colors.alpha(acc(), 0.22f));
        float spin = animated() ? (float) Math.sin(t * 1.3) * 0.4f : 0;
        ui.glow(x + 27, y + h / 2, 22, 22, Colors.alpha(acc(), 0.3f));
        ui.imageRotated(Ui.STAR, x + 27, y + h / 2, 22, spin, Colors.alpha(acc(), 0.95f));
        float a = ui.alpha();
        ui.setAlpha(a * vis);
        // перенос на две строки по словам
        String[] words = TIPS[idx].split(" ");
        float maxW = w - 66, size = 16;
        StringBuilder l1 = new StringBuilder(), l2 = new StringBuilder();
        for (String wd : words) {
            StringBuilder cur = l2.length() > 0 || ui.measure(l1 + " " + wd, Font.TEXT, size) > maxW ? l2 : l1;
            if (cur.length() > 0) cur.append(' ');
            cur.append(wd);
        }
        float tx = x + 50 + 4 * (1 - vis);
        if (l2.length() == 0) {
            ui.text(l1.toString(), tx, y + h / 2, Font.TEXT, size, Colors.MUTED, 0);
        } else {
            ui.text(l1.toString(), tx, y + h / 2 - 11, Font.TEXT, size, Colors.MUTED, 0);
            ui.text(l2.toString(), tx, y + h / 2 + 11, Font.TEXT, size, Colors.MUTED, 0);
        }
        ui.setAlpha(a);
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
        float cx = LX + 84, cy = LY + 90;
        for (int i = 0; i < 24; i++) {
            float ang = (float) (-Math.PI / 2 + (Math.random() - 0.5) * 2.6);
            float sp = 260 + (float) Math.random() * 380;
            seeds.add(new Seed(cx, cy, (float) Math.cos(ang) * sp, (float) Math.sin(ang) * sp, (float) (Math.random() * 12 - 6), now, i % 3 == 0));
        }
        client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.ENTITY_GENERIC_EAT.value(), 0.9F + (float) Math.random() * 0.3F, 0.7F));
    }

    private float burstPop() {
        if (!animated()) return 0;
        float k = (float) ((Anim.now() - lastBurst) / 0.35);
        return k < 0 || k > 1 ? 0 : (float) Math.sin(k * Math.PI);
    }

    private void drawBurst(Ui ui) {
        double now = Anim.now();
        seeds.removeIf(s -> now - s.born > 1.6);
        for (Seed s : seeds) {
            float tt = (float) (now - s.born);
            float x = s.x + s.vx * tt, y = s.y + s.vy * tt + 900 * tt * tt;
            float fade = 1 - tt / 1.6f;
            if (s.star) ui.imageRotated(Ui.STAR, x, y, 22, s.spin * tt, Colors.alpha(acc(), fade));
            else ui.imageRotated(Ui.SEED, x, y, 22, s.spin * tt, Colors.alpha(0xFF1E1218, fade));
        }
        float since = (float) (now - lastBurst);
        if (crunches > 0 && since < 1.2f) {
            float a = ui.alpha();
            ui.setAlpha(a * (1 - since / 1.2f));
            ui.text(crunches == 1 ? "хрум!" : "хрум ×" + crunches, LX + 84, LY + 34 - since * 40, Font.DISPLAY, 18, soft(), 0.5f);
            ui.setAlpha(a);
        }
    }

    private String season() {
        int s = ServerState.season;
        return s > 0 ? "сезон " + s : "1.21.11";
    }

    private void primaryButton(Ui ui, String id, float x, float y, float w, float h, Runnable action) {
        float hv = hov(id), pr = prs(id);
        double t = t();
        float breathe = animated() ? (float) (0.5 + 0.5 * Math.sin(t * 2.4)) : 0.5f;
        float a = ui.alpha();
        ui.push();
        ui.scaleAt(1 + 0.015f * hv - 0.03f * pr, x + w / 2, y + h / 2);
        // свечение под кнопкой «дышит»
        ui.shadow(x + 10, y + 16, w - 20, h - 10, 34 + 8 * hv, Colors.alpha(acc(), (0.30f + 0.16f * breathe + 0.18f * hv)));
        ui.roundGradientH(x, y, w, h, 24, Colors.lerp(acc(), 0xFFFFFFFF, 0.08f * hv), Colors.lerp(acc2(), 0xFFFFFFFF, 0.12f * hv));
        // стеклянный блик сверху и светлая кромка
        ui.roundV(x + 3, y + 3, w - 6, h * 0.5f, 21, 0x30FFFFFF, 0x00FFFFFF);
        ui.outlineV(x, y, w, h, 24, 1.6f, 0x80FFFFFF, 0x10FFFFFF);
        // пробегающий блик каждые 4 секунды
        if (animated()) {
            float sweep = (float) ((t % 4.0) / 1.1);
            if (sweep < 1) {
                float sx = x - 120 + (w + 240) * Anim.easeInOut(sweep);
                ui.ctx.enableScissor(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h));
                ui.glow(sx, y + h / 2, 70, h * 0.9f, 0x40FFFFFF);
                ui.ctx.disableScissor();
            }
            // искорки-блёстки в углу кнопки
            for (int k = 0; k < 3; k++) {
                float tw = (float) Math.max(0, Math.sin(t * 2.2 + k * 2.1));
                ui.image(Ui.STAR, x + w - 64 + k * 18 - 7, y + 14 + (k % 2) * 30 - 7, 14 * tw, 14 * tw, Colors.alpha(0xFFFFFFFF, 0.85f * tw));
            }
        }
        // значок и подпись
        float ix = x + 36 + 4 * hv;
        ui.round(ix - 4, y + h / 2 - 25, 50, 50, 16, 0x33FFFFFF);
        ui.outline(ix - 4, y + h / 2 - 25, 50, 50, 16, 1.2f, 0x55FFFFFF);
        ui.image(Ui.PLAY, ix + 6, y + h / 2 - 14, 28, 28, 0xFFFFFFFF);
        ui.text("ПРОДОЛЖИТЬ", ix + 70 + 6 * hv, y + h / 2, Font.DISPLAY, 27, 0xFFFFFFFF, 0);
        ui.pop();
        ui.setAlpha(a);
        hit(ui, id, x, y, w, h, 0, action);
    }

    private void menuItem(Ui ui, String id, float x, float y, float w, float h, String label, ItemStack icon, int color, Runnable action, boolean danger, boolean toggle) {
        float hv = hov(id), pr = prs(id);
        int hi = danger ? Colors.MELON : acc();
        ui.push();
        ui.scaleAt(1 - 0.02f * pr, x + w / 2, y + h / 2);
        // капсула: еле заметная в покое, при наведении — светится контуром темы
        if (hv > 0.01f) ui.shadow(x + 6, y + 8, w - 12, h - 8, 22, Colors.alpha(hi, 0.22f * hv));
        ui.roundV(x, y, w, h, 20, Colors.alpha(Colors.lerp(0xFFFFECDC, hi, hv), 0.035f + 0.075f * hv), Colors.alpha(Colors.lerp(0xFFFFECDC, hi, hv), 0.015f + 0.04f * hv));
        ui.outlineV(x, y, w, h, 20, 1.3f, Colors.lerp(0x1FFFECDC, Colors.alpha(hi, 0.95f), hv), Colors.lerp(0x0DFFECDC, Colors.alpha(danger ? Colors.MELON_DEEP : acc2(), 0.55f), hv));
        // блик пробегает по капсуле при наведении
        if (hv > 0.02f && hv < 0.98f && animated()) {
            ui.ctx.enableScissor(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h));
            ui.glow(x + w * hv, y + h / 2, 60, h, Colors.alpha(0xFFFFFFFF, 0.10f * (1 - Math.abs(hv * 2 - 1))));
            ui.ctx.disableScissor();
        }
        // круглый значок своего цвета
        float bx = x + 40 + 4 * hv, by = y + h / 2;
        ui.glow(bx, by, 34, 34, Colors.alpha(color, 0.18f + 0.22f * hv));
        ui.circle(bx, by, 24, Colors.lerp(0xFF221A2E, color, 0.22f + 0.12f * hv));
        ui.ring(bx, by, 24, Colors.alpha(color, 0.45f + 0.4f * hv));
        float bounce = (float) Math.sin(hv * Math.PI) * -3;
        ui.item(icon, bx - 15, by - 15 + bounce, 30);
        int textColor = danger ? Colors.lerp(Colors.MELON, 0xFFFF8090, hv) : Colors.lerp(Colors.SNOW, 0xFFFFFFFF, hv);
        String text = toggle ? label + (ClientConfig.get().animations ? ": вкл" : ": выкл") : label;
        ui.text(text, x + 80 + 6 * hv, y + h / 2, Font.TEXT, 24, textColor, 0);

        if (toggle) {
            float on = animated() ? animToggle.update(ClientConfig.get().animations ? 1 : 0) : (ClientConfig.get().animations ? 1 : 0);
            if (!animated()) animToggle.snap(on);
            float sw = 64, sh = 34, sx = x + w - sw - 14, sy = y + (h - sh) / 2;
            ui.round(sx, sy, sw, sh, 17, Colors.lerp(0xFF3A3346, Colors.RIND_DEEP, on));
            ui.outline(sx, sy, sw, sh, 17, 1.2f, Colors.alpha(Colors.lerp(0xFFFFFFFF, Colors.RIND, on), 0.25f + 0.35f * on));
            if (on > 0.01f) ui.shadow(sx + 4, sy + 4, sw - 8, sh - 8, 14, Colors.alpha(Colors.RIND, 0.35f * on));
            float kx = sx + 4 + (sw - 34) * on;
            ui.circle(kx + 13, sy + sh / 2, 13 + 1.5f * hv, 0xFFFFF6EC);
        } else if (!danger) {
            float cx = x + w - 40 + 6 * hv;
            if (hv > 0.01f) ui.circle(cx + 11, y + h / 2, 17, Colors.alpha(hi, 0.18f * hv));
            ui.image(Ui.CHEVRON, cx, y + h / 2 - 11, 22, 22, Colors.lerp(Colors.alpha(Colors.MUTED, 0.3f), hi, hv));
        }
        ui.pop();
        hit(ui, id, x, y, w, h, 0, action);
    }

    // ----------------------------------------------------------------- строка состояния

    private void drawStatusBar(Ui ui, float base) {
        float p = enter(0.3, 0.55);
        ui.push();
        ui.translate(0, 40 * (1 - p));
        ui.setAlpha(p * base);
        float x = LX - 20, y = 952, w = 520, h = 64;
        glass(ui, x, y, w, h, 22, 0.35f);

        int ping = ping();
        int pingColor = ping < 0 ? Colors.DIM : ping < 80 ? Colors.RIND : ping < 180 ? Colors.LAMP : Colors.MELON;
        double t = t();
        float pulse = animated() ? (float) ((t * 0.8) % 1.0) : 0;
        float cx = x + 32, cy = y + h / 2;
        ui.circle(cx, cy, 8 + 10 * pulse, Colors.alpha(pingColor, 0.35f * (1 - pulse)));
        ui.circle(cx, cy, 8, pingColor);
        ui.text(ping < 0 ? "— мс" : ping + " мс", cx + 22, cy, Font.TEXT, 21, Colors.SNOW, 0);

        ui.hairlineV(x + 160, y + 14, 1.5f, h - 28, Colors.alpha(acc(), 0.4f));
        ui.item(ICON_HEAD, x + 178, cy - 14, 28);
        int online = client.getNetworkHandler() == null ? 0 : client.getNetworkHandler().getPlayerList().size();
        ui.text(online + " в сети", x + 216, cy, Font.TEXT, 21, Colors.SNOW, 0);

        ui.hairlineV(x + 336, y + 14, 1.5f, h - 28, Colors.alpha(acc(), 0.4f));
        ui.item(ICON_CLOCK, x + 352, cy - 14, 28);
        ui.text(duration(SessionStats.sessionMillis()) + " в игре", x + 390, cy, Font.TEXT, 21, Colors.SNOW, 0);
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
        ui.scaleAt(0.94f + 0.06f * sp, CX + CW / 2, 520);
        ui.setAlpha(Anim.ease(pc) * base);

        // плашка игрока: только ранг, ник и подписка (всё косметика, на игру не влияет)
        drawPlate(ui, CX, 56, CW, 112);

        // прожектор сверху и подиум под игроком
        float mcx = CX + CW / 2, floorY = 772;
        double t = t();
        ui.glow(mcx, 470, 210, 340, Colors.alpha(acc(), 0.09f));
        ui.glow(mcx, floorY, 240, 50, Colors.alpha(acc(), 0.26f));
        // вращающееся пунктирное кольцо и расходящиеся волны
        ui.push();
        ui.translate(mcx, floorY);
        ui.m().scale(1, 0.24f);
        ui.m().rotate(animated() ? (float) (t * 0.35) : 0);
        ui.image(Ui.DASH_RING, -150, -150, 300, 300, Colors.alpha(acc(), 0.55f));
        ui.pop();
        ui.push();
        ui.translate(mcx, floorY);
        ui.m().scale(1, 0.24f);
        ui.ring(0, 0, 112, Colors.alpha(acc2(), 0.55f));
        ui.circle(0, 0, 108, Colors.alpha(acc(), 0.10f));
        ui.pop();
        for (int k = 0; k < 2; k++) {
            float ph = animated() ? (float) ((t * 0.45 + k * 0.5) % 1.0) : 0.3f + k * 0.3f;
            float rr = 80 + 140 * ph;
            ui.push();
            ui.translate(mcx, floorY);
            ui.m().scale(1, 0.24f);
            ui.ring(0, 0, rr, Colors.alpha(k == 0 ? acc2() : acc(), 0.45f * (1 - ph)));
            ui.pop();
        }
        // искорки поднимаются с подиума
        if (animated()) {
            for (int i = 0; i < 8; i++) {
                float r1 = hash(i * 7 + 100), r2 = hash(i * 7 + 101);
                float ph = (float) ((t * (0.25 + 0.2 * r2) + r1) % 1.0);
                float sx = mcx + (r1 - 0.5f) * 220, sy = floorY - 10 - ph * 260;
                float a = (float) Math.sin(ph * Math.PI);
                ui.image(Ui.STAR, sx - 6, sy - 6, 12, 12, Colors.alpha(i % 2 == 0 ? acc() : acc2(), 0.55f * a));
            }
        }

        // слоты брони
        drawSlot(ui, CX + 40, 262, "Шлем", EquipmentSlot.HEAD);
        drawSlot(ui, CX + 40, 522, "Поножи", EquipmentSlot.LEGS);
        drawSlot(ui, CX + CW - 40 - 108, 262, "Нагрудник", EquipmentSlot.CHEST);
        drawSlot(ui, CX + CW - 40 - 108, 522, "Ботинки", EquipmentSlot.FEET);

        // кнопки под моделью
        float by = 812;
        String[] ids = {"skin", "site", "hud"};
        String[] labels = {"Сменить скин", "Сайт сервера", "Свой HUD"};
        ItemStack[] icons = {new ItemStack(Items.LEATHER_CHESTPLATE), new ItemStack(Items.COMPASS), new ItemStack(Items.ITEM_FRAME)};
        Runnable[] acts = {
                () -> ConfirmLinkScreen.open(this, ArbuzikClient.SITE + "/cabinet.html", true),
                () -> ConfirmLinkScreen.open(this, ArbuzikClient.SITE, true),
                () -> open(new fun.arbuzikland.client.hud.HudEditorScreen(this)),
        };
        float bw = 196, bg = 16, bx0 = CX + CW / 2 - (bw * 3 + bg * 2) / 2;
        for (int i = 0; i < 3; i++) {
            float ip = enter(0.3 + 0.05 * i, 0.5);
            ui.push();
            ui.translate(0, 20 * (1 - ip));
            float a0 = ui.alpha();
            ui.setAlpha(a0 * ip);
            softButton(ui, ids[i], bx0 + i * (bw + bg), by, bw, 58, labels[i], icons[i], acts[i]);
            ui.setAlpha(a0);
            ui.pop();
        }
        ui.pop();
        ui.setAlpha(1);

        // сама модель (3D-элемент рисуется вне матрицы — передаём GUI-координаты)
        float alpha = Anim.ease(pc) * base;
        if (alpha > 0.6f && client.player != null) {
            float mx1 = CX + 170, my1 = 214, mx2 = CX + CW - 170, my2 = 776;
            int gx1 = ui.toGuiX(mx1), gy1 = ui.toGuiY(my1), gx2 = ui.toGuiX(mx2), gy2 = ui.toGuiY(my2);
            modelRectGui = new float[]{gx1, gy1, gx2, gy2};
            float idle = animated() && !draggingModel ? (float) Math.sin(t * 0.55) * 22 : 0;
            float yaw = yawSpring.update(modelYaw + idle);
            float mouseYn = (float) MathHelper.clamp((mouseY - (gy1 + (gy2 - gy1) * 0.25)) / 120.0, -1, 1);
            int size = Math.round((gy2 - gy1) / 2.6f * (0.94f + 0.06f * sp));
            drawPlayer(ui.ctx, gx1, gy1, gx2, gy2, size, yaw, mouseYn * 12, client.player);
        }
    }

    /** Плашка: слева ранг, в центре ник, справа подписка (если есть). */
    private void drawPlate(Ui ui, float x, float y, float w, float h) {
        glass(ui, x, y, w, h, 28, 0.6f);
        ui.glow(x + w / 2, y, 360, 90, Colors.alpha(acc(), 0.12f));
        float cy = y + h / 2;
        double t = t();

        // ранг
        String rank = ServerState.rank;
        int rc = ServerState.rankColor;
        float rw = ui.measure(rank.toUpperCase(), Font.DISPLAY, 18) + 64;
        float rx = x + 26;
        ui.shadow(rx, cy - 18, rw, 40, 18, Colors.alpha(rc, 0.25f));
        ui.roundV(rx, cy - 22, rw, 44, 14, Colors.lerp(0xFF1C1628, rc, 0.28f), Colors.lerp(0xFF1C1628, rc, 0.14f));
        ui.outlineV(rx, cy - 22, rw, 44, 14, 1.4f, Colors.alpha(rc, 0.95f), Colors.alpha(rc, 0.45f));
        ui.item(ICON_MELON, rx + 12, cy - 12, 24);
        ui.text(rank.toUpperCase(), rx + 44, cy, Font.DISPLAY, 18, Colors.lerp(rc, 0xFFFFFFFF, 0.35f), 0);

        // подписка
        String sub = ServerState.subscription;
        float sx2 = x + w - 26;
        float subW = 0;
        if (sub != null) {
            int sc = ServerState.subscriptionColor;
            subW = ui.measure(sub.toUpperCase(), Font.DISPLAY, 18) + 64;
            float sx = sx2 - subW;
            float shine = animated() ? (float) (0.5 + 0.5 * Math.sin(t * 2.2)) : 0.5f;
            ui.shadow(sx, cy - 18, subW, 40, 18, Colors.alpha(sc, 0.2f + 0.15f * shine));
            ui.roundGradientH(sx, cy - 22, subW, 44, 14, Colors.lerp(sc, Colors.MELON, 0.35f), sc);
            ui.roundV(sx + 2, cy - 20, subW - 4, 20, 12, 0x30FFFFFF, 0x00FFFFFF);
            ui.outlineV(sx, cy - 22, subW, 44, 14, 1.4f, 0x99FFFFFF, 0x22FFFFFF);
            ui.image(Ui.STAR, sx + 12, cy - 11, 22, 22, 0xFFFFFFFF);
            ui.text(sub.toUpperCase(), sx + 42, cy, Font.DISPLAY, 18, 0xFFFFFFFF, 0);
        }

        // ник по центру свободного места, ужимается если длинный; под ником — тонкая подсветка
        String name = client.getSession().getUsername();
        float left = rx + rw + 18, right = sx2 - subW - 18;
        int size = 34;
        while (size > 20 && ui.measure(name, Font.DISPLAY, size) > right - left) size -= 2;
        ui.text(name, (left + right) / 2, cy - 4, Font.DISPLAY, size, Colors.SNOW, 0.5f);
        float nw = Math.min(right - left, ui.measure(name, Font.DISPLAY, size) + 40);
        ui.hairline((left + right) / 2 - nw / 2, cy + 24, nw, 2, Colors.alpha(acc(), 0.7f));
    }

    private void drawSlot(Ui ui, float x, float y, String label, EquipmentSlot slot) {
        ItemStack st = client.player == null ? ItemStack.EMPTY : client.player.getEquippedStack(slot);
        boolean has = !st.isEmpty();
        String id = "slot_" + label;
        float hv = hov(id);
        ui.push();
        ui.scaleAt(1 + 0.04f * hv, x + 54, y + 54);
        ui.shadow(x, y + 8, 108, 108, 22, has ? Colors.alpha(acc(), 0.10f + 0.18f * hv) : 0x66060210);
        ui.roundV(x, y, 108, 108, 22, Colors.alpha(Colors.lerp(tint(), 0xFFFFFFFF, 0.04f + 0.04f * hv), 0.88f), Colors.alpha(Colors.lerp(tint(), 0xFF0B0812, 0.4f), 0.92f));
        int edge = has ? acc() : 0xFFFFECDC;
        ui.outlineV(x, y, 108, 108, 22, 1.5f, Colors.alpha(edge, has ? 0.85f : 0.20f + 0.3f * hv), Colors.alpha(has ? acc2() : edge, has ? 0.30f : 0.06f));
        // уголки-«скобки», как прицел: слот выглядит деталью брони
        if (has || hv > 0.01f) {
            int cc = Colors.alpha(has ? acc() : 0xFFFFECDC, has ? 0.9f : 0.4f * hv);
            float k = 12, o = -5;
            ui.rect(x + o, y + o, k, 2, cc);
            ui.rect(x + o, y + o, 2, k, cc);
            ui.rect(x + 108 - o - k, y + o, k, 2, cc);
            ui.rect(x + 108 - o - 2, y + o, 2, k, cc);
            ui.rect(x + o, y + 108 - o - 2, k, 2, cc);
            ui.rect(x + o, y + 108 - o - k, 2, k, cc);
            ui.rect(x + 108 - o - k, y + 108 - o - 2, k, 2, cc);
            ui.rect(x + 108 - o - 2, y + 108 - o - k, 2, k, cc);
        }
        if (has) {
            ui.glow(x + 54, y + 54, 58, 58, Colors.alpha(acc(), 0.20f));
            ui.item(st, x + 22, y + 22, 64);
            if (st.isDamaged()) {
                float frac = st.getItemBarStep() / 13f;
                ui.round(x + 22, y + 92, 64, 5, 2.5f, 0x66000000);
                ui.round(x + 22, y + 92, 64 * frac, 5, 2.5f, 0xFF000000 | st.getItemBarColor());
            }
        } else {
            ui.image(Ui.DIAMOND, x + 38, y + 38, 32, 32, Colors.alpha(Colors.DIM, 0.35f));
        }
        float lw = ui.measure(label, Font.TEXT, 17) + 28;
        ui.round(x + 54 - lw / 2, y + 116, lw, 32, 16, 0xF0201A2C);
        ui.outline(x + 54 - lw / 2, y + 116, lw, 32, 16, 1.2f, Colors.alpha(has ? acc() : Colors.DIM, 0.55f));
        ui.text(label, x + 54, y + 132, Font.TEXT, 17, Colors.SNOW, 0.5f);
        ui.pop();
        hit(ui, id, x, y, 108, 108, 0, null);
    }

    private void softButton(Ui ui, String id, float x, float y, float w, float h, String label, ItemStack icon, Runnable action) {
        float hv = hov(id), pr = prs(id);
        ui.push();
        ui.scaleAt(1 + 0.02f * hv - 0.04f * pr, x + w / 2, y + h / 2);
        if (hv > 0.01f) ui.shadow(x, y + 6, w, h, 22, Colors.alpha(acc(), 0.22f * hv));
        ui.roundV(x, y, w, h, 18, Colors.alpha(Colors.lerp(tint(), acc(), 0.06f + 0.14f * hv), 0.92f), Colors.alpha(Colors.lerp(tint(), 0xFF0B0812, 0.35f), 0.92f));
        ui.outlineV(x, y, w, h, 18, 1.3f, Colors.alpha(acc(), 0.30f + 0.6f * hv), Colors.alpha(acc2(), 0.08f + 0.35f * hv));
        ui.item(icon, x + 16, y + h / 2 - 13 - 2 * hv, 26);
        ui.text(label, x + 52, y + h / 2, Font.TEXT, 18, Colors.SNOW, 0);
        ui.pop();
        hit(ui, id, x, y, w, h, 0, action);
    }

    /** Как InventoryScreen.drawEntity, но с произвольным поворотом (вращение мышью и «дыхание»). */
    private static void drawPlayer(DrawContext ctx, int x1, int y1, int x2, int y2, int size, float yawDeg, float pitchDeg, LivingEntity entity) {
        Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf cam = new Quaternionf().rotateX(pitchDeg * 0.5f * MathHelper.RADIANS_PER_DEGREE);
        rot.mul(cam);
        EntityRenderManager mgr = MinecraftClient().getEntityRenderDispatcher();
        @SuppressWarnings("unchecked")
        EntityRenderer<? super LivingEntity, ?> renderer = mgr.getRenderer(entity);
        EntityRenderState state = renderer.getAndUpdateRenderState(entity, 1.0F);
        state.light = 15728880;
        state.shadowPieces.clear();
        state.outlineColor = 0;
        if (state instanceof LivingEntityRenderState ls) {
            ls.bodyYaw = 180.0F + yawDeg;
            ls.relativeHeadYaw = MathHelper.clamp(yawDeg * 0.15f, -20, 20);
            ls.pitch = ls.pose != EntityPose.GLIDING ? -pitchDeg : 0;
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

    // ----------------------------------------------------------------- правая колонка

    private void drawRight(Ui ui, float base) {
        float y = 56;
        y = card(ui, 0, y, 318, base, this::drawSession) + 18;
        y = card(ui, 1, y, 236, base, this::drawQuests) + 18;
        y = card(ui, 2, y, 134, base, this::drawRewardOrVote) + 18;
        card(ui, 3, y, 1016 - y, base, this::drawWipe);
    }

    private interface CardBody {
        void draw(Ui ui, float x, float y, float w, float h);
    }

    private float card(Ui ui, int index, float y, float h, float base, CardBody body) {
        float p = enter(0.1 + 0.07 * index, 0.6);
        ui.push();
        ui.translate(70 * (1 - p), 0);
        ui.setAlpha(p * base);
        boolean highlight = index == 2;
        if (highlight) {
            // выделенная карточка: тёплое стекло, контур второго цвета «переливается»
            double t = t();
            float shimmer = animated() ? (float) (0.5 + 0.5 * Math.sin(t * 2.0)) : 0.5f;
            ui.shadow(RX, y + 14, RW, h, 40, Colors.alpha(acc2(), 0.20f + 0.08f * shimmer));
            ui.roundV(RX, y, RW, h, 26, Colors.alpha(Colors.lerp(tint(), acc2(), 0.16f), 0.92f), Colors.alpha(Colors.lerp(tint(), 0xFF0B0812, 0.4f), 0.92f));
            ui.outlineV(RX + 1.5f, y + 1.5f, RW - 3, h - 3, 24.5f, 1.2f, 0x30FFFFFF, 0x00FFFFFF);
            ui.outlineV(RX, y, RW, h, 26, 2f, Colors.alpha(acc2(), 0.65f + 0.35f * shimmer), Colors.alpha(acc(), 0.25f + 0.35f * (1 - shimmer)));
            ui.glow(RX + RW - 60, y + 10, 140, 60, Colors.alpha(acc2(), 0.12f + 0.08f * shimmer));
        } else {
            glass(ui, RX, y, RW, h, 26, 0.5f);
        }
        body.draw(ui, RX, y, RW, h);
        ui.pop();
        ui.setAlpha(1);
        return y + h;
    }

    private void cardTitle(Ui ui, float x, float y, String title, ItemStack icon, int color) {
        ui.glow(x + 50, y + 48, 40, 40, Colors.alpha(color, 0.25f));
        ui.circle(x + 50, y + 48, 27, Colors.lerp(0xFF221A2E, color, 0.24f));
        ui.ring(x + 50, y + 48, 27, Colors.alpha(color, 0.6f));
        ui.item(icon, x + 32, y + 30, 36);
        ui.text(title, x + 94, y + 48, Font.DISPLAY, 22, Colors.SNOW, 0);
        ui.hairline(x + 24, y + 90, RW - 48, 1.5f, Colors.alpha(acc(), 0.30f));
    }

    private void drawSession(Ui ui, float x, float y, float w, float h) {
        cardTitle(ui, x, y, "За эту сессию", ICON_BOOK, Colors.LAMP);
        SessionStats.Snapshot s = SessionStats.session();
        String[] labels = {"Победы", "Смерти", "Добыто", "Пройдено"};
        ItemStack[] icons = {ICON_SWORD, ICON_BONE, ICON_PICK, ICON_BOOTS};
        int[] colors = {Colors.MELON, Colors.MUTED, Colors.FROST, Colors.RIND};
        String[] values = new String[4];
        if (s == null) {
            for (int i = 0; i < 4; i++) values[i] = "…";
        } else {
            values[0] = fmt((long) cMobs.get(s.mobKills() + s.playerKills()));
            values[1] = fmt((long) cDeaths.get(s.deaths()));
            values[2] = fmt((long) cMined.get(s.mined()));
            double m = cDist.get(s.distanceCm() / 100.0);
            values[3] = m >= 1000 ? String.format("%.1f км", m / 1000.0).replace('.', ',') : Math.round(m) + " м";
        }
        float tw = (w - 48 - 14) / 2, th = 92;
        for (int i = 0; i < 4; i++) {
            float tx = x + 24 + (i % 2) * (tw + 14), ty = y + 108 + (i / 2) * (th + 12);
            String id = "stat" + i;
            float hv = hov(id);
            ui.roundV(tx, ty, tw, th, 18, Colors.alpha(Colors.lerp(0xFF221B30, colors[i], 0.05f + 0.08f * hv), 0.95f), 0xF0191423);
            ui.outlineV(tx, ty, tw, th, 18, 1.3f, Colors.alpha(colors[i], 0.22f + 0.5f * hv), Colors.alpha(colors[i], 0.04f + 0.15f * hv));
            ui.glow(tx + 34, ty + th / 2, 30, 30, Colors.alpha(colors[i], 0.12f + 0.12f * hv));
            ui.item(icons[i], tx + 16, ty + th / 2 - 18 - 4 * hv, 36);
            ui.text(labels[i], tx + 66, ty + 30, Font.TEXT, 16, Colors.MUTED, 0);
            ui.text(values[i], tx + 66, ty + 62, Font.DISPLAY, 24, colors[i] == Colors.MUTED ? Colors.SNOW : colors[i], 0);
            hit(ui, id, tx, ty, tw, th, 0, null);
        }
    }

    private void drawQuests(Ui ui, float x, float y, float w, float h) {
        cardTitle(ui, x, y, "Задания дня", ICON_GLISTER, Colors.RIND);
        List<ServerState.Quest> qs = ServerState.quests;
        if (qs == null || qs.isEmpty()) {
            double t = t();
            float bob = animated() ? (float) Math.sin(t * 2.2) * 5 : 0;
            ui.glow(x + w / 2, y + 152, 120, 50, Colors.alpha(Colors.RIND, 0.10f));
            ui.item(ICON_MELON, x + w / 2 - 20, y + 116 + bob, 40);
            ui.text("Задания скоро появятся", x + w / 2, y + 182, Font.TEXT, 19, Colors.MUTED, 0.5f);
            ui.text("Арбузы уже придумывают их для тебя", x + w / 2, y + 208, Font.TEXT, 15, Colors.DIM, 0.5f);
            return;
        }
        float qy = y + 106;
        double t = t();
        for (ServerState.Quest q : qs) {
            float frac = MathHelper.clamp(q.progress() / (float) q.goal(), 0, 1);
            boolean done = frac >= 1;
            ItemStack icon = icon(q.icon(), ICON_MELON);
            ui.item(icon, x + 26, qy, 30);
            ui.text(q.title(), x + 68, qy + 9, Font.TEXT, 17, done ? Colors.RIND : Colors.SNOW, 0);
            ui.text(done ? "готово" : q.progress() + "/" + q.goal(), x + w - 26, qy + 9, Font.TEXT, 16, done ? Colors.RIND : Colors.MUTED, 1);
            float bw = w - 68 - 26;
            float fill = frac * enter(0.4, 0.9);
            ui.round(x + 68, qy + 24, bw, 8, 4, 0xFF2A2236);
            ui.outline(x + 68, qy + 24, bw, 8, 4, 1f, 0x14FFFFFF);
            if (fill > 0) {
                float fw = Math.max(8, bw * fill);
                ui.shadow(x + 68, qy + 24, fw, 8, 8, Colors.alpha(done ? Colors.RIND : acc(), 0.35f));
                ui.roundGradientH(x + 68, qy + 24, fw, 8, 4, done ? Colors.RIND_DEEP : acc(), done ? Colors.RIND : acc2());
                // бегущий блик на незавершённой полоске
                if (!done && animated()) {
                    float sx = x + 68 + fw * (float) ((t * 0.6) % 1.0);
                    ui.glow(sx, qy + 28, 18, 6, 0x66FFFFFF);
                }
            }
            qy += 42;
        }
    }

    private void drawRewardOrVote(Ui ui, float x, float y, float w, float h) {
        ServerState.Reward r = ServerState.reward;
        double t = t();
        float bob = animated() ? (float) Math.sin(t * 2.0) * 4 : 0;
        ui.glow(x + 64, y + h / 2, 64, 64, Colors.alpha(acc2(), 0.30f));
        // лучи вокруг награды медленно вращаются
        ui.imageRotated(Ui.STAR, x + 62, y + h / 2, 96, animated() ? (float) (t * 0.4) : 0, Colors.alpha(acc2(), 0.18f));
        if (r != null) {
            ui.item(icon(r.icon(), ICON_EMERALD), x + 32, y + h / 2 - 30 + bob, 60);
            ui.text("Следующая награда", x + 116, y + h / 2 - 16, Font.DISPLAY, 21, Colors.SNOW, 0);
            long left = r.readyAt() - System.currentTimeMillis();
            ui.text(left <= 0 ? "Готова! Забери в меню сервера" : "через " + countdown(left), x + 116, y + h / 2 + 20, Font.TEXT, 19, Colors.lerp(acc2(), Colors.SNOW, 0.2f), 0);
            return;
        }
        // Наград пока нет — показываем голосование за продление сезона (данные API бэкенда).
        ui.item(ICON_EMERALD, x + 32, y + h / 2 - 30 + bob, 60);
        ui.text("Голосование за сезон", x + 116, y + h / 2 - 16, Font.DISPLAY, 21, Colors.SNOW, 0);
        String line;
        if (ServerState.wipeAt == 0) line = "Продли сезон в лаунчере";
        else if (ServerState.voteOpen) line = "Открыто! Голосуй в лаунчере";
        else if (ServerState.voteOpensAt > System.currentTimeMillis()) line = "откроется через " + countdown(ServerState.voteOpensAt - System.currentTimeMillis());
        else line = "Голосование закрыто";
        ui.text(line, x + 116, y + h / 2 + 20, Font.TEXT, 18, Colors.lerp(acc2(), Colors.SNOW, 0.2f), 0);
    }

    private void drawWipe(Ui ui, float x, float y, float w, float h) {
        double t = t();
        float cy = y + h / 2;
        // «часы» вайпа: кольцо прогресса сезона вокруг часов
        float ccx = x + 72, ccy = cy;
        ui.glow(ccx, ccy, 70, 70, Colors.alpha(acc(), 0.14f));
        ui.circle(ccx, ccy, 44, 0xFF241C32);
        ui.ring(ccx, ccy, 34, Colors.alpha(acc(), 0.25f));
        long now = System.currentTimeMillis();
        float frac = 0;
        if (ServerState.wipeAt > 0) {
            long start = ServerState.seasonStartAt > 0 ? ServerState.seasonStartAt : ServerState.wipeAt - 30L * 86_400_000L;
            frac = MathHelper.clamp((now - start) / (float) Math.max(1, ServerState.wipeAt - start), 0, 1);
        }
        float shown = frac * enter(0.35, 1.0);
        int dots = 28;
        int lit = Math.round(shown * dots);
        for (int i = 0; i < dots; i++) {
            double ang = -Math.PI / 2 + Math.PI * 2 * i / dots;
            boolean on = i < lit;
            float dx = (float) Math.cos(ang) * 44, dy = (float) Math.sin(ang) * 44;
            int c = on ? Colors.lerp(Colors.RIND, acc(), i / (float) dots) : 0x40FFFFFF;
            if (on && i == lit - 1) ui.glow(ccx + dx, ccy + dy, 14, 14, Colors.alpha(acc(), 0.8f));
            ui.circle(ccx + dx, ccy + dy, on ? 4.2f : 3f, c);
        }
        float tick = animated() ? (float) Math.sin(t * Math.PI) * 0.12f : 0;
        ui.push();
        ui.translate(ccx, ccy);
        ui.m().rotate(tick);
        ui.item(ICON_CLOCK, -20, -20, 40);
        ui.pop();

        ui.text("До вайпа", x + 140, cy - 42, Font.TEXT, 19, Colors.MUTED, 0);
        if (ServerState.wipeAt > 0) {
            long left = ServerState.wipeAt - now;
            ui.text(left > 0 ? countdown(left) : "уже скоро!", x + 140, cy, Font.DISPLAY, 38, Colors.SNOW, 0);
            ui.text("Постройки уйдут, дружба останется", x + 140, cy + 42, Font.TEXT, 16, Colors.DIM, 0);
        } else {
            ui.text("уточняем…", x + 140, cy, Font.DISPLAY, 34, Colors.SNOW, 0);
            ui.text("Дата появится чуть позже", x + 140, cy + 42, Font.TEXT, 16, Colors.DIM, 0);
        }
    }

    // ----------------------------------------------------------------- подсказки

    private void drawHints(Ui ui, float base) {
        float p = enter(0.35, 0.55);
        ui.push();
        ui.translate(0, 40 * (1 - p));
        ui.setAlpha(p * base);
        String[][] keys = {{"Esc", "Продолжить"}, {"↑↓", "Меню"}, {"F5", "Вид"}, {"F2", "Скриншот"}};
        float total = 0;
        float[] widths = new float[keys.length];
        for (int i = 0; i < keys.length; i++) {
            widths[i] = keyW(ui, keys[i][0]) + 10 + ui.measure(keys[i][1], Font.TEXT, 19);
            total += widths[i];
        }
        total += 30 * (keys.length - 1) + 40;
        float x = CX + CW / 2 - total / 2, y = 952, h = 64;
        glass(ui, x, y, total, h, 22, 0.35f);
        float kx = x + 20;
        for (int i = 0; i < keys.length; i++) {
            float kw = keyW(ui, keys[i][0]);
            ui.roundV(kx, y + 16, kw, 32, 9, 0xFF2E2640, 0xFF221C30);
            ui.outlineV(kx, y + 16, kw, 32, 9, 1.2f, Colors.alpha(acc(), 0.55f), Colors.alpha(acc(), 0.15f));
            ui.rect(kx + 4, y + 45, kw - 8, 2, Colors.alpha(acc(), 0.25f));
            if (keys[i][0].equals("↑↓")) {
                ui.imageRotated(Ui.CHEVRON, kx + kw / 2 - 7, y + 32, 16, (float) -Math.PI / 2, soft());
                ui.imageRotated(Ui.CHEVRON, kx + kw / 2 + 7, y + 32, 16, (float) Math.PI / 2, soft());
            } else {
                ui.text(keys[i][0], kx + kw / 2, y + 32, Font.TEXT, 17, soft(), 0.5f);
            }
            ui.text(keys[i][1], kx + kw + 10, y + 32, Font.TEXT, 19, Colors.SNOW, 0);
            kx += widths[i] + 30;
        }
        ui.pop();
        ui.setAlpha(1);
    }

    private static float keyW(Ui ui, String key) {
        return key.equals("↑↓") ? 44 : ui.measure(key, Font.TEXT, 17) + 22;
    }

    // ----------------------------------------------------------------- диалог выхода

    private static final String[] EXIT_IDS = {"ex_reconnect", "ex_stay", "ex_quit"};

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
        ui.item(ICON_EXIT, 960 - 24, y + 30, 48);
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

    // ----------------------------------------------------------------- форматирование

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

    private static String plural(long n, String one, String few, String many) {
        long a = Math.abs(n) % 100, b = a % 10;
        if (a > 10 && a < 20) return many;
        if (b == 1) return one;
        if (b >= 2 && b <= 4) return few;
        return many;
    }
}
