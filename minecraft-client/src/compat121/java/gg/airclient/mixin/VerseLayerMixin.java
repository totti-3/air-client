package gg.airclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.airclient.modules.VerseCosmetics;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.WingsLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bone leg and head wear on 1.21.11: drawn in the player's layer pass, where the model is already posed. */
@Mixin(WingsLayer.class)
public abstract class VerseLayerMixin {
	@Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V", at = @At("HEAD"))
	private void air$cosmetics(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidRenderState state, float yRot, float xRot, CallbackInfo ci) {
		if (((RenderLayer<?, ?>) (Object) this).getParentModel() instanceof HumanoidModel<?> model) VerseCosmetics.submitLayer(pose, collector, light, state, model);
	}
}
