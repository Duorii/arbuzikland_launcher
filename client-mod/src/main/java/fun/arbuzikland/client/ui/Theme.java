package fun.arbuzikland.client.ui;

import fun.arbuzikland.client.data.ClientConfig;

/**
 * Цветовые темы меню паузы. Все — из палитры сайта, меняется только акцент:
 * какой цвет светится в контурах, подсветках и на главной кнопке.
 * Тема хранится в config/arbuzik-client.json (поле menuTheme) и переключается кружками в шапке меню.
 */
public enum Theme {
    /** Сочная мякоть: розово-малиновый неон, как спелый арбуз ночью. */
    ARBUZ("arbuz", "Арбузный неон", 0xFFFF5A7E, 0xFFFFB45A, 0xFF2E1640, 0xFFFF8FB0),
    /** Тёплый фонарь: золото и мягкий свет, как сайт ночью. */
    LAMP("lamp", "Ночной фонарь", 0xFFFFB45A, 0xFFFF5A6E, 0xFF221A30, 0xFFFFD38A),
    /** Свежая корка: зелёная корка и морозный голубой. */
    RIND("rind", "Свежая корка", 0xFF5FD08A, 0xFF2FB39A, 0xFF15222A, 0xFFA8F0C4);

    public final String id;
    public final String title;
    /** Главный акцент: контуры, подсветки, полоски. */
    public final int accent;
    /** Второй цвет градиента главной кнопки и выделенных карточек. */
    public final int accent2;
    /** Оттенок стекла панелей. */
    public final int tint;
    /** Светлый вариант акцента для текста-подсказок. */
    public final int soft;

    Theme(String id, String title, int accent, int accent2, int tint, int soft) {
        this.id = id;
        this.title = title;
        this.accent = accent;
        this.accent2 = accent2;
        this.tint = tint;
        this.soft = soft;
    }

    public static Theme current() {
        String id = ClientConfig.get().menuTheme;
        for (Theme t : values()) if (t.id.equals(id)) return t;
        return ARBUZ;
    }

    public static void set(Theme t) {
        ClientConfig.get().menuTheme = t.id;
        ClientConfig.save();
    }
}
