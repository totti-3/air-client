package gg.airclient.mixin;

import gg.airclient.modules.Viewmodel;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Low Fire: each fire quad is built from a moved copy of its matrix. The quads are built later than
 * they are submitted, so the shared pose itself is never touched.
 */
@Mixin(ScreenEffectRenderer.class)
public abstract class LowFireMixin {
	@ModifyVariable(method = "buildFireQuad", at = @At("HEAD"), argsOnly = true)
	private static Matrix4f air$lowerFire(Matrix4f matrix) {
		float down = Viewmodel.fireOffset();
		return down == 0f ? matrix : new Matrix4f(matrix).translateLocal(0f, -down, 0f);
	}
}
