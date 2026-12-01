package gg.airclient.mixin;

import gg.airclient.modules.WorldTweaks;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No Particles: new particles are dropped before they enter the engine. */
@Mixin(ParticleEngine.class)
public abstract class NoParticlesMixin {
	@Inject(method = "add", at = @At("HEAD"), cancellable = true)
	private void air$noParticles(Particle particle, CallbackInfo ci) {
		if (WorldTweaks.noParticles()) ci.cancel();
	}
}
