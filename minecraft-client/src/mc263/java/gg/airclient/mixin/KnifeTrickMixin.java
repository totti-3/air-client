package gg.airclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.airclient.modules.Knives;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Knives on 26.3: the first-person sword is drawn from separately moving parts instead of one item model. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class KnifeTrickMixin {
	@Shadow
	private void swingArm(float attack, PoseStack pose, int sign, HumanoidArm arm) {
	}

	/** The knife has its own hit animations: the vanilla swing is left out and only reported. */
	@Redirect(method = "submitArmWithItem", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;swingArm(FLcom/mojang/blaze3d/vertex/PoseStack;ILnet/minecraft/world/entity/HumanoidArm;)V"))
	private void air$swing(FirstPersonHandsAndItemsRenderer self, float attack, PoseStack pose, int sign, HumanoidArm arm, PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
			float partialTick, float pitch, InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack outerPose, SubmitNodeCollector outerCollector, int outerLight) {
		// the knife's own hit animation is started once per frame by Knives.frameTick, in any camera
		if (!Knives.ownsSwing(hand, stack)) this.swingArm(attack, pose, sign, arm);
	}

	@Redirect(method = "submitArmWithItem", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
	private void air$knife(ItemStackRenderState state, PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline, PlayerRenderState player,
			FirstPersonHandsAndItemsRenderState hands, float partialTick, float pitch, InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack outerPose,
			SubmitNodeCollector outerCollector, int outerLight) {
		gg.airclient.modules.Viewmodel.item(pose, hand, stack);
		if (!Knives.submit(pose, collector, light, overlay, outline, hand, stack)) state.submit(pose, collector, light, overlay, outline);
	}
}
