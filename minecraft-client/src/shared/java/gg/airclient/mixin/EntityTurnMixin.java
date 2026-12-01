package gg.airclient.mixin;

import gg.airclient.modules.CameraMods;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freelook: while active, mouse movement turns the free camera and the player keeps facing where they were. */
@Mixin(Entity.class)
public abstract class EntityTurnMixin {
	@Inject(method = "turn", at = @At("HEAD"), cancellable = true)
	private void air$freelook(double yaw, double pitch, CallbackInfo ci) {
		if ((Object) this == Minecraft.getInstance().player && CameraMods.Freelook.active()) {
			CameraMods.Freelook.turn(yaw, pitch);
			ci.cancel();
		}
	}
}
