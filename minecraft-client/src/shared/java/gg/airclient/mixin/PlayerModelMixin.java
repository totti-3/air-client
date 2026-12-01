package gg.airclient.mixin;

import gg.airclient.modules.Emotes;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Emotes: re-poses the local player's model after vanilla has animated it. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("RETURN"))
	private void air$emote(AvatarRenderState state, CallbackInfo ci) {
		gg.airclient.modules.Knives.applyArm((PlayerModel) (Object) this, state);
		Emotes.apply((PlayerModel) (Object) this, state);
	}
}
