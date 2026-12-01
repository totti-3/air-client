package gg.airclient.mixin;

import gg.airclient.modules.WorldTweaks;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.environment.AtmosphericFogEnvironment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fog Control: moves the distance fog of the open air. */
@Mixin(AtmosphericFogEnvironment.class)
public abstract class FogControlMixin {
	@Inject(method = "setupFog", at = @At("RETURN"))
	private void air$fog(FogData fog, Camera camera, ClientLevel level, float renderDistance, DeltaTracker delta, CallbackInfo ci) {
		WorldTweaks.fog(fog, renderDistance);
	}
}
