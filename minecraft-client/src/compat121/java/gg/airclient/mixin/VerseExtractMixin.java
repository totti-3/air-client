package gg.airclient.mixin;

import gg.airclient.modules.VerseCosmetics;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Headless on 1.21.11: no helmet, skull or pumpkin on a hidden head. */
@Mixin(AvatarRenderer.class)
public abstract class VerseExtractMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("RETURN"))
	private void air$headless(Avatar entity, AvatarRenderState state, float partial, CallbackInfo ci) {
		VerseCosmetics.afterExtract(state);
	}
}
