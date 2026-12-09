package fun.arbuzikland.client.screen;

import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.ServerState;
import fun.arbuzikland.client.data.SessionStats;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.cursor.StandardCursors;
import net.minecraft.client.gui.screen.ConfirmLinkScreen;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.StatsScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.advancement.AdvancementsScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.multiplayer.SocialInteractionsScreen;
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
    private static final ItemStack ICON_PLAYERS = new ItemStack(Items.CAKE);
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

    private static final String[] TIPS_NO_ARMOR = {
            "Надень броню — арбузы любят, когда ты цел",
            "Без брони даже курица опасна. Почти",
    };
    private static final String[] TIPS_ARMOR = {
            "Выглядишь грозно. Арбузы впечатлены",
            "Броня блестит — можно и в приключения",
    };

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

    private final int tipSeed = (int) (System.nanoTime() & 0xFF);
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
        boolean on = id.equals(hovered) && closingAt < 0;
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
        ui.gradientV(x, y, w, h, 0x8C17121F, 0xE617121F);
        double t = t();
        // тёплые пятна света: фонарь снизу слева, арбуз сверху справа, сумерки по центру
        float breathe = (float) (0.5 + 0.5 * Math.sin(t * 0.8));
        ui.glow(140, 1040, 760, 520, Colors.alpha(Colors.LAMP, 0.16f + 0.04f * breathe));
        ui.glow(1800, 40, 700, 460, Colors.alpha(Colors.MELON, 0.12f + 0.03f * (1 - breathe)));
        ui.glow(960, 560, 620, 420, Colors.alpha(Colors.DUSK, 0.35f));
        if (animated()) drawParticles(ui, x, y, w, h, t);
        ui.setAlpha(1);
    }

    /** Падающие арбузные семечки и снежинки (как снег на сайте). */
    private void drawParticles(Ui ui, float x0, float y0, float w, float h, double t) {
        for (int i = 0; i < 34; i++) {
            float r1 = hash(i * 3 + 1), r2 = hash(i * 3 + 2), r3 = hash(i * 3 + 3);
            boolean seed = i % 3 == 0;
            float speed = seed ? 26 + 20 * r2 : 18 + 26 * r2;
            float size = seed ? 10 + 6 * r3 : 7 + 9 * r3;
            float px = x0 + r1 * w + (float) Math.sin(t * (0.4 + r3 * 0.6) + i) * (18 + 20 * r2);
            float py = y0 - 40 + (float) ((r3 * (h + 80) + t * speed) % (h + 80));
            float fade = MathHelper.clamp(Math.min(py - y0 + 40, y0 + h + 40 - py) / 160f, 0, 1);
            if (seed) {
                ui.imageRotated(Ui.SEED, px, py, size, (float) (t * (0.6 + r1) + i), Colors.alpha(Colors.SEED, 0.55f * fade));
            } else {
                ui.imageRotated(Ui.SPARK, px, py, size, (float) (t * 0.3 * (r1 - 0.5)), Colors.alpha(Colors.FROST, (0.14f + 0.18f * r2) * fade));
            }
        }
    }

    private static float hash(int n) {
        int x = n * 374761393 + 668265263;
        x = (x ^ (x >>> 13)) * 1274126177;
        return ((x ^ (x >>> 16)) & 0xFFFFFF) / (float) 0x1000000;
    }

    // ----------------------------------------------------------------- левая панель

    private void drawLeft(Ui ui, float base) {
        float p = enter(0.02, 0.6);
        ui.push();
        ui.translate(-70 * (1 - p), 0);
        ui.setAlpha(p * base);

        ui.shadow(LX, LY + 18, LW, LH, 46, 0x99060210);
        ui.panel(LX, LY, LW, LH, 28, Colors.GLASS, Colors.LINE_2, 1.5f);
        // мягкий тёплый блик в шапке
        ui.glow(LX + LW / 2, LY + 40, 300, 120, Colors.alpha(Colors.LAMP, 0.08f));

        // логотип: долька арбуза покачивается
        double t = t();
        float wob = animated() ? (float) Math.sin(t * 1.6) * 0.06f : 0;
        float bob = animated() ? (float) Math.sin(t * 2.1) * 3 : 0;
        ui.imageRotated(Ui.LOGO, LX + 84, LY + 86 + bob, 92, wob, 0xFFFFFFFF);
        ui.text("Arbuzik", LX + 146, LY + 70, Font.DISPLAY, 38, Colors.SNOW, 0);
        ui.text("Land", LX + 146, LY + 114, Font.DISPLAY, 38, Colors.LAMP, 0);
        float landW = ui.measure("Land", Font.DISPLAY, 38);
        ui.round(LX + 146 + landW + 14, LY + 100, 92, 28, 14, Colors.alpha(Colors.RIND, 0.16f));
        ui.text(season(), LX + 146 + landW + 60, LY + 114, Font.TEXT, 15, Colors.RIND, 0.5f);

        // разделитель
        ui.rect(LX + 34, LY + 158, LW - 68, 1, Colors.LINE);

        // «Продолжить» — главная кнопка, градиент арбуз → фонарь, как «Играть» в лаунчере
        float py = LY + 182;
        float pi = enter(0.1, 0.55);
        ui.push();
        ui.translate(-30 * (1 - pi), 0);
        ui.setAlpha(pi * base);
        primaryButton(ui, "continue", LX + 24, py, LW - 48, 84, "Продолжить", this::resume);
        ui.pop();

        // пункты меню
        String[] ids = {"adv", "stats", "players", "video", "options", "anim"};
        String[] labels = {"Достижения", "Статистика", "Игроки онлайн", "Графика и FPS", "Настройки", "Анимации"};
        ItemStack[] icons = {ICON_ADV, ICON_STATS, ICON_PLAYERS, ICON_VIDEO, ICON_OPTIONS, ICON_ANIM};
        Runnable[] actions = {
                () -> open(new AdvancementsScreen(client.player.networkHandler.getAdvancementHandler(), this)),
                () -> open(new StatsScreen(this, client.player.getStatHandler())),
                () -> open(new SocialInteractionsScreen(this)),
                () -> open(new VideoOptionsScreen(this, client, client.options)),
                () -> open(new OptionsScreen(this, client.options)),
                () -> {
                    ClientConfig.get().animations = !ClientConfig.get().animations;
                    ClientConfig.save();
                },
        };
        float y = py + 84 + 22;
        for (int i = 0; i < ids.length; i++) {
            float ip = enter(0.14 + 0.045 * i, 0.5);
            ui.push();
            ui.translate(-26 * (1 - ip), 0);
            ui.setAlpha(ip * base);
            menuItem(ui, ids[i], LX + 24, y, LW - 48, 64, labels[i], icons[i], actions[i], false, i == 5);
            ui.pop();
            y += 70;
        }

        // разделитель с ромбиком
        float sy = LY + LH - 108;
        ui.setAlpha(p * base);
        ui.rect(LX + 40, sy, LW / 2 - 60, 1, Colors.LINE_2);
        ui.rect(LX + LW / 2 + 20, sy, LW / 2 - 60, 1, Colors.LINE_2);
        ui.image(Ui.DIAMOND, LX + LW / 2 - 9, sy - 9, 18, 18, Colors.alpha(Colors.MELON, 0.8f));

        float ep = enter(0.42, 0.5);
        ui.push();
        ui.translate(-26 * (1 - ep), 0);
        ui.setAlpha(ep * base);
        menuItem(ui, "exit", LX + 24, LY + LH - 84, LW - 48, 64, "Выход", ICON_EXIT, () -> setExit(true), true, false);
        ui.pop();

        ui.pop();
        ui.setAlpha(1);
    }

    private String season() {
        int s = ServerState.season;
        return s > 0 ? "сезон " + s : "1.21.11";
    }

    private void primaryButton(Ui ui, String id, float x, float y, float w, float h, String label, Runnable action) {
        float hv = hov(id), pr = prs(id);
        double t = t();
        float breathe = animated() ? (float) (0.5 + 0.5 * Math.sin(t * 2.4)) : 0.5f;
        float a = ui.alpha();
        ui.push();
        ui.scaleAt(1 + 0.015f * hv - 0.03f * pr, x + w / 2, y + h / 2);
        // свечение под кнопкой «дышит»
        ui.shadow(x + 10, y + 16, w - 20, h - 10, 34 + 8 * hv, Colors.alpha(Colors.MELON, (0.30f + 0.16f * breathe + 0.18f * hv)));
        ui.roundGradientH(x, y, w, h, 24, Colors.lerp(Colors.MELON, 0xFFFF6F7F, hv), Colors.lerp(Colors.LAMP, Colors.LAMP_SOFT, hv));
        // стеклянный блик сверху
        ui.round(x + 3, y + 3, w - 6, h * 0.48f, 21, 0x1FFFFFFF);
        // пробегающий блик каждые 4 секунды
        if (animated()) {
            float sweep = (float) ((t % 4.0) / 1.1);
            if (sweep < 1) {
                float sx = x - 120 + (w + 240) * Anim.easeInOut(sweep);
                ui.ctx.enableScissor(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h));
                ui.glow(sx, y + h / 2, 70, h * 0.9f, 0x40FFFFFF);
                ui.ctx.disableScissor();
            }
        }
        // значок и подпись
        float ix = x + 36 + 4 * hv;
        ui.round(ix - 4, y + h / 2 - 25, 50, 50, 16, 0x33FFFFFF);
        ui.image(Ui.PLAY, ix + 6, y + h / 2 - 14, 28, 28, 0xFFFFFFFF);
        ui.text("ПРОДОЛЖИТЬ", ix + 70 + 6 * hv, y + h / 2, Font.DISPLAY, 27, 0xFFFFFFFF, 0);
        ui.pop();
        ui.setAlpha(a);
        hit(ui, id, x, y, w, h, 0, action);
    }

    private void menuItem(Ui ui, String id, float x, float y, float w, float h, String label, ItemStack icon, Runnable action, boolean danger, boolean toggle) {
        float hv = hov(id), pr = prs(id);
        ui.push();
        ui.scaleAt(1 - 0.02f * pr, x + w / 2, y + h / 2);
        // подсветка строки при наведении
        ui.round(x, y, w, h, 18, Colors.alpha(danger ? Colors.MELON : 0xFFFFECDC, 0.075f * hv));
        // акцентная полоска слева вырастает
        float bar = h * 0.5f * hv;
        if (bar > 1) ui.round(x + 2, y + h / 2 - bar / 2, 4, bar, 2, danger ? Colors.MELON : Colors.LAMP);
        // плитка-иконка
        float tx = x + 14 + 6 * hv, ty = y + (h - 48) / 2;
        ui.panel(tx, ty, 48, 48, 14, Colors.lerp(0xFF221B30, danger ? 0xFF3A1E2A : 0xFF2E2440, hv), Colors.alpha(danger ? Colors.MELON : Colors.LAMP, 0.10f + 0.35f * hv), 1.5f);
        float bounce = (float) Math.sin(hv * Math.PI) * -3;
        ui.item(icon, tx + 8, ty + 8 + bounce, 32);
        int textColor = danger ? Colors.lerp(Colors.MELON, 0xFFFF8090, hv) : Colors.lerp(Colors.SNOW, 0xFFFFFFFF, hv);
        String text = toggle ? label + (ClientConfig.get().animations ? ": вкл" : ": выкл") : label;
        ui.text(text, tx + 66 + 4 * hv, y + h / 2, Font.TEXT, 24, textColor, 0);

        if (toggle) {
            float on = animated() ? animToggle.update(ClientConfig.get().animations ? 1 : 0) : (ClientConfig.get().animations ? 1 : 0);
            if (!animated()) animToggle.snap(on);
            float sw = 64, sh = 34, sx = x + w - sw - 14, sy = y + (h - sh) / 2;
            ui.round(sx, sy, sw, sh, 17, Colors.lerp(0xFF3A3346, Colors.RIND_DEEP, on));
            if (on > 0.01f) ui.shadow(sx + 4, sy + 4, sw - 8, sh - 8, 14, Colors.alpha(Colors.RIND, 0.35f * on));
            float kx = sx + 4 + (sw - 34) * on;
            ui.circle(kx + 13, sy + sh / 2, 13 + 1.5f * hv, 0xFFFFF6EC);
        } else if (!danger) {
            ui.image(Ui.CHEVRON, x + w - 40 + 6 * hv, y + h / 2 - 11, 22, 22, Colors.alpha(Colors.MUTED, 0.25f + 0.6f * hv));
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
        ui.shadow(x, y + 10, w, h, 30, 0x80060210);
        ui.panel(x, y, w, h, 22, Colors.GLASS_2, Colors.LINE, 1.5f);

        int ping = ping();
        int pingColor = ping < 0 ? Colors.DIM : ping < 80 ? Colors.RIND : ping < 180 ? Colors.LAMP : Colors.MELON;
        double t = t();
        float pulse = animated() ? (float) ((t * 0.8) % 1.0) : 0;
        float cx = x + 32, cy = y + h / 2;
        ui.circle(cx, cy, 8 + 10 * pulse, Colors.alpha(pingColor, 0.35f * (1 - pulse)));
        ui.circle(cx, cy, 8, pingColor);
        ui.text(ping < 0 ? "— мс" : ping + " мс", cx + 22, cy, Font.TEXT, 21, Colors.SNOW, 0);

        ui.rect(x + 160, y + 18, 1.5f, h - 36, Colors.LINE_2);
        ui.item(ICON_HEAD, x + 178, cy - 14, 28);
        int online = client.getNetworkHandler() == null ? 0 : client.getNetworkHandler().getPlayerList().size();
        ui.text(online + " " + plural(online, "в сети", "в сети", "в сети"), x + 216, cy, Font.TEXT, 21, Colors.SNOW, 0);

        ui.rect(x + 336, y + 18, 1.5f, h - 36, Colors.LINE_2);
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

        // карточка игрока
        float y = 56, h = 236;
        ui.shadow(CX, y + 16, CW, h, 44, 0x8C060210);
        ui.panel(CX, y, CW, h, 28, Colors.GLASS, Colors.LINE_2, 1.5f);
        ui.glow(CX + CW / 2, y, 360, 110, Colors.alpha(Colors.MELON, 0.10f));
        String name = client.getSession().getUsername();
        ui.text(name, CX + CW / 2, y + 54, Font.DISPLAY, 36, Colors.SNOW, 0.5f);

        // плашка-статус: честно, без донат-рангов
        String tag = "Житель Арбузленда";
        float tw = ui.measure(tag, Font.TEXT, 19) + 64;
        float tagX = CX + CW / 2 - tw / 2;
        ui.panel(tagX, y + 88, tw, 40, 20, 0xFF2A2138, Colors.alpha(Colors.RIND, 0.45f), 1.5f);
        ui.item(ICON_MELON, tagX + 12, y + 96, 24);
        ui.text(tag, tagX + 42, y + 108, Font.TEXT, 19, Colors.SNOW, 0);

        // фишки: броня, здоровье, уровень
        LivingEntity pl = client.player;
        int armor = pl == null ? 0 : pl.getArmor();
        int hp = pl == null ? 20 : MathHelper.ceil(pl.getHealth());
        int lvl = client.player == null ? 0 : client.player.experienceLevel;
        String[] chips = {"Броня " + armor, "Здоровье " + hp, "Уровень " + lvl};
        int[] chipColor = {Colors.FROST, Colors.MELON, Colors.RIND};
        float cw = 178, gap = 14, cx0 = CX + CW / 2 - (cw * 3 + gap * 2) / 2;
        for (int i = 0; i < 3; i++) {
            float cx = cx0 + i * (cw + gap);
            ui.panel(cx, y + 142, cw, 44, 16, 0xFF221B30, Colors.LINE_2, 1.5f);
            ui.circle(cx + 22, y + 164, 6, chipColor[i]);
            ui.text(chips[i], cx + 38, y + 164, Font.TEXT, 19, Colors.SNOW, 0);
        }
        String[] tips = armor > 0 ? TIPS_ARMOR : TIPS_NO_ARMOR;
        ui.text(tips[tipSeed % tips.length], CX + CW / 2, y + 210, Font.TEXT, 17, Colors.MUTED, 0.5f);

        // подиум под игроком: пульсирующие кольца
        float mcx = CX + CW / 2, floorY = 772;
        double t = t();
        ui.glow(mcx, floorY, 230, 46, Colors.alpha(Colors.MELON, 0.20f));
        for (int k = 0; k < 2; k++) {
            float ph = animated() ? (float) ((t * 0.45 + k * 0.5) % 1.0) : 0.3f + k * 0.3f;
            float rr = 70 + 130 * ph;
            ui.push();
            ui.translate(mcx, floorY);
            ui.m().scale(1, 0.24f);
            ui.ring(0, 0, rr, Colors.alpha(k == 0 ? Colors.LAMP : Colors.MELON, 0.45f * (1 - ph)));
            ui.pop();
        }

        // слоты брони
        drawSlot(ui, CX + 40, 352, "Шлем", EquipmentSlot.HEAD);
        drawSlot(ui, CX + 40, 552, "Поножи", EquipmentSlot.LEGS);
        drawSlot(ui, CX + CW - 40 - 108, 352, "Нагрудник", EquipmentSlot.CHEST);
        drawSlot(ui, CX + CW - 40 - 108, 552, "Ботинки", EquipmentSlot.FEET);

        // кнопки под моделью
        float by = 812;
        String[] ids = {"skin", "site", "hud"};
        String[] labels = {"Сменить скин", "Сайт сервера", "Свой HUD"};
        ItemStack[] icons = {new ItemStack(Items.LEATHER_CHESTPLATE), new ItemStack(Items.COMPASS), new ItemStack(Items.ITEM_FRAME)};
        Runnable[] acts = {
                () -> ConfirmLinkScreen.open(this, ArbuzikClient.SITE + "/cabinet.html", true),
                () -> ConfirmLinkScreen.open(this, ArbuzikClient.SITE, true),
                null,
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
            float mx1 = CX + 170, my1 = 340, mx2 = CX + CW - 170, my2 = 776;
            int gx1 = ui.toGuiX(mx1), gy1 = ui.toGuiY(my1), gx2 = ui.toGuiX(mx2), gy2 = ui.toGuiY(my2);
            modelRectGui = new float[]{gx1, gy1, gx2, gy2};
            float idle = animated() && !draggingModel ? (float) Math.sin(t * 0.55) * 22 : 0;
            float yaw = yawSpring.update(modelYaw + idle);
            float mouseYn = (float) MathHelper.clamp((mouseY - (gy1 + (gy2 - gy1) * 0.25)) / 120.0, -1, 1);
            int size = Math.round((gy2 - gy1) / 2.6f * (0.94f + 0.06f * sp));
            drawPlayer(ui.ctx, gx1, gy1, gx2, gy2, size, yaw, mouseYn * 12, client.player);
        }
    }

    private void drawSlot(Ui ui, float x, float y, String label, EquipmentSlot slot) {
        ItemStack st = client.player == null ? ItemStack.EMPTY : client.player.getEquippedStack(slot);
        boolean has = !st.isEmpty();
        String id = "slot_" + label;
        float hv = hov(id);
        ui.push();
        ui.scaleAt(1 + 0.04f * hv, x + 54, y + 54);
        ui.shadow(x, y + 8, 108, 108, 22, 0x66060210);
        ui.panel(x, y, 108, 108, 22, Colors.lerp(0xE01B1628, 0xF0261E36, hv), has ? Colors.alpha(Colors.LAMP, 0.55f) : Colors.LINE_2, 1.5f);
        if (has) {
            ui.glow(x + 54, y + 54, 56, 56, Colors.alpha(Colors.LAMP, 0.16f));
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
        ui.panel(x + 54 - lw / 2, y + 116, lw, 32, 16, 0xF0201A2C, Colors.alpha(has ? Colors.LAMP : Colors.MELON, 0.45f), 1.5f);
        ui.text(label, x + 54, y + 132, Font.TEXT, 17, Colors.SNOW, 0.5f);
        ui.pop();
        hit(ui, id, x, y, 108, 108, 0, null);
    }

    private void softButton(Ui ui, String id, float x, float y, float w, float h, String label, ItemStack icon, Runnable action) {
        boolean soon = action == null;
        float hv = soon ? hov(id) * 0.35f : hov(id), pr = prs(id);
        ui.push();
        ui.scaleAt(1 + 0.02f * hv - 0.04f * pr, x + w / 2, y + h / 2);
        if (hv > 0.01f) ui.shadow(x, y + 6, w, h, 22, Colors.alpha(Colors.LAMP, 0.18f * hv));
        ui.panel(x, y, w, h, 18, Colors.lerp(0xE6201A2E, 0xF02E2440, hv), Colors.alpha(Colors.LAMP, 0.12f + 0.4f * hv), 1.5f);
        ui.item(icon, x + 16, y + h / 2 - 13, 26);
        ui.text(label, x + 52, y + h / 2 - (soon ? 7 : 0), Font.TEXT, 18, soon ? Colors.MUTED : Colors.SNOW, 0);
        if (soon) ui.text("скоро", x + 52, y + h / 2 + 13, Font.TEXT, 13, Colors.LAMP, 0);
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
        ui.shadow(RX, y + 14, RW, h, 40, highlight ? Colors.alpha(Colors.LAMP, 0.18f) : 0x80060210);
        if (highlight) {
            double t = t();
            float shimmer = animated() ? (float) (0.5 + 0.5 * Math.sin(t * 2.0)) : 0.5f;
            ui.panel(RX, y, RW, h, 26, 0xE81C1628, Colors.alpha(Colors.LAMP, 0.45f + 0.35f * shimmer), 2f);
        } else {
            ui.panel(RX, y, RW, h, 26, Colors.GLASS, Colors.LINE_2, 1.5f);
        }
        body.draw(ui, RX, y, RW, h);
        ui.pop();
        ui.setAlpha(1);
        return y + h;
    }

    private void cardTitle(Ui ui, float x, float y, String title, ItemStack icon) {
        ui.round(x + 24, y + 22, 52, 52, 16, 0xFF261E36);
        ui.item(icon, x + 32, y + 30, 36);
        ui.text(title, x + 94, y + 48, Font.DISPLAY, 22, Colors.SNOW, 0);
        ui.rect(x + 24, y + 90, RW - 48, 1, Colors.LINE);
    }

    private void drawSession(Ui ui, float x, float y, float w, float h) {
        cardTitle(ui, x, y, "За эту сессию", ICON_BOOK);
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
            ui.panel(tx, ty, tw, th, 18, Colors.lerp(0xFF1E1829, 0xFF282036, hv), Colors.alpha(colors[i], 0.12f + 0.3f * hv), 1.5f);
            ui.item(icons[i], tx + 16, ty + th / 2 - 18 - 4 * hv, 36);
            ui.text(labels[i], tx + 66, ty + 30, Font.TEXT, 16, Colors.MUTED, 0);
            ui.text(values[i], tx + 66, ty + 62, Font.DISPLAY, 24, colors[i] == Colors.MUTED ? Colors.SNOW : colors[i], 0);
            hit(ui, id, tx, ty, tw, th, 0, null);
        }
    }

    private void drawQuests(Ui ui, float x, float y, float w, float h) {
        cardTitle(ui, x, y, "Задания дня", ICON_GLISTER);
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
        for (ServerState.Quest q : qs) {
            float frac = MathHelper.clamp(q.progress() / (float) q.goal(), 0, 1);
            boolean done = frac >= 1;
            ItemStack icon = icon(q.icon(), ICON_MELON);
            ui.item(icon, x + 26, qy, 30);
            ui.text(q.title(), x + 68, qy + 9, Font.TEXT, 17, done ? Colors.RIND : Colors.SNOW, 0);
            ui.text(q.progress() + "/" + q.goal(), x + w - 26, qy + 9, Font.TEXT, 16, Colors.MUTED, 1);
            float bw = w - 68 - 26;
            float fill = frac * enter(0.4, 0.9);
            ui.round(x + 68, qy + 24, bw, 8, 4, 0xFF2A2236);
            if (fill > 0) ui.roundGradientH(x + 68, qy + 24, Math.max(8, bw * fill), 8, 4, done ? Colors.RIND_DEEP : Colors.MELON, done ? Colors.RIND : Colors.LAMP);
            qy += 42;
        }
    }

    private void drawRewardOrVote(Ui ui, float x, float y, float w, float h) {
        ServerState.Reward r = ServerState.reward;
        double t = t();
        float bob = animated() ? (float) Math.sin(t * 2.0) * 4 : 0;
        ui.glow(x + 64, y + h / 2, 60, 60, Colors.alpha(Colors.LAMP, 0.25f));
        if (r != null) {
            ui.item(icon(r.icon(), ICON_EMERALD), x + 32, y + h / 2 - 30 + bob, 60);
            ui.text("Следующая награда", x + 116, y + h / 2 - 16, Font.DISPLAY, 21, Colors.SNOW, 0);
            long left = r.readyAt() - System.currentTimeMillis();
            ui.text(left <= 0 ? "Готова! Забери в меню сервера" : "через " + countdown(left), x + 116, y + h / 2 + 20, Font.TEXT, 19, Colors.LAMP, 0);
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
        ui.text(line, x + 116, y + h / 2 + 20, Font.TEXT, 18, Colors.LAMP, 0);
    }

    private void drawWipe(Ui ui, float x, float y, float w, float h) {
        double t = t();
        float cy = y + h / 2;
        // «часы» вайпа: кольцо прогресса сезона вокруг часов
        float ccx = x + 72, ccy = cy;
        ui.circle(ccx, ccy, 44, 0xFF241C32);
        long now = System.currentTimeMillis();
        float frac = 0;
        if (ServerState.wipeAt > 0) {
            long start = ServerState.seasonStartAt > 0 ? ServerState.seasonStartAt : ServerState.wipeAt - 30L * 86_400_000L;
            frac = MathHelper.clamp((now - start) / (float) Math.max(1, ServerState.wipeAt - start), 0, 1);
        }
        float shown = frac * enter(0.35, 1.0);
        int dots = 28;
        for (int i = 0; i < dots; i++) {
            double ang = -Math.PI / 2 + Math.PI * 2 * i / dots;
            boolean on = i < Math.round(shown * dots);
            float dx = (float) Math.cos(ang) * 44, dy = (float) Math.sin(ang) * 44;
            ui.circle(ccx + dx, ccy + dy, on ? 4.2f : 3f, on ? Colors.lerp(Colors.RIND, Colors.MELON, i / (float) dots) : 0x40FFFFFF);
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
        String[][] keys = {{"Esc", "Продолжить"}, {"F5", "Вид"}, {"F2", "Скриншот"}};
        float total = 0;
        float[] widths = new float[keys.length];
        for (int i = 0; i < keys.length; i++) {
            widths[i] = ui.measure(keys[i][0], Font.TEXT, 17) + 22 + 10 + ui.measure(keys[i][1], Font.TEXT, 19);
            total += widths[i];
        }
        total += 36 * (keys.length - 1) + 40;
        float x = CX + CW / 2 - total / 2, y = 952, h = 64;
        ui.panel(x, y, total, h, 22, Colors.GLASS_2, Colors.LINE, 1.5f);
        float kx = x + 20;
        for (int i = 0; i < keys.length; i++) {
            float kw = ui.measure(keys[i][0], Font.TEXT, 17) + 22;
            ui.panel(kx, y + 16, kw, 32, 9, 0xFF2A2236, Colors.LINE_2, 1.5f);
            ui.text(keys[i][0], kx + kw / 2, y + 32, Font.TEXT, 17, Colors.LAMP_SOFT, 0.5f);
            ui.text(keys[i][1], kx + kw + 10, y + 32, Font.TEXT, 19, Colors.SNOW, 0);
            kx += widths[i] + 36;
        }
        ui.pop();
        ui.setAlpha(1);
    }

    // ----------------------------------------------------------------- диалог выхода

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
        ui.panel(x, y, w, h, 30, 0xF51A1526, Colors.LINE_2, 1.5f);
        ui.glow(960, y + 10, 300, 120, Colors.alpha(Colors.MELON, 0.14f));
        ui.item(ICON_EXIT, 960 - 24, y + 30, 48);
        ui.text("Уже уходишь?", 960, y + 112, Font.DISPLAY, 28, Colors.SNOW, 0.5f);
        ui.text("Арбузы будут скучать. Возвращайся скорее!", 960, y + 148, Font.TEXT, 18, Colors.MUTED, 0.5f);

        boolean sp = client.isInSingleplayer();
        String[] ids = {"ex_reconnect", "ex_menu", "ex_quit"};
        String[] labels = {sp ? "Сохранить и выйти в меню" : "Переподключиться", sp ? "Остаться" : "Выйти в главное меню", "Закрыть игру"};
        Runnable[] acts = {
                sp ? this::disconnect : this::reconnect,
                sp ? () -> setExit(false) : this::disconnect,
                () -> client.scheduleStop(),
        };
        float by = y + 186;
        for (int i = 0; i < 3; i++) {
            String id = ids[i];
            float hv = hov(id), pr = prs(id);
            float bx = x + 40, bw = w - 80, bh = 54;
            boolean danger = i == 2;
            ui.push();
            ui.scaleAt(1 + 0.015f * hv - 0.03f * pr, bx + bw / 2, by + bh / 2);
            if (i == 0) {
                ui.shadow(bx + 8, by + 10, bw - 16, bh - 8, 26, Colors.alpha(Colors.MELON, 0.25f + 0.2f * hv));
                ui.roundGradientH(bx, by, bw, bh, 18, Colors.MELON, Colors.LAMP);
                ui.text(labels[i], bx + bw / 2, by + bh / 2, Font.TEXT, 21, 0xFFFFFFFF, 0.5f);
            } else {
                ui.panel(bx, by, bw, bh, 18, Colors.lerp(0xFF241D33, danger ? 0xFF3A1E2A : 0xFF2E2440, hv),
                        Colors.alpha(danger ? Colors.MELON : Colors.LAMP, 0.12f + 0.4f * hv), 1.5f);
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
