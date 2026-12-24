package fun.arbuzikland.client.mixin;

import fun.arbuzikland.client.render.FriendArmor;
import net.minecraft.client.model.Model;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.equipment.EquipmentModel;
import net.minecraft.client.render.entity.equipment.EquipmentModelLoader;
import net.minecraft.client.render.entity.equipment.EquipmentRenderer;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.item.equipment.EquipmentAsset;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Поверх брони друга рисует слой подсветки той же моделью (см. FriendArmor). */
@Mixin(EquipmentRenderer.class)
public abstract class EquipmentRendererMixin {
    /** Подсветка идёт после всех слоёв брони, блеска чар и отделки. */
    private static final int AFTER_ARMOR = 16;

    @Shadow @Final private EquipmentModelLoader equipmentModelLoader;

    @Inject(method = "render(Lnet/minecraft/client/render/entity/equipment/EquipmentModel$LayerType;Lnet/minecraft/registry/RegistryKey;"
            + "Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lnet/minecraft/item/ItemStack;"
            + "Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;"
            + "ILnet/minecraft/util/Identifier;II)V", at = @At("TAIL"))
    private <S> void arbuzik$lightFriend(EquipmentModel.LayerType type, RegistryKey<EquipmentAsset> asset, Model<? super S> model,
            S state, ItemStack stack, MatrixStack matrices, OrderedRenderCommandQueue queue, int light, Identifier texture,
            int outlineColor, int order, CallbackInfo ci) {
        if (type != EquipmentModel.LayerType.HUMANOID && type != EquipmentModel.LayerType.HUMANOID_LEGGINGS) return;
        if (!(state instanceof PlayerEntityRenderState player) || !player.getDataOrDefault(FriendArmor.FRIEND, false)) return;
        List<EquipmentModel.Layer> layers = equipmentModelLoader.get(asset).getLayers(type);
        if (layers.isEmpty()) return;
        FriendArmor.mask(layers.getFirst().getFullTextureId(type)).ifPresent(mask -> queue.getBatchingQueue(order + AFTER_ARMOR)
                .submitModel(model, state, matrices, RenderLayers.armorTranslucent(mask), light, OverlayTexture.DEFAULT_UV,
                        FriendArmor.COLOR, null, outlineColor, null));
    }
}
