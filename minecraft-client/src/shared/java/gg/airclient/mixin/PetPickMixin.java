package gg.airclient.mixin;

import gg.airclient.modules.Pets;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pets exist only on this client: the crosshair passes through them, so they can never be attacked or used. */
@Mixin(Entity.class)
public abstract class PetPickMixin {
	@Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
	private void air$notPickable(CallbackInfoReturnable<Boolean> cir) {
		if (Pets.isPet((Entity) (Object) this)) cir.setReturnValue(false);
	}

	@Inject(method = "canBeHitByProjectile", at = @At("HEAD"), cancellable = true)
	private void air$noProjectiles(CallbackInfoReturnable<Boolean> cir) {
		if (Pets.isPet((Entity) (Object) this)) cir.setReturnValue(false);
	}
}
