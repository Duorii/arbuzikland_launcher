package fun.arbuzikland.client.ui;

/** Палитра сайта arbuzikland.fun (css/style.css) и операции с ARGB. */
public final class Colors {
    private Colors() {}

    public static final int NIGHT = 0xFF17121F;      // сливовая ночь
    public static final int NIGHT_2 = 0xFF1F1829;
    public static final int DUSK = 0xFF3A2A5C;       // сумеречный фиолет
    public static final int LAMP = 0xFFFFB45A;       // свет фонаря
    public static final int LAMP_SOFT = 0xFFFFD38A;
    public static final int MELON = 0xFFFF5A6E;      // мякоть
    public static final int MELON_DEEP = 0xFFD9334E;
    public static final int RIND = 0xFF5FD08A;       // корка
    public static final int RIND_DEEP = 0xFF2F9A5C;
    public static final int FROST = 0xFF9AD7FF;
    public static final int SNOW = 0xFFFFF6EC;       // тёплый снег — текст
    public static final int MUTED = 0xFFC9BCCF;
    public static final int DIM = 0xFF9A8CA4;
    public static final int GLASS = 0xC7101222;      // rgba(16,18,34,.78)
    public static final int GLASS_2 = 0xDB18182C;    // rgba(24,24,44,.86)
    public static final int LINE = 0x1AFFECDC;       // rgba(255,236,220,.10)
    public static final int LINE_2 = 0x2EFFECDC;     // .18
    public static final int SEED = 0xFF2A1A24;

    public static int alpha(int argb, float a) {
        int al = Math.round(Math.max(0, Math.min(1, a)) * 255);
        return (argb & 0x00FFFFFF) | (al << 24);
    }

    public static int mulAlpha(int argb, float a) {
        int al = Math.round(((argb >>> 24) & 0xFF) * Math.max(0, Math.min(1, a)));
        return (argb & 0x00FFFFFF) | (al << 24);
    }

    public static int lerp(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16)
                | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }
}
