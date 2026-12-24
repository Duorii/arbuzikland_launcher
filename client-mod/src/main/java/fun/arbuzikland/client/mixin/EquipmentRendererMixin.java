package fun.arbuzikland.client.mixin;

import fun.arbuzikland.client.render.FriendArmor;
import net.minecraft.client.model.Model;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.equipment.EquipmentModel;
import net.minecraft.client.render.entity.equipment.EquipmentRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.equipment.EquipmentAsset;
import net.minecraft.item.equipment.EquipmentAssetKeys;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Рисует броню друга кожаной, в выбранном игроком цвете (см. FriendArmor). Элитры и прочее не трогает. */
@Mixin(EquipmentRenderer.class)
public abstract class EquipmentRendererMixin {
    @Shadow
    public abstract <S> void render(EquipmentModel.LayerType type, RegistryKey<EquipmentAsset> asset, Model<? super S> model,
            S state, ItemStack stack, MatrixStack matrices, OrderedRenderCommandQueue queue, int light, Identifier texture,
            int outlineColor, int order);

    @Inject(method = "render(Lnet/minecraft/client/render/entity/equipment/EquipmentModel$LayerType;Lnet/minecraft/registry/RegistryKey;"
            + "Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/item/ItemStack;"
            + "Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;"
            + "ILnet/minecraft/util/Identifier;II)V", at = @At("HEAD"), cancellable = true)
    private <S> void arbuzik$friendLeather(EquipmentModel.LayerType type, RegistryKey<EquipmentAsset> asset, Model<? super S> model,
            S state, ItemStack stack, MatrixStack matrices, OrderedRenderCommandQueue queue, int light, Identifier texture,
            int outlineColor, int order, CallbackInfo ci) {
        if (type != EquipmentModel.LayerType.HUMANOID && type != EquipmentModel.LayerType.HUMANOID_LEGGINGS) return;
        if (!(state instanceof PlayerEntityRenderState player) || !player.getDataOrDefault(FriendArmor.FRIEND, false)) return;
        if (FriendArmor.isOurs(stack)) return;
        ci.cancel();
        render(type, EquipmentAssetKeys.LEATHER, model, state, FriendArmor.leather(stack.hasGlint()), matrices, queue, light,
                texture, outlineColor, order);
    }
}
