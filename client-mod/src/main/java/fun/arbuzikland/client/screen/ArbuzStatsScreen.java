package fun.arbuzikland.client.screen;

import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.ServerState;
import fun.arbuzikland.client.data.SessionStats;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.StatIcon;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.minecraft.block.Block;
import net.minecraft.client.gui.cursor.StandardCursors;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundEvents;
import net.minecraft.stat.StatHandler;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Своя статистика вместо ванильной таблицы: плитки с крупными числами, которые «набегают»,
 * и топы блоков и мобов с растущими полосками. Данные — ванильная статистика игрока (сервер присылает её по запросу).
 */
public class ArbuzStatsScreen extends Screen {
    private final Screen parent;
    private double openedAt = -1;
    private int mouseX, mouseY;
    private boolean hoverBack, pressBack;
    private final Anim.Spring backHover = new Anim.Spring(0);
    private final Anim.Spring[] tileHover = new Anim.Spring[12];
    private final Anim.Counter[] counters = new Anim.Counter[12];
    /** Живут дольше плиток: те пересоздаются при каждом чтении статистики, а фаза движения должна сохраняться. */
    private final StatIcon[] icons = new StatIcon[StatIcon.Kind.values().length];
    private float[][] tileRects = new float[12][];

    private static final Identifier[] DISTANCE = {
            Stats.WALK_ONE_CM, Stats.SPRINT_ONE_CM, Stats.CROUCH_ONE_CM, Stats.SWIM_ONE_CM,
            Stats.WALK_ON_WATER_ONE_CM, Stats.WALK_UNDER_WATER_ONE_CM, Stats.CLIMB_ONE_CM,
            Stats.BOAT_ONE_CM, Stats.HORSE_ONE_CM, Stats.MINECART_ONE_CM, Stats.AVIATE_ONE_CM,
            Stats.PIG_ONE_CM, Stats.STRIDER_ONE_CM, Stats.HAPPY_GHAST_ONE_CM, Stats.NAUTILUS_ONE_CM
    };

    private record Tile(String label, StatIcon icon, int color, long value, int kind) {}
    private record Top(ItemStack icon, String name, int count) {}

    // kind: 0 — число, 1 — время (тики), 2 — расстояние (см), 3 — урон (десятые доли сердца ×10)
    private List<Tile> tiles = List.of();
    private List<Top> topBlocks = List.of(), topMobs = List.of();
    private long lastRead;

    public ArbuzStatsScreen(Screen parent) {
        super(Text.literal("Статистика"));
        this.parent = parent;
        for (int i = 0; i < 12; i++) {
            tileHover[i] = new Anim.Spring(0);
            counters[i] = new Anim.Counter(1.1);
        }
        for (StatIcon.Kind k : StatIcon.Kind.values()) icons[k.ordinal()] = new StatIcon(k, k.ordinal() * 0.37);
    }

    private static boolean animated() {
        return ClientConfig.get().animations;
    }

    @Override
    protected void init() {
        if (openedAt < 0) {
            openedAt = animated() ? Anim.now() : Anim.now() - 10;
            SessionStats.request();
            read();
        }
    }

    @Override
    public boolean shouldPause() {
        return true;
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0 && hoverBack) {
            pressBack = true;
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (pressBack) {
            pressBack = false;
            if (hoverBack) {
                client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                close();
            }
            return true;
        }
        return super.mouseReleased(click);
    }

    // ================================================================= данные

    private void read() {
        if (client.player == null) return;
        StatHandler h = client.player.getStatHandler();
        long mined = 0;
        List<Top> blocks = new ArrayList<>();
        for (Block b : Registries.BLOCK) {
            int n = h.getStat(Stats.MINED, b);
            if (n <= 0) continue;
            mined += n;
            Item it = b.asItem();
            blocks.add(new Top(it == Items.AIR ? new ItemStack(Items.STONE) : new ItemStack(it), b.getName().getString(), n));
        }
        long crafted = 0;
        for (Item it : Registries.ITEM) crafted += h.getStat(Stats.CRAFTED, it);
        List<Top> mobs = new ArrayList<>();
        for (EntityType<?> type : Registries.ENTITY_TYPE) {
            int n = h.getStat(Stats.KILLED, type);
            if (n <= 0) continue;
            mobs.add(new Top(egg(type), type.getName().getString(), n));
        }
        long dist = 0;
        for (Identifier id : DISTANCE) dist += h.getStat(Stats.CUSTOM.getOrCreateStat(id));

        blocks.sort(Comparator.comparingInt(Top::count).reversed());
        mobs.sort(Comparator.comparingInt(Top::count).reversed());
        topBlocks = blocks.subList(0, Math.min(6, blocks.size()));
        topMobs = mobs.subList(0, Math.min(6, mobs.size()));

        tiles = List.of(
                new Tile("Время в игре", icon(StatIcon.Kind.PLAYTIME), 0xFF9AD7FF, c(h, Stats.PLAY_TIME), 1),
                new Tile("Пройдено", icon(StatIcon.Kind.DISTANCE), 0xFF7FE3A5, dist, 2),
                new Tile("Прыжков", icon(StatIcon.Kind.JUMPS), 0xFFC9A7FF, c(h, Stats.JUMP), 0),
                new Tile("Смертей", icon(StatIcon.Kind.DEATHS), 0xFFE6D9C2, c(h, Stats.DEATHS), 0),
                new Tile("Мобов побеждено", icon(StatIcon.Kind.KILLS), 0xFFFF8B99, c(h, Stats.MOB_KILLS), 0),
                new Tile("Побед над игроками", icon(StatIcon.Kind.PVP), 0xFFFFD38A, c(h, Stats.PLAYER_KILLS), 0),
                new Tile("Блоков добыто", icon(StatIcon.Kind.BLOCKS), 0xFFFF7A88, mined, 0),
                new Tile("Предметов создано", icon(StatIcon.Kind.CRAFTED), 0xFFE0A878, crafted, 0),
                new Tile("Урона нанесено", icon(StatIcon.Kind.DEALT), 0xFFFF5A6E, c(h, Stats.DAMAGE_DEALT), 3),
                new Tile("Урона получено", icon(StatIcon.Kind.TAKEN), 0xFF6FB0FF, c(h, Stats.DAMAGE_TAKEN), 3),
                new Tile("Рыбы поймано", icon(StatIcon.Kind.FISH), 0xFFFFB45A, c(h, Stats.FISH_CAUGHT), 0),
                new Tile("Сделок с жителями", icon(StatIcon.Kind.TRADES), 0xFF5FD08A, c(h, Stats.TRADED_WITH_VILLAGER), 0)
        );
        lastRead = System.currentTimeMillis();
    }

    private StatIcon icon(StatIcon.Kind kind) {
        return icons[kind.ordinal()];
    }

    private static long c(StatHandler h, Identifier id) {
        return h.getStat(Stats.CUSTOM.getOrCreateStat(id));
    }

    private static ItemStack egg(EntityType<?> type) {
        Identifier id = Registries.ENTITY_TYPE.getId(type);
        Identifier eggId = Identifier.of(id.getNamespace(), id.getPath() + "_spawn_egg");
        if (Registries.ITEM.containsId(eggId)) return new ItemStack(Registries.ITEM.get(eggId));
        if (type == EntityType.ENDER_DRAGON) return new ItemStack(Items.DRAGON_HEAD);
        if (type == EntityType.WITHER) return new ItemStack(Items.WITHER_SKELETON_SKULL);
        return new ItemStack(Items.BONE);
    }

    // ================================================================= рисование

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        if (client.world != null) this.applyBlur(context);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        // сервер присылает статистику не сразу — перечитываем, пока экран открыт
        if (System.currentTimeMillis() - lastRead > 500) read();

        Ui ui = new Ui(context, client);
        ui.begin();
        drawBackdrop(ui);
        drawHeader(ui);
        drawTiles(ui);
        drawTop(ui, 0, 1236, 150, "Больше всего добыто", "Копни что-нибудь — и тут появится топ", topBlocks, Colors.FROST);
        drawTop(ui, 1, 1236, 570, "Чаще всего побеждал", "Пока ни одного моба. Мирный арбуз!", topMobs, Colors.MELON);
        drawSession(ui);
        drawFooter(ui);
        ui.end();

        hoverBack = inRect(backRect, mouseX, mouseY);
        if (hoverBack) context.setCursor(StandardCursors.POINTING_HAND);
    }

    private float[] backRect = new float[4];

    private static boolean inRect(float[] r, double x, double y) {
        return r != null && x >= r[0] && x < r[2] && y >= r[1] && y < r[3];
    }

    private float[] guiRect(Ui ui, float x, float y, float w, float h) {
        return new float[]{ui.toGuiX(x), ui.toGuiY(y), ui.toGuiX(x + w), ui.toGuiY(y + h)};
    }

    private float enter(double delay, double dur) {
        return Anim.ease(Anim.progress(openedAt, delay, dur));
    }

    private double t() {
        return animated() ? Anim.now() - openedAt : 0;
    }

    private void drawBackdrop(Ui ui) {
        float a = enter(0, 0.4);
        ui.setAlpha(a);
        ui.gradientV(ui.fullX, ui.fullY, ui.fullW, ui.fullH, 0xB017121F, 0xEE17121F);
        float breathe = (float) (0.5 + 0.5 * Math.sin(t() * 0.8));
        ui.glow(140, 1040, 760, 520, Colors.alpha(Colors.LAMP, 0.14f + 0.04f * breathe));
        ui.glow(1800, 40, 700, 460, Colors.alpha(Colors.MELON, 0.11f + 0.03f * (1 - breathe)));
        ui.glow(700, 560, 620, 420, Colors.alpha(Colors.DUSK, 0.30f));
        ui.setAlpha(1);
    }

    private void drawHeader(Ui ui) {
        float p = enter(0.02, 0.55);
        ui.push();
        ui.translate(0, -24 * (1 - p));
        ui.setAlpha(p);

        // кнопка «Назад»
        float hv = animated() ? backHover.update(hoverBack ? 1 : 0) : (hoverBack ? 1 : 0);
        float bx = 80, by = 52, bw = 168, bh = 60;
        ui.push();
        ui.scaleAt(1 + 0.03f * hv - (pressBack ? 0.04f : 0), bx + bw / 2, by + bh / 2);
        if (hv > 0.01f) ui.shadow(bx, by + 6, bw, bh, 22, Colors.alpha(Colors.LAMP, 0.2f * hv));
        ui.panel(bx, by, bw, bh, 20, Colors.lerp(0xE6201A2E, 0xF02E2440, hv), Colors.alpha(Colors.LAMP, 0.15f + 0.4f * hv), 1.5f);
        ui.push();
        ui.translate(bx + 34 - 4 * hv, by + bh / 2);
        ui.m().rotate((float) Math.PI);
        ui.image(Ui.CHEVRON, -11, -11, 22, 22, Colors.lerp(Colors.MUTED, Colors.LAMP, hv));
        ui.pop();
        ui.text("Назад", bx + 58, by + bh / 2, Font.TEXT, 22, Colors.SNOW, 0);
        ui.pop();
        backRect = guiRect(ui, bx, by, bw, bh);

        ui.text("Статистика", 280, 82, Font.DISPLAY, 44, Colors.SNOW, 0);
        float tw = ui.measure("Статистика", Font.DISPLAY, 44);
        String sub = ServerState.season > 0 ? "сезон " + ServerState.season : "весь путь";
        float sw = ui.measure(sub, Font.TEXT, 17) + 36;
        ui.round(280 + tw + 22, 66, sw, 32, 16, Colors.alpha(Colors.RIND, 0.16f));
        ui.text(sub, 280 + tw + 22 + sw / 2, 82, Font.TEXT, 17, Colors.RIND, 0.5f);
        String name = client.getSession().getUsername();
        ui.text(name, 1840, 82, Font.DISPLAY, 26, Colors.LAMP_SOFT, 1);
        ui.pop();
        ui.setAlpha(1);
    }

    private void drawTiles(Ui ui) {
        float x0 = 80, y0 = 150, tw = 262, th = 196, gap = 18;
        for (int i = 0; i < tiles.size(); i++) {
            Tile tile = tiles.get(i);
            int col = i % 4, row = i / 4;
            float x = x0 + col * (tw + gap), y = y0 + row * (th + gap);
            float p = enter(0.08 + 0.035 * i, 0.55);
            float sp = animated() ? Anim.spring(Anim.progress(openedAt, 0.08 + 0.035 * i, 0.7)) : 1;
            boolean on = tileRects[i] != null && inRect(tileRects[i], mouseX, mouseY);
            float hv = animated() ? tileHover[i].update(on ? 1 : 0) : (on ? 1 : 0);

            ui.push();
            ui.translate(0, 30 * (1 - p) - 6 * hv);
            ui.scaleAt(0.92f + 0.08f * sp + 0.02f * hv, x + tw / 2, y + th / 2);
            ui.setAlpha(p);
            ui.shadow(x, y + 14, tw, th, 34 + 10 * hv, Colors.alpha(hv > 0 ? tile.color : 0xFF060210, 0.10f + 0.25f * hv));
            ui.panel(x, y, tw, th, 26, Colors.lerp(Colors.GLASS, 0xE0221A30, hv), Colors.alpha(tile.color, 0.14f + 0.45f * hv), 1.5f);
            ui.glow(x + 54, y + 54, 110, 80, Colors.alpha(tile.color, 0.10f + 0.10f * hv));
            // иконка в плитке
            ui.panel(x + 22, y + 22, 60, 60, 18, Colors.lerp(0xFF221B30, 0xFF2E2440, hv), Colors.alpha(tile.color, 0.35f), 1.5f);
            tile.icon.draw(ui, x + 52, y + 52, 52 + 4 * hv, hv, animated());
            // число набегает
            double v = animated() ? counters[i].get(tile.value) : tile.value;
            String[] val = format(tile.kind, v);
            ui.text(val[0], x + 24, y + 124, Font.DISPLAY, 40, Colors.SNOW, 0);
            if (!val[1].isEmpty()) {
                float vw = ui.measure(val[0], Font.DISPLAY, 40);
                ui.text(val[1], x + 24 + vw + 8, y + 128, Font.TEXT, 20, tile.color, 0);
            }
            ui.text(tile.label, x + 24, y + 166, Font.TEXT, 19, Colors.MUTED, 0);
            // полоска-акцент снизу вырастает при наведении
            float bar = (tw - 48) * (0.18f + 0.82f * hv);
            ui.round(x + 24, y + th - 12, bar, 4, 2, Colors.alpha(tile.color, 0.5f + 0.5f * hv));
            ui.pop();
            tileRects[i] = guiRect(ui, x, y, tw, th);
        }
        ui.setAlpha(1);
    }

    private void drawTop(Ui ui, int idx, float x, float y, String title, String empty, List<Top> list, int accent) {
        float w = 604, h = 400;
        float p = enter(0.2 + 0.08 * idx, 0.6);
        ui.push();
        ui.translate(50 * (1 - p), 0);
        ui.setAlpha(p);
        ui.shadow(x, y + 16, w, h, 44, 0x8C060210);
        ui.panel(x, y, w, h, 28, Colors.GLASS, Colors.LINE_2, 1.5f);
        ui.glow(x + w - 80, y + 10, 220, 90, Colors.alpha(accent, 0.12f));
        ui.round(x + 28, y + 30, 6, 28, 3, accent);
        ui.text(title, x + 48, y + 44, Font.DISPLAY, 22, Colors.SNOW, 0);
        if (list.isEmpty()) {
            ui.image(Ui.SEED, x + w / 2 - 20, y + h / 2 - 40, 40, 40, Colors.alpha(Colors.DIM, 0.5f));
            ui.text(empty, x + w / 2, y + h / 2 + 20, Font.TEXT, 19, Colors.MUTED, 0.5f);
        } else {
            int max = list.get(0).count;
            float ry = y + 82;
            for (int i = 0; i < list.size(); i++) {
                Top t = list.get(i);
                float rp = enter(0.3 + 0.08 * idx + 0.05 * i, 0.6);
                float fill = animated() ? Anim.easeOutExpo(Anim.progress(openedAt, 0.4 + 0.08 * idx + 0.06 * i, 1.0)) : 1;
                ui.push();
                ui.translate(20 * (1 - rp), 0);
                float a0 = ui.alpha();
                ui.setAlpha(a0 * rp);
                // место
                int place = i + 1;
                int pc = place == 1 ? Colors.LAMP : place == 2 ? 0xFFD7D2E0 : place == 3 ? 0xFFE0A070 : Colors.DIM;
                ui.text(Integer.toString(place), x + 40, ry + 25, Font.DISPLAY, 20, pc, 0.5f);
                ui.panel(x + 62, ry + 2, 48, 48, 14, 0xFF221B30, Colors.alpha(accent, 0.25f), 1.5f);
                ui.item(t.icon, x + 70, ry + 10, 32);
                String name = t.name;
                while (name.length() > 4 && ui.measure(name, Font.TEXT, 19) > 300) name = name.substring(0, name.length() - 2);
                if (!name.equals(t.name)) name = name + "…";
                ui.text(name, x + 126, ry + 15, Font.TEXT, 19, Colors.SNOW, 0);
                String cnt = fmt(Math.round(t.count * (double) fill));
                ui.text(cnt, x + w - 32, ry + 15, Font.DISPLAY, 18, accent, 1);
                // полоска растёт
                float bw = w - 126 - 32;
                ui.round(x + 126, ry + 36, bw, 8, 4, 0x22FFECDC);
                float fw = Math.max(8, bw * t.count / (float) max * fill);
                ui.roundGradientH(x + 126, ry + 36, fw, 8, 4, Colors.lerp(accent, Colors.MELON, 0.3f), accent);
                ui.pop();
                ui.setAlpha(a0);
                ry += 50;
            }
        }
        ui.pop();
        ui.setAlpha(1);
    }

    /** Полоса «за эту сессию» под плитками. */
    private void drawSession(Ui ui) {
        float x = 80, y = 794, w = 1102, h = 176;
        float p = enter(0.5, 0.6);
        ui.push();
        ui.translate(0, 30 * (1 - p));
        ui.setAlpha(p);
        ui.shadow(x, y + 16, w, h, 44, 0x8C060210);
        ui.panel(x, y, w, h, 28, Colors.GLASS, Colors.LINE_2, 1.5f);
        ui.glow(x + 120, y + h, 300, 90, Colors.alpha(Colors.LAMP, 0.12f));
        ui.round(x + 28, y + 26, 6, 28, 3, Colors.LAMP);
        ui.text("За эту сессию", x + 48, y + 40, Font.DISPLAY, 22, Colors.SNOW, 0);
        SessionStats.Snapshot s = SessionStats.session();
        String[] labels = {"В игре", "Победы", "Смерти", "Добыто", "Пройдено"};
        String[] vals = s == null
                ? new String[]{dur(SessionStats.sessionMillis()), "—", "—", "—", "—"}
                : new String[]{dur(SessionStats.sessionMillis()), fmt(s.mobKills() + s.playerKills()), fmt(s.deaths()), fmt(s.mined()),
                fmt(s.distanceCm() / 100) + " м"};
        int[] colors = {Colors.LAMP, Colors.MELON, Colors.MELON, Colors.FROST, Colors.RIND};
        float cw = (w - 56 - 4 * 14) / 5f;
        for (int i = 0; i < 5; i++) {
            float cx = x + 28 + i * (cw + 14), cy = y + 72;
            ui.panel(cx, cy, cw, 78, 18, 0xFF1E1829, Colors.alpha(colors[i], 0.22f), 1.5f);
            ui.circle(cx + 22, cy + 26, 5, colors[i]);
            ui.text(labels[i], cx + 36, cy + 26, Font.TEXT, 17, Colors.MUTED, 0);
            ui.text(vals[i], cx + 18, cy + 56, Font.DISPLAY, 24, Colors.SNOW, 0);
        }
        ui.pop();
        ui.setAlpha(1);
    }

    private static String dur(long ms) {
        long min = ms / 60_000;
        return (min / 60) + ":" + String.format("%02d", min % 60);
    }

    private void drawFooter(Ui ui) {
        float p = enter(0.4, 0.5);
        ui.setAlpha(p);
        float y = 1012;
        ui.rect(80, y - 18, 1760, 1, Colors.LINE);
        ui.text("Статистика обновляется сама, пока экран открыт", 80, y + 10, Font.TEXT, 18, Colors.DIM, 0);
        float kw = ui.measure("Esc", Font.TEXT, 17) + 22;
        float kx = 1840 - kw - 10 - ui.measure("назад", Font.TEXT, 19);
        ui.panel(kx, y - 6, kw, 32, 9, 0xFF2A2236, Colors.LINE_2, 1.5f);
        ui.text("Esc", kx + kw / 2, y + 10, Font.TEXT, 17, Colors.LAMP_SOFT, 0.5f);
        ui.text("назад", 1840, y + 10, Font.TEXT, 19, Colors.SNOW, 1);
        ui.setAlpha(1);
    }

    // ================================================================= формат

    /** [число, единица]. */
    private static String[] format(int kind, double v) {
        long n = Math.round(v);
        switch (kind) {
            case 1 -> {
                long min = n / 20 / 60;
                if (min >= 60 * 24) return new String[]{fmt(min / 60 / 24) + " д " + (min / 60 % 24), "ч"};
                if (min >= 60) return new String[]{fmt(min / 60) + " ч " + (min % 60), "мин"};
                return new String[]{fmt(min), "мин"};
            }
            case 2 -> {
                double m = v / 100.0;
                if (m >= 1000) return new String[]{String.format("%.1f", m / 1000).replace('.', ','), "км"};
                return new String[]{fmt(Math.round(m)), "м"};
            }
            case 3 -> {
                // урон в статистике — в десятых долях единицы здоровья; сердце = 2 единицы
                return new String[]{fmt(Math.round(v / 20.0)), "серд."};
            }
            default -> {
                return new String[]{fmt(n), ""};
            }
        }
    }

    private static String fmt(long n) {
        String s = Long.toString(Math.abs(n));
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) b.append(' ');
            b.append(s.charAt(i));
        }
        return (n < 0 ? "-" : "") + b;
    }
}
