package fun.arbuzikland.client.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import fun.arbuzikland.client.ArbuzikClient;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Настройки мода: config/arbuzik-client.json. */
public final class ClientConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ClientConfig instance = new ClientConfig();

    /** Плавные анимации интерфейса (как настройка «Анимации интерфейса» в лаунчере). */
    public boolean animations = true;

    /** Эффекты меню паузы (Esc → «Эффекты»): снег, частицы (светлячки и семечки), летающие арбузы, параллакс, снег в TAB. */
    public boolean fxSnow = true, fxParticles = true, fxMelons = true, fxParallax = true, fxTabSnow = true;
    /** Ванильное размытие мира под Esc: красиво, но тяжело для слабых видеокарт — по умолчанию выключено. */
    public boolean fxBlur = false;
    /** Автокачество: при низком FPS меню само уменьшает снег и частицы. */
    public boolean fxAuto = true;

    /** Походки рангов, круг чар Чародея и частицы за спиной — у всех игроков, которых видно. */
    public boolean fxRankWalk = true, fxRankCircle = true, fxRankTrail = true;

    /** Показывать броню друзей кожаной (выключатель в окне друзей). */
    public boolean friendArmor = true;
    /** Каким красителем покрашена эта кожа: имя из игры, например lime или light_blue. */
    public String friendArmorColor = "lime";

    /** Тема меню паузы: arbuz, lamp или rind (см. ui.Theme). */
    public String menuTheme = "arbuz";

    /** Настройки элементов HUD (Esc → «Свой HUD»): видимость, место, размер, прозрачность фона. */
    public java.util.Map<String, HudElem> hud = new java.util.HashMap<>();

    public static final class HudElem {
        public boolean visible = true;
        /** Положение: доля свободного места по X/Y (0 — левый/верхний край, 1 — правый/нижний); -1 — по умолчанию. */
        public float fx = -1, fy = -1;
        public float scale = 1f;
        /** На сколько окно растянуто сверх содержимого (единицы при масштабе 1): тянется за края в редакторе. */
        public float ew = 0, eh = 0;
        /** Непрозрачность фона плашек, 0..1. */
        public float bg = 1f;
    }

    public static HudElem hud(String id) {
        return get().hud.computeIfAbsent(id, k -> new HudElem());
    }

    public static ClientConfig get() {
        return instance;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("arbuzik-client.json");
    }

    public static void load() {
        try {
            Path f = file();
            if (Files.exists(f)) {
                ClientConfig c = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), ClientConfig.class);
                if (c != null) instance = c;
            }
        } catch (Exception e) {
            ArbuzikClient.LOG.warn("Не удалось прочитать config/arbuzik-client.json — беру настройки по умолчанию", e);
        }
    }

    public static void save() {
        try {
            Files.writeString(file(), GSON.toJson(instance), StandardCharsets.UTF_8);
        } catch (Exception e) {
            ArbuzikClient.LOG.warn("Не удалось сохранить config/arbuzik-client.json", e);
        }
    }
}
