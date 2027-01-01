package fun.arbuzikland.client.render;

import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.ClientConfig;
import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

/**
 * Переливающиеся плашки Колдуна и Чародея. Сервер присылает обычный символ плашки (шрифт arbuzik:ranks), мод при
 * отрисовке подставляет вместо него кадр из шрифта rank_anim. Поэтому живая плашка видна сразу везде: в чате,
 * над головой, в TAB и скорборде. Кадры рисует tools/gen_rank_anim.py.
 */
public final class RankBadgeAnim {
    private RankBadgeAnim() {}

    private static final int FRAMES = 24, FRAME_MS = 100;
    private static final StyleSpriteSource RANKS = new StyleSpriteSource.Font(Identifier.of("arbuzik", "ranks"));
    /** Стиль со шрифтом кадров. */
    public static final Style STYLE = Style.EMPTY.withFont(
            new StyleSpriteSource.Font(Identifier.of(ArbuzikClient.MOD_ID, "rank_anim")));

    private static int frame() {
        return (int) (Util.getMeasuringTimeMs() / FRAME_MS % FRAMES);
    }

    /** Символ кадра вместо символа плашки или 0, если подменять нечего. */
    public static int glyph(int codePoint, Style style) {
        if (codePoint != 0xE023 && codePoint != 0xE024) return 0;
        if (!RANKS.equals(style.getFont()) || !ClientConfig.get().animations) return 0;
        return (codePoint == 0xE023 ? 0xE000 : 0xE100) + frame();
    }

    /** Картинка кадра для наших экранов или null, если плашка этого ранга не переливается. */
    public static Identifier texture(String icon) {
        if (!("scroll".equals(icon) || "rune".equals(icon)) || !ClientConfig.get().animations) return null;
        int f = frame();
        return Identifier.of(ArbuzikClient.MOD_ID, "textures/font/rank_anim/" + icon + (f < 10 ? "_0" : "_") + f + ".png");
    }
}
