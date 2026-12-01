package gg.airclient.mixin;

import gg.airclient.modules.Shade;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Aspect Ratio on 1.21.11: the world's perspective is built with the chosen aspect and stretched to the window. */
@Mixin(GameRenderer.class)
public abstract class AspectRatioMixin {
	@ModifyArg(method = "getProjectionMatrix", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;perspective(FFFF)Lorg/joml/Matrix4f;", remap = false), index = 1)
	private float air$aspect(float aspect) {
		return Shade.aspect(aspect, false);
	}
}
