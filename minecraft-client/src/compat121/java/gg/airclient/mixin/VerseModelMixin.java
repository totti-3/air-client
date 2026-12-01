package gg.airclient.mixin;

import gg.airclient.modules.VerseCosmetics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Headless & Bone Leg on 1.21.11: hides the head and the swapped leg after the model is posed. */
@Mixin(HumanoidModel.class)
public abstract class VerseModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("RETURN"))
	private void air$headless(HumanoidRenderState state, CallbackInfo ci) {
		VerseCosmetics.afterPose((HumanoidModel<?>) (Object) this, state);
	}
}
