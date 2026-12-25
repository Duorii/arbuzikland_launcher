package fun.arbuzikland.client.ui;

import net.minecraft.text.Style;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.Optional;
import java.util.Set;

/**
 * Окна, которые сервер рисует в заголовке целиком, вместе с рамкой и нижним инвентарём (рыбалка, стойка бармена и /rtp:
 * шрифты arbuzik:fishing, arbuzik:barman и arbuzik:rtp, «буквы» U+E100…). Под такими окнами обычная непрозрачная подложка сундука не нужна: сквозь них видно мир.
 */
public final class GlassWindow {
    private static final Set<Identifier> FONTS = Set.of(Identifier.of("arbuzik", "fishing"), Identifier.of("arbuzik", "barman"),
            Identifier.of("arbuzik", "rtp"));
    private static final char FIRST = '\ue100', LAST = '\ue15f';

    private GlassWindow() {}

    public static boolean is(Text title) {
        return title.visit((style, part) -> glass(style, part) ? Optional.of(true) : Optional.empty(), Style.EMPTY).isPresent();
    }

    private static boolean glass(Style style, String part) {
        return style.getFont() instanceof StyleSpriteSource.Font(Identifier id) && FONTS.contains(id)
                && part.chars().anyMatch(c -> c >= FIRST && c <= LAST);
    }
}
