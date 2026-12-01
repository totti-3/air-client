package gg.airclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.airclient.modules.Viewmodel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Low Fire on 1.21.11: the fire overlay is drawn lower, the pose is restored right after. */
@Mixin(ScreenEffectRenderer.class)
public abstract class LowFireMixin {
	@Inject(method = "renderFire", at = @At("HEAD"))
	private static void air$lower(PoseStack pose, MultiBufferSource buffers, TextureAtlasSprite sprite, CallbackInfo ci) {
		pose.pushPose();
		float down = Viewmodel.fireOffset();
		if (down != 0f) pose.translate(0f, -down, 0f);
	}

	@Inject(method = "renderFire", at = @At("RETURN"))
	private static void air$restore(PoseStack pose, MultiBufferSource buffers, TextureAtlasSprite sprite, CallbackInfo ci) {
		pose.popPose();
	}
}
