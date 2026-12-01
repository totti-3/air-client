package gg.airclient.mixin;

import gg.airclient.modules.Capes;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Shows the equipped Air Client cape on the local player. */
@Mixin(AbstractClientPlayer.class)
public abstract class PlayerSkinMixin {
	@Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
	private void air$cape(CallbackInfoReturnable<PlayerSkin> cir) {
		PlayerSkin replaced = gg.airclient.modules.Personal.skin((AbstractClientPlayer) (Object) this, cir.getReturnValue());
		if (replaced != null) cir.setReturnValue(replaced);
	}
}
