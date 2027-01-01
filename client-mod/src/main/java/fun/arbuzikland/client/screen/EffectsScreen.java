package fun.arbuzikland.client.screen;

import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Theme;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.cursor.StandardCursors;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Отдельное окно «Эффекты» (Esc → «Эффекты»): переключатели анимаций, снега, частиц, летающих арбузов,
 * параллакса, снега в TAB, походок рангов, круга чар и частиц за спиной. Каждый щелчок сразу сохраняется в config/arbuzik-client.json.
 */
public class EffectsScreen extends Screen {
    private static final Identifier I_SPARKLES = Identifier.of(ArbuzikClient.MOD_ID, "textures/gui/icon/sparkles.png");

    static final String[][] FX = {
            {"fx_anim", "Анимации интерфейса", "плавные переходы и пружинки"},
            {"fx_snow", "Снегопад", "снег в меню паузы"},
            {"fx_particles", "Частицы", "светлячки, семечки, искорки"},
            {"fx_melons", "Летающие арбузы", "арбузы плавают на фоне"},
            {"fx_parallax", "Параллакс", "фон чуть следует за мышкой"},
            {"fx_tabsnow", "Снег в TAB", "снежинки в списке игроков"},
            {"fx_blur", "Размытие фона", "красиво, но нагружает видеокарту"},
            {"fx_auto", "Автокачество", "меньше эффектов, если FPS проседает"},
            {"fx_rankwalk", "Походки рангов", "своя ходьба и бег у рангов"},
            {"fx_rankcircle", "Круг чар", "под ногами у Чародеев"},
            {"fx_ranktrail", "Частицы за спиной", "у Рыцаря, Колдуна и Чародея"},
    };

    private final Screen parent;
    private double openedAt = -1;
    private int mx, my;
    private float fitK = 1, fitCX, fitCY, rowY0, rowStep;

    private record Hit(String id, float x1, float y1, float x2, float y2, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Anim.Spring> springs = new HashMap<>();

    public EffectsScreen(Screen parent) {
        super(Text.literal("Эффекты"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (openedAt < 0) openedAt = Anim.now();
    }

    @Override
    public boolean shouldPause() {
        return parent != null && parent.shouldPause();
    }

    @Override
    public void close() {
        ClientConfig.save();
        client.setScreen(parent);
    }

    static boolean get(String id) {
        ClientConfig c = ClientConfig.get();
        return switch (id) {
            case "fx_anim" -> c.animations;
            case "fx_snow" -> c.fxSnow;
            case "fx_particles" -> c.fxParticles;
            case "fx_melons" -> c.fxMelons;
            case "fx_parallax" -> c.fxParallax;
            case "fx_blur" -> c.fxBlur;
            case "fx_auto" -> c.fxAuto;
            case "fx_rankwalk" -> c.fxRankWalk;
            case "fx_rankcircle" -> c.fxRankCircle;
            case "fx_ranktrail" -> c.fxRankTrail;
            default -> c.fxTabSnow;
        };
    }

    static void set(String id, boolean v) {
        ClientConfig c = ClientConfig.get();
        switch (id) {
            case "fx_anim" -> c.animations = v;
            case "fx_snow" -> c.fxSnow = v;
            case "fx_particles" -> c.fxParticles = v;
            case "fx_melons" -> c.fxMelons = v;
            case "fx_parallax" -> c.fxParallax = v;
            case "fx_blur" -> c.fxBlur = v;
            case "fx_auto" -> c.fxAuto = v;
            case "fx_rankwalk" -> c.fxRankWalk = v;
            case "fx_rankcircle" -> c.fxRankCircle = v;
            case "fx_ranktrail" -> c.fxRankTrail = v;
            default -> c.fxTabSnow = v;
        }
        ClientConfig.save();
    }

    private boolean animated() {
        return ClientConfig.get().animations;
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float deltaTicks) {
        super.render(ctx, mouseX, mouseY, deltaTicks);
        hits.clear();
        int acc = Theme.current().accent;
        float p = animated() ? Anim.ease(Anim.progress(openedAt, 0, 0.25)) : 1;

        float rowH = 26, w = 250, h = 44 + FX.length * rowH + 30;
        float x = (width - w) / 2f, y = (height - h) / 2f;
        // на маленьком окне / крупном масштабе интерфейса окно ужимается, чтобы влезть целиком
        fitK = Math.min(1f, Math.min((height - 12) / h, (width - 12) / w));
        fitCX = width / 2f;
        fitCY = height / 2f;
        mx = Math.round(fitCX + (mouseX - fitCX) / fitK);
        my = Math.round(fitCY + (mouseY - fitCY) / fitK);
        rowY0 = y + 37;
        rowStep = rowH;

        Ui ui = Ui.gui(ctx);
        ui.begin();
        ui.rect(0, 0, width, height, Colors.alpha(0xFF0B0812, 0.55f * p));
        ui.setAlpha(p);
        ui.push();
        ui.scaleAt(fitK, fitCX, fitCY);
        ui.push();
        ui.scaleAt(0.95f + 0.05f * p, x + w / 2, y + h / 2);
        ui.shadow(x, y + 5, w, h, 14, 0x88000000);
        ui.panel(x, y, w, h, 12, 0xF5171120, Colors.alpha(acc, 0.6f), 0.8f);
        ui.glow(x + w / 2, y + 4, 90, 18, Colors.alpha(acc, 0.12f));

        // шапка
        ui.image(I_SPARKLES, x + 12, y + 10, 14, 14, Colors.LAMP_SOFT);
        ui.text("Эффекты", x + 31, y + 17, Font.DISPLAY, 9, Colors.SNOW, 0);
        ui.text("Esc — назад", x + w - 12, y + 17, Font.TEXT, 6, Colors.MUTED, 1);
        ui.rect(x + 10, y + 31, w - 20, 0.6f, Colors.alpha(acc, 0.35f));

        // строки с переключателями: нажимается вся строка
        for (int i = 0; i < FX.length; i++) {
            String id = FX[i][0];
            float ry = y + 37 + i * rowH;
            boolean on = get(id);
            boolean hv = inside(x + 6, ry, w - 12, rowH - 2);
            float hs = spring("hov_" + id, hv ? 1 : 0);
            if (hs > 0.01f) ui.round(x + 6, ry, w - 12, rowH - 2, 7, Colors.alpha(acc, 0.12f * hs));
            ui.text(FX[i][1], x + 14, ry + 8.5f, Font.TEXT, 8, Colors.SNOW, 0);
            ui.text(FX[i][2], x + 14, ry + 18, Font.TEXT, 6, Colors.MUTED, 0);
            float o = spring("sw_" + id, on ? 1 : 0);
            float sww = 28, swh = 15, swx = x + w - 14 - sww, scy = ry + (rowH - 2) / 2;
            ui.round(swx, scy - swh / 2, sww, swh, swh / 2, Colors.lerp(0xFF3A3346, Colors.RIND_DEEP, o));
            ui.circle(swx + swh / 2 + (sww - swh) * o, scy, 5.5f + 0.5f * hs, 0xFFFFF6EC);
            hit(id, x + 6, ry, w - 12, rowH - 2, () -> set(id, !get(id)));
        }

        // кнопки
        float by = y + h - 24;
        boolean allOn = true;
        for (String[] f : FX) if (!f[0].equals("fx_blur")) allOn &= get(f[0]);
        boolean target = !allOn;
        button(ui, "all", x + 10, by, 110, 16, allOn ? "Выключить всё" : "Включить всё", false, () -> {
            for (String[] f : FX) if (!f[0].equals("fx_blur")) set(f[0], target); // размытие — только вручную
        });
        button(ui, "done", x + w - 10 - 110, by, 110, 16, "Готово", true, this::close);
        ui.pop();
        ui.pop();
        ui.setAlpha(1);
        ui.end();

        for (Hit hh : hits) {
            if (mouseX >= hh.x1 && mouseX < hh.x2 && mouseY >= hh.y1 && mouseY < hh.y2) {
                ctx.setCursor(StandardCursors.POINTING_HAND);
                break;
            }
        }
    }

    private void button(Ui ui, String id, float x, float y, float w, float h, String label, boolean primary, Runnable action) {
        float hv = spring("hov_" + id, inside(x, y, w, h) ? 1 : 0);
        if (primary) {
            ui.shadow(x, y + 2, w, h, 6, Colors.alpha(Colors.MELON, 0.3f + 0.2f * hv));
            ui.roundGradientH(x, y, w, h, 8, Colors.MELON, Colors.LAMP);
        } else {
            ui.panel(x, y, w, h, 8, Colors.lerp(0xFF221B30, 0xFF2E2440, hv), Colors.alpha(Colors.LAMP, 0.15f + 0.4f * hv), 0.6f);
        }
        ui.text(label, x + w / 2, y + h / 2, Font.TEXT, 7, primary ? 0xFFFFFFFF : Colors.SNOW, 0.5f);
        hit(id, x, y, w, h, action);
    }

    private float spring(String id, float target) {
        Anim.Spring s = springs.computeIfAbsent(id, k -> new Anim.Spring(target, 300, 24));
        if (!animated()) {
            s.snap(target);
            return s.value;
        }
        return s.update(target);
    }

    private boolean inside(float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** Зоны нажатия — сразу в экранных координатах (с учётом ужатия окна). */
    private void hit(String id, float x, float y, float w, float h, Runnable action) {
        hits.add(new Hit(id, sx(x), sy(y), sx(x + w), sy(y + h), action));
    }

    private float sx(float x) {
        return fitCX + (x - fitCX) * fitK;
    }

    private float sy(float y) {
        return fitCY + (y - fitCY) * fitK;
    }

    /** Для тестов: центр строки i в экранных GUI-координатах. */
    public float[] rowCenter(int i) {
        return new float[]{fitCX, sy(rowY0 + i * rowStep + rowStep / 2)};
    }

    /** Для тестов: нажать строку/кнопку по id, как мышью. */
    public void press(String id) {
        for (Hit h : hits) if (h.id.equals(id)) h.action.run();
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (click.button() == 0) {
            double x = click.x(), y = click.y();
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (x >= h.x1 && x < h.x2 && y >= h.y1 && y < h.y2) {
                    client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    h.action.run();
                    return true;
                }
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }
}
