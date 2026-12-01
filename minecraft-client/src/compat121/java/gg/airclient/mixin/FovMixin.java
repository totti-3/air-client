package gg.airclient.mixin;

import gg.airclient.modules.CameraMods;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Zoom on 1.21.11: scales the field of view the world is rendered with. */
@Mixin(GameRenderer.class)
public abstract class FovMixin {
	@Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
	private void air$zoom(Camera camera, float partialTick, boolean useFovSetting, CallbackInfoReturnable<Float> cir) {
		float m = CameraMods.Zoom.multiplier();
		if (m != 1f && useFovSetting) cir.setReturnValue(cir.getReturnValue() * m);
	}
}
