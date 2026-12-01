package gg.airclient.mixin;

import gg.airclient.modules.CameraMods;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom on 26.x: scales the field of view the camera calculates. */
@Mixin(Camera.class)
public abstract class FovMixin {
	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void air$zoom(float partialTick, CallbackInfoReturnable<Float> cir) {
		float m = CameraMods.Zoom.multiplier();
		if (m != 1f) cir.setReturnValue(cir.getReturnValue() * m);
	}
}
