package gg.airclient.mixin;

import gg.airclient.modules.Shade;
import net.minecraft.client.renderer.CachedPerspectiveProjectionMatrixBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Aspect Ratio on 1.21.11, the hand: its projection gets a width that gives the chosen aspect. */
@Mixin(CachedPerspectiveProjectionMatrixBuffer.class)
public abstract class HandAspectMixin {
	@ModifyVariable(method = "getBuffer", at = @At("HEAD"), ordinal = 0, argsOnly = true)
	private int air$width(int width, int widthAgain, int height) {
		if (height <= 0) return width;
		float want = Shade.aspect(width / (float) height, true);
		return Math.max(1, Math.round(height * want));
	}
}
