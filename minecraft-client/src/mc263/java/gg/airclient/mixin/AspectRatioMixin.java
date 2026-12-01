package gg.airclient.mixin;

import gg.airclient.modules.Shade;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.Projection;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Aspect Ratio on 26.3 (idea from Versefall, MIT): the world camera's perspective is built with the
 * chosen aspect, so the picture is stretched to the window; the hand follows when that option is on.
 */
@Mixin(Projection.class)
public abstract class AspectRatioMixin {
	@Shadow
	private boolean isMatrixDirty;
	@Shadow
	private float width;
	@Shadow
	private float height;
	@Unique
	private float air$builtAspect = Float.NaN;

	@Unique
	private float air$shape(float aspect) {
		GameRenderer renderer = Minecraft.getInstance().gameRenderer;
		if (renderer == null) return aspect;
		Projection self = (Projection) (Object) this;
		if (self == ((GameRendererAccessor) renderer).air$hudProjection()) return Shade.aspect(aspect, true);
		if (self == ((CameraAccessor) renderer.mainCamera()).air$projection()) return Shade.aspect(aspect, false);
		return aspect;
	}

	@Unique
	private void air$check() {
		if (this.height <= 0f) return;
		float want = air$shape(this.width / this.height);
		if (want != air$builtAspect) {
			air$builtAspect = want;
			this.isMatrixDirty = true;
		}
	}

	@Inject(method = "getMatrixVersion", at = @At("HEAD"))
	private void air$checkVersion(CallbackInfoReturnable<Long> cir) {
		air$check();
	}

	@Inject(method = "getMatrix", at = @At("HEAD"))
	private void air$checkMatrix(Matrix4f out, CallbackInfoReturnable<Matrix4f> cir) {
		air$check();
	}

	@ModifyArg(method = "getMatrix", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;setPerspective(FFFFZ)Lorg/joml/Matrix4f;", remap = false), index = 1)
	private float air$aspect(float aspect) {
		return air$shape(aspect);
	}
}
