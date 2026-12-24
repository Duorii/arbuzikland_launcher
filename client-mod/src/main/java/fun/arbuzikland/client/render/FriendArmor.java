package fun.arbuzikland.client.render;

import fun.arbuzikland.client.ArbuzikClient;
import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.HudState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Подсветка брони друзей: поверх обычной брони ложится полупрозрачный зелёный слой с яркой кромкой, чтобы в бою
 * не перепутать своих. Слой рисуется вместе с бронёй, поэтому сквозь стены его не видно. Кто друг, решает сервер
 * (arbuzik:hud); видит подсветку только сам игрок, выключается она в окне друзей.
 */
public final class FriendArmor {
    private FriendArmor() {}

    /** Метка «это друг» в состоянии отрисовки игрока. */
    public static final RenderStateDataKey<Boolean> FRIEND = RenderStateDataKey.create(() -> "arbuzik friend");
    /** Ярче корки в интерфейсе: рядом с алмазной бронёй мягкий зелёный теряется. */
    public static final int COLOR = 0xFF7DFF4A;

    private static final int FILL = 0xBE, EDGE = 0xFF;

    /** Текстура брони → её подсветка. Пусто, если картинку брони прочитать не вышло. */
    private static final Map<Identifier, Optional<Identifier>> MASKS = new HashMap<>();

    public static boolean lit(Entity e) {
        if (!ClientConfig.get().friendArmor || !(e instanceof PlayerEntity p)) return false;
        HudState.PlayerInfo info = HudState.player(p.getGameProfile().name());
        return info != null && info.friend();
    }

    /** Подсветка для текстуры брони: светлая копия, которую при отрисовке красим в {@link #COLOR}. */
    public static Optional<Identifier> mask(Identifier armor) {
        return MASKS.computeIfAbsent(armor, FriendArmor::build);
    }

    /** Ресурсы перезагрузились: у брони могли смениться картинки. */
    public static void clear() {
        MASKS.values().forEach(m -> m.ifPresent(MinecraftClient.getInstance().getTextureManager()::destroyTexture));
        MASKS.clear();
    }

    private static Optional<Identifier> build(Identifier armor) {
        MinecraftClient mc = MinecraftClient.getInstance();
        try (InputStream in = mc.getResourceManager().getResourceOrThrow(armor).getInputStream();
             NativeImage src = NativeImage.read(in)) {
            Identifier id = Identifier.of(ArbuzikClient.MOD_ID, "friend_armor/" + armor.getNamespace() + "/" + armor.getPath());
            mc.getTextureManager().registerTexture(id, new NativeImageBackedTexture(id::toString, light(src)));
            return Optional.of(id);
        } catch (IOException e) {
            ArbuzikClient.LOG.warn("Не прочитал броню {} для подсветки друзей: {}", armor, e.toString());
            return Optional.empty();
        }
    }

    private static NativeImage light(NativeImage src) {
        int w = src.getWidth(), h = src.getHeight();
        NativeImage out = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!solid(src, x, y)) continue;
                boolean edge = !solid(src, x - 1, y) || !solid(src, x + 1, y) || !solid(src, x, y - 1) || !solid(src, x, y + 1);
                int c = src.getColorArgb(x, y);
                float lum = (0.3f * (c >> 16 & 255) + 0.59f * (c >> 8 & 255) + 0.11f * (c & 255)) / 255f;
                // тени брони оставляем, но тёмную (незерит) вытягиваем, иначе подсветка на ней пропадёт
                int v = Math.round(255 * (edge ? 1f : 0.5f + 0.4f * lum));
                out.setColorArgb(x, y, (edge ? EDGE : FILL) << 24 | v << 16 | v << 8 | v);
            }
        }
        return out;
    }

    private static boolean solid(NativeImage i, int x, int y) {
        return x >= 0 && y >= 0 && x < i.getWidth() && y < i.getHeight() && i.getColorArgb(x, y) >>> 24 > 25;
    }
}
