package gg.airclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.airclient.modules.Viewmodel;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Viewmodel, Low Shield, Low Axe and Swing Speed on 26.3: first-person hand placement and swing timing. */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class ViewmodelMixin {
	@Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
	private void air$viewmodel(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float partialTick, float pitch, InteractionHand hand, float swing, ItemStack stack,
			float equip, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
		Viewmodel.hands(pose, hand, stack);
	}

	// the third float argument is the swing progress
	@ModifyVariable(method = "submitArmWithItem", at = @At("HEAD"), ordinal = 2, argsOnly = true)
	private float air$swingSpeed(float swing, PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float partialTick, float pitch, InteractionHand hand, float swingAgain,
			ItemStack stack) {
		return Viewmodel.swing(hand, stack, swing);
	}

	// the fourth float argument is the equip progress (how far the hand is lowered)
	@ModifyVariable(method = "submitArmWithItem", at = @At("HEAD"), ordinal = 3, argsOnly = true)
	private float air$equip(float equip) {
		return Viewmodel.equip(equip);
	}
}
