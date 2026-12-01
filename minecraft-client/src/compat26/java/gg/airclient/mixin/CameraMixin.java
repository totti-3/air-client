package gg.airclient.mixin;

import gg.airclient.modules.CameraMods;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freelook on 26.x: right after the camera is aligned with the player, orbit it around the player with the free angles. */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow private float eyeHeight;
	@Shadow private float eyeHeightOld;

	@Shadow public abstract Entity entity();

	@Shadow protected abstract void setRotation(float yRot, float xRot);

	@Shadow protected abstract void setPosition(double x, double y, double z);

	@Shadow protected abstract void move(float zoom, float dy, float dx);

	@Shadow protected abstract float getMaxZoom(float cameraDist);

	// alignWithEntity runs before the view matrix and the culling frustum are built, so they pick up the free angles
	@Inject(method = "alignWithEntity", at = @At("RETURN"))
	private void air$freelook(float partialTick, CallbackInfo ci) {
		Entity entity = this.entity();
		if (!CameraMods.Freelook.active() || entity == null) return;
		this.setRotation(CameraMods.Freelook.yaw(), CameraMods.Freelook.pitch());
		this.setPosition(Mth.lerp(partialTick, entity.xo, entity.getX()), Mth.lerp(partialTick, entity.yo, entity.getY()) + Mth.lerp(partialTick, this.eyeHeightOld, this.eyeHeight),
				Mth.lerp(partialTick, entity.zo, entity.getZ()));
		this.move(-this.getMaxZoom(CameraMods.Freelook.distance()), 0f, 0f);
	}

	/** Camera Motion: landing dip and jump lift-off in first person. */
	@Inject(method = "alignWithEntity", at = @At("RETURN"))
	private void air$cameraMotion(float partialTick, CallbackInfo ci) {
		float dy = gg.airclient.modules.Viewmodel.cameraOffset();
		if (dy != 0f) this.move(0f, dy, 0f);
	}
}
