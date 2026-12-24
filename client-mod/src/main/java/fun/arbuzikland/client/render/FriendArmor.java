package fun.arbuzikland.client.render;

import fun.arbuzikland.client.data.ClientConfig;
import fun.arbuzikland.client.data.HudState;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.DyedColorComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.DyeColor;

/**
 * Броня друзей: какая бы броня ни была на друге, игрок видит её кожаной и крашеной в свой цвет, чтобы в бою
 * не перепутать своих. Меняется только картинка у смотрящего, защита брони прежняя. Кто друг, решает сервер
 * (arbuzik:hud); цвет и выключатель — в окне друзей.
 */
public final class FriendArmor {
    private FriendArmor() {}

    /** Метка «это друг» в состоянии отрисовки игрока. */
    public static final RenderStateDataKey<Boolean> FRIEND = RenderStateDataKey.create(() -> "arbuzik friend");

    /** Готовые предметы для отрисовки: обычный и с блеском чар. Пересоздаются при смене цвета. */
    private static ItemStack plain = ItemStack.EMPTY, shiny = ItemStack.EMPTY;
    private static DyeColor made;

    public static boolean lit(Entity e) {
        if (!ClientConfig.get().friendArmor || !(e instanceof PlayerEntity p)) return false;
        HudState.PlayerInfo info = HudState.player(p.getGameProfile().name());
        return info != null && info.friend();
    }

    public static DyeColor color() {
        return DyeColor.byId(ClientConfig.get().friendArmorColor, DyeColor.LIME);
    }

    /** Наш ли это предмет: такую броню второй раз не подменяем. */
    public static boolean isOurs(ItemStack stack) {
        return stack == plain || stack == shiny;
    }

    /** Крашеная кожа вместо брони друга: блеск чар остаётся, отделка — нет. */
    public static ItemStack leather(boolean glint) {
        DyeColor color = color();
        if (color != made) {
            plain = new ItemStack(Items.LEATHER_CHESTPLATE);
            plain.set(DataComponentTypes.DYED_COLOR, new DyedColorComponent(color.getEntityColor() & 0xFFFFFF));
            shiny = plain.copy();
            shiny.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
            made = color;
        }
        return glint ? shiny : plain;
    }
}
