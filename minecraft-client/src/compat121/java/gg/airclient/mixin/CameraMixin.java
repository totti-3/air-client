package gg.airclient.mixin;

import gg.airclient.modules.CameraMods;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freelook on 1.21.11: after the camera is set up, orbit it around the player with the free angles. */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow private float eyeHeight;
	@Shadow private float eyeHeightOld;

	@Shadow protected abstract void setRotation(float yRot, float xRot);

	@Shadow protected abstract void setPosition(double x, double y, double z);

	@Shadow protected abstract void move(float zoom, float dy, float dx);

	@Shadow protected abstract float getMaxZoom(float cameraDist);

	@Inject(method = "setup", at = @At("TAIL"))
	private void air$freelook(Level level, Entity entity, boolean detached, boolean mirrored, float partialTick, CallbackInfo ci) {
		if (!CameraMods.Freelook.active() || entity == null) return;
		this.setRotation(CameraMods.Freelook.yaw(), CameraMods.Freelook.pitch());
		this.setPosition(Mth.lerp(partialTick, entity.xo, entity.getX()), Mth.lerp(partialTick, entity.yo, entity.getY()) + Mth.lerp(partialTick, this.eyeHeightOld, this.eyeHeight),
				Mth.lerp(partialTick, entity.zo, entity.getZ()));
		this.move(-this.getMaxZoom(CameraMods.Freelook.distance()), 0f, 0f);
	}
}
