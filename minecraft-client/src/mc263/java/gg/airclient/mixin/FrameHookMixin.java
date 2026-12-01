package gg.airclient.mixin;

import gg.airclient.AirClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Runs Air Client's per-frame work on 26.3 before the frame is put together. The HUD pass is not
 * a safe place for it: with the HUD hidden (F1) it does not run, and the shaders would switch off.
 */
@Mixin(GameRenderer.class)
public abstract class FrameHookMixin {
	@Inject(method = "extract", at = @At("HEAD"))
	private void air$frame(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
		AirClient.frameHook();
	}
}
