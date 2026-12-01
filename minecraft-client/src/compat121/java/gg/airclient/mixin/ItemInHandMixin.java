package gg.airclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.airclient.modules.Knives;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Knives on 1.21.11, third person: your own knife is drawn from its parts in a proper grip, with tricks and hit animations. */
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandMixin {
	@Redirect(method = "submitArmWithItem", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
	private void air$knife(ItemStackRenderState item, PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline, ArmedEntityRenderState state,
			ItemStackRenderState itemState, ItemStack stack, HumanoidArm arm, PoseStack outerPose, SubmitNodeCollector outerCollector, int outerLight) {
		int id = state instanceof AvatarRenderState avatar ? avatar.id : Integer.MIN_VALUE;
		if (!Knives.submitThird(pose, collector, light, overlay, outline, arm, id, stack)) item.submit(pose, collector, light, overlay, outline);
	}
}
