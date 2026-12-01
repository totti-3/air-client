package gg.airclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.airclient.modules.Knives;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Knives on 1.21.11: the first-person sword is drawn from separately moving parts instead of one item model. */
@Mixin(ItemInHandRenderer.class)
public abstract class KnifeTrickMixin {
	@Shadow
	private void swingArm(float attack, PoseStack pose, int sign, HumanoidArm arm) {
	}

	@Shadow
	public abstract void renderItem(LivingEntity entity, ItemStack stack, ItemDisplayContext context, PoseStack pose, SubmitNodeCollector collector, int light);

	/** The knife has its own hit animations: the vanilla swing is left out and only reported. */
	@Redirect(method = "renderArmWithItem", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;swingArm(FLcom/mojang/blaze3d/vertex/PoseStack;ILnet/minecraft/world/entity/HumanoidArm;)V"))
	private void air$swing(ItemInHandRenderer self, float attack, PoseStack pose, int sign, HumanoidArm arm, AbstractClientPlayer player, float partialTick, float pitch,
			InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack outerPose, SubmitNodeCollector collector, int light) {
		// the knife's own hit animation is started once per frame by Knives.frameTick, in any camera
		if (!Knives.ownsSwing(hand, stack)) this.swingArm(attack, pose, sign, arm);
	}

	@Redirect(method = "renderArmWithItem", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
	private void air$knife(ItemInHandRenderer self, LivingEntity entity, ItemStack item, ItemDisplayContext context, PoseStack pose, SubmitNodeCollector collector, int light,
			AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swing, ItemStack stack, float equip, PoseStack outerPose,
			SubmitNodeCollector outerCollector, int outerLight) {
		gg.airclient.modules.Viewmodel.item(pose, hand, stack);
		if (!Knives.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, 0, hand, stack)) this.renderItem(entity, item, context, pose, collector, light);
	}
}
