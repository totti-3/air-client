package gg.airclient.mixin;

import gg.airclient.AirClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs Air Client's per-frame work on 1.21.11 before the frame is drawn, also while the HUD is hidden (F1). */
@Mixin(GameRenderer.class)
public abstract class FrameHookMixin {
	@Inject(method = "render", at = @At("HEAD"))
	private void air$frame(DeltaTracker delta, boolean renderLevel, CallbackInfo ci) {
		AirClient.frameHook();
	}
}
