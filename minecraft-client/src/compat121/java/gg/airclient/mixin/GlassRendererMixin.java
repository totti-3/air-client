package gg.airclient.mixin;

import gg.airclient.modules.Glass;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Glass Player on 1.21.11: swaps the render type and tint of the player model while the module is on. */
@Mixin(LivingEntityRenderer.class)
public abstract class GlassRendererMixin {
	@Shadow
	public abstract Identifier getTextureLocation(LivingEntityRenderState state);

	@Inject(method = "getRenderType", at = @At("RETURN"), cancellable = true)
	private void air$glassType(LivingEntityRenderState state, boolean visible, boolean translucent, boolean glowing, CallbackInfoReturnable<RenderType> cir) {
		// only the normally visible body; invisible players and outline-only passes stay vanilla
		if (visible && cir.getReturnValue() != null && !gg.airclient.modules.Shade.ghosting() && state instanceof AvatarRenderState avatar && Glass.applies(avatar)) {
			cir.setReturnValue(Glass.type(this.getTextureLocation(state)));
			return;
		}
		if (visible && cir.getReturnValue() != null) {
			RenderType shade = gg.airclient.modules.Shade.entityType(state, this.getTextureLocation(state));
			if (shade != null) cir.setReturnValue(shade);
		}
	}

	@Inject(method = "getModelTint", at = @At("RETURN"), cancellable = true)
	private void air$glassTint(LivingEntityRenderState state, CallbackInfoReturnable<Integer> cir) {
		if (gg.airclient.modules.Shade.ghosting()) cir.setReturnValue(gg.airclient.modules.Shade.ghostTint());
		else if (state instanceof AvatarRenderState avatar && Glass.applies(avatar)) cir.setReturnValue(Glass.tint());
	}
}
