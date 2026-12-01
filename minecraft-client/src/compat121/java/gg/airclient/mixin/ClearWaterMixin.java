package gg.airclient.mixin;

import gg.airclient.modules.WorldTweaks;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.WaterFogEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clear Water: pushes the underwater fog out to the render distance. */
@Mixin(WaterFogEnvironment.class)
public abstract class ClearWaterMixin {
	@Inject(method = "setupFog", at = @At("RETURN"))
	private void air$clearWater(FogData fog, Camera camera, ClientLevel level, float renderDistance, DeltaTracker delta, CallbackInfo ci) {
		if (!WorldTweaks.clearWater()) return;
		fog.environmentalStart = Math.max(fog.environmentalStart, renderDistance * 0.9f);
		fog.environmentalEnd = Math.max(fog.environmentalEnd, renderDistance);
	}
}
