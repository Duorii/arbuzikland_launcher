package fun.arbuzikland.client.screen;

import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.LauncherMode;
import fun.arbuzikland.client.mixin.DisconnectedScreenAccessor;
import fun.arbuzikland.client.ui.Anim;
import fun.arbuzikland.client.ui.Colors;
import fun.arbuzikland.client.ui.Theme;
import fun.arbuzikland.client.ui.Ui;
import fun.arbuzikland.client.ui.Ui.Font;
import net.minecraft.client.QuickPlay;
import net.minecraft.client.RunArgs;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.cursor.StandardCursors;
import net.minecraft.client.gui.screen.DisconnectedScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.AddServerScreen;
import net.minecraft.client.gui.screen.multiplayer.DirectConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.realms.gui.screen.RealmsScreen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.screen.ScreenTexts;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Util;
import org.joml.Vector2f;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/**
 * Единственный экран вне сервера в игре из нашего лаунчера: вместо главного меню, списков миров и серверов
 * и вместо «Соединение потеряно». Показывает, почему отключило, и одну кнопку «Подключиться к серверу».
 */
public class ServerScreen extends Screen {
    private static final String BUTTON = "Подключиться к серверу";
    private static final String NO_ANSWER = "Сервер не отвечает или перезагружается.\nПопробуй ещё раз через минутку!";
    /** Кнопка на экране одна, поэтому как закрыть игру (особенно во весь экран), подсказываем текстом. */
    private static final String EXIT_HINT = "Выйти из игры: " + (Util.getOperatingSystem() == Util.OperatingSystem.OSX ? "Cmd+Q" : "Alt+F4");
    private static final float REASON_MAX_H = 330;

    private final String heading;
    /** Что случилось: текст сервера как есть (с его цветами) или наше пояснение. */
    private final Text message;
    /** Техническая причина мелким шрифтом (для поддержки) или null. */
    private final String details;

    private final Anim.Spring hover = new Anim.Spring(0), press = new Anim.Spring(0, 600, 30);
    private double openedAt = -1;
    private boolean pressed, hovered;
    private float x1, y1, x2, y2;

    public ServerScreen() {
        this("Арбузы уже заждались!", Text.literal("Нажми кнопку, и ты снова дома."), null);
    }

    private ServerScreen(String heading, Text message, String details) {
        super(Text.literal(heading));
        this.heading = heading;
        this.message = message;
        this.details = details;
    }

    /** Что показать вместо screen. toTitle — игра собирается открыть главное меню (screen == null без мира). */
    public static Screen replace(Screen screen, boolean toTitle) {
        if (!LauncherMode.active()) return screen;
        if (screen instanceof DisconnectedScreen d) return of(d);
        boolean closed = toTitle || screen instanceof TitleScreen || screen instanceof MultiplayerScreen
                || screen instanceof DirectConnectScreen || screen instanceof AddServerScreen
                || screen instanceof SelectWorldScreen || screen instanceof CreateWorldScreen || screen instanceof RealmsScreen;
        return closed ? new ServerScreen() : screen;
    }

    private static ServerScreen of(DisconnectedScreen screen) {
        Text reason = ((DisconnectedScreenAccessor) screen).arbuzik$info().reason();
        boolean notConnected = screen.getTitle().equals(ScreenTexts.CONNECT_FAILED) || screen.getTitle().equals(QuickPlay.ERROR_TITLE)
                || screen.getTitle().equals(ScreenTexts.CONNECT_FAILED_TRANSFER);
        if (!notConnected) return new ServerScreen("Тебя отключило от сервера", reason, null);
        // до сервера не достучались: вместо «ConnectException: Connection refused» объясняем по-человечески
        boolean noAnswer = reason.getContent() instanceof TranslatableTextContent t && t.getKey().equals("disconnect.genericReason");
        return noAnswer ? new ServerScreen("Не получилось подключиться", Text.literal(NO_ANSWER), reason.getString())
                : new ServerScreen("Не получилось войти", reason, null);
    }

    @Override
    protected void init() {
        if (openedAt < 0) openedAt = Anim.now();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public Text getNarratedTitle() {
        return ScreenTexts.joinSentences(title, message, Text.literal(BUTTON));
    }

    private static boolean animated() {
        return ClientConfig.get().animations;
    }

    private void connect() {
        client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        // как при запуске из лаунчера: запись сервера берётся из списка, вместе с ответом про ресурспак
        QuickPlay.startQuickPlay(client, new RunArgs.MultiplayerQuickPlay(LauncherMode.server()), null);
    }

    // ================================================================= рисование

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        // свой непрозрачный фон рисуется в render
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        Theme theme = Theme.current();
        double t = animated() ? Anim.now() - openedAt : 0;
        float p = animated() ? Anim.ease(Anim.progress(openedAt, 0, 0.5)) : 1;
        hovered = mouseX >= x1 && mouseX < x2 && mouseY >= y1 && mouseY < y2;
        float hv = spring(hover, hovered), pr = spring(press, pressed && hovered);

        Ui ui = new Ui(context, client);
        ui.begin();
        drawBackdrop(ui, theme, t);
        ui.setAlpha(p);
        ui.push();
        ui.translate(0, 24 * (1 - p));

        // текст причины задаёт высоту карточки
        float w = 940, pad = 64;
        int phys = Math.max(2, Math.round(2.6f * ui.ls));
        List<OrderedText> lines = wrap(ui, phys, w - pad * 2);
        while (phys > 1 && lines.size() * lineH(ui, phys) > REASON_MAX_H) lines = wrap(ui, --phys, w - pad * 2);
        int shown = Math.min(lines.size(), (int) (REASON_MAX_H / lineH(ui, phys)));
        float textH = shown * lineH(ui, phys);
        float detailsH = details == null ? 0 : 40;

        float logoH = 210, h = 56 + 34 + 30 + textH + detailsH + 44 + 76 + 52;
        float x = 960 - w / 2, top = 540 - (logoH + 30 + h) / 2, y = top + logoH + 30;
        float logoW = logoH * Ui.BRAND_ASPECT;
        ui.glow(960, top + logoH / 2, 460, 220, Colors.alpha(theme.accent, 0.16f));
        ui.image(Ui.BRAND, 960 - logoW / 2, top, logoW, logoH, 0xFFFFFFFF);

        ui.glass(x, y, w, h, 34, theme.tint, theme.accent, Colors.RIND, 0.6f);
        float cy = y + 56 + 17;
        ui.text(heading, 960, cy, Font.DISPLAY, 34, Colors.SNOW, 0.5f);
        cy += 17 + 30;
        drawLines(ui, lines, shown, phys, cy);
        cy += textH;
        if (details != null) ui.text(fit(ui, details, w - pad * 2), 960, cy + 26, Font.TEXT, 17, Colors.DIM, 0.5f);
        cy += detailsH + 44;
        drawButton(ui, theme, 960 - 270, cy, 540, 76, hv, pr, t);

        ui.text(EXIT_HINT, 960, y + h + 34, Font.TEXT, 17, Colors.DIM, 0.5f);

        ui.pop();
        ui.setAlpha(1);
        ui.end();
        if (hovered) context.setCursor(StandardCursors.POINTING_HAND);
    }

    private void drawBackdrop(Ui ui, Theme theme, double t) {
        float x = ui.fullX, y = ui.fullY, w = ui.fullW, h = ui.fullH;
        float breathe = (float) (0.5 + 0.5 * Math.sin(t * 0.8));
        ui.gradientV(x - 1, y - 1, w + 2, h + 2, Colors.NIGHT, 0xFF0F0B16);
        ui.glow(960, 1060, 1100, 460, Colors.alpha(theme.accent2, 0.17f + 0.05f * breathe));
        ui.glow(1560, 0, 820, 480, Colors.alpha(theme.accent, 0.15f + 0.05f * (1 - breathe)));
        ui.glow(320, 120, 640, 420, Colors.alpha(Colors.DUSK, 0.5f));
        ClientConfig cf = ClientConfig.get();
        if (animated() && cf.fxMelons) PauseScreen.drawFloatingMelons(ui, t, 0, 0);
        if (animated() && cf.fxSnow) PauseScreen.drawSnow(ui, x, y, w, h, t, 0, 0, 70, 0.4f, 1.0f);
        ui.image(Ui.VIGNETTE, x - w * 0.08f, y - h * 0.08f, w * 1.16f, h * 1.16f, 0xC0FFFFFF);
    }

    private void drawButton(Ui ui, Theme theme, float x, float y, float w, float h, float hv, float pr, double t) {
        Vector2f a = ui.m().transformPosition(new Vector2f(x, y));
        Vector2f b = ui.m().transformPosition(new Vector2f(x + w, y + h));
        x1 = a.x;
        y1 = a.y;
        x2 = b.x;
        y2 = b.y;
        float breathe = (float) (0.5 + 0.5 * Math.sin(t * 2.2));
        ui.push();
        ui.scaleAt(1 + 0.02f * hv - 0.04f * pr, x + w / 2, y + h / 2);
        ui.shadow(x + 10, y + 12, w - 20, h - 10, 34, Colors.alpha(theme.accent, 0.26f + 0.08f * breathe + 0.2f * hv));
        ui.roundGradientH(x, y, w, h, 24, theme.accent, theme.accent2);
        ui.outlineV(x, y, w, h, 24, 1.6f, 0x90FFFFFF, 0x10FFFFFF);
        ui.text(BUTTON, x + w / 2, y + h / 2, Font.TEXT, 28, 0xFFFFFFFF, 0.5f);
        ui.pop();
    }

    // ---------------------------------------------------------------- текст сервера шрифтом Minecraft (phys — пиксель шрифта в пикселях окна)

    private List<OrderedText> wrap(Ui ui, int phys, float width) {
        return textRenderer.wrapLines(message, Math.max(40, (int) (width * ui.ls / phys)));
    }

    private static float lineH(Ui ui, int phys) {
        return 11 * phys / ui.ls;
    }

    private void drawLines(Ui ui, List<OrderedText> lines, int shown, int phys, float y) {
        float k = phys / ui.ls;
        for (int i = 0; i < shown; i++) {
            boolean cut = i == shown - 1 && shown < lines.size();
            OrderedText line = cut ? OrderedText.styledForwardsVisitedString("…", Style.EMPTY) : lines.get(i);
            ui.push();
            ui.translate(960 - textRenderer.getWidth(line) * k / 2, y + i * lineH(ui, phys));
            ui.m().scale(k, k);
            ui.ctx.drawText(textRenderer, line, 0, 1, ui.col(Colors.SNOW), true);
            ui.pop();
        }
    }

    private static String fit(Ui ui, String s, float width) {
        s = s.replaceAll("\\s+", " ").trim();
        if (ui.measure(s, Font.TEXT, 17) <= width) return s;
        while (!s.isEmpty() && ui.measure(s + "…", Font.TEXT, 17) > width) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static float spring(Anim.Spring s, boolean on) {
        if (animated()) return s.update(on ? 1 : 0);
        s.snap(on ? 1 : 0);
        return s.value;
    }

    // ================================================================= ввод

    private boolean over(double x, double y) {
        return x >= x1 && x < x2 && y >= y1 && y < y2;
    }

    /** Для тестов: центр кнопки в экранных GUI-координатах. */
    public float[] buttonCenter() {
        return new float[]{(x1 + x2) / 2, (y1 + y2) / 2};
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        pressed = click.button() == 0 && over(click.x(), click.y());
        return pressed || super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseReleased(Click click) {
        boolean go = pressed && over(click.x(), click.y());
        pressed = false;
        if (go) connect();
        return go || super.mouseReleased(click);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ENTER || input.key() == GLFW.GLFW_KEY_KP_ENTER || input.key() == GLFW.GLFW_KEY_SPACE) {
            connect();
            return true;
        }
        return super.keyPressed(input);
    }
}
