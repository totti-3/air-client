package gg.airclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import gg.airclient.modules.Capes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.WingsLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cosmetic wings: when the vanilla wings layer runs for the local player, two large textured wing
 * planes are drawn on the back and flap slowly. Nothing the game uses for gameplay is touched.
 */
@Mixin(WingsLayer.class)
public abstract class WingsLayerMixin {
	@Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V", at = @At("HEAD"))
	private void air$wings(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidRenderState state, float yRot, float xRot, CallbackInfo ci) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !(state instanceof AvatarRenderState avatar) || avatar.id != mc.player.getId()) return;
		Identifier texture = Capes.wingsTexture();
		if (texture == null) return;
		float flap = (float) Math.sin(System.currentTimeMillis() / 520.0);
		// faster, wider beats while gliding or falling
		float open = state.isFallFlying ? 8f : 30f + 12f * flap;
		for (int side = -1; side <= 1; side += 2) {
			final float s = side;
			pose.pushPose();
			// model space: y points down, the back is +z, one unit is one block
			pose.translate(s * 0.05f, 0.16f, 0.13f);
			gg.airclient.compat.Compat.rotate(pose, Axis.YP, (-s * open));
			gg.airclient.compat.Compat.rotate(pose, Axis.ZP, (s * 6f * flap));
			collector.submitCustomGeometry(pose, RenderTypes.entityCutout(texture), (p, vc) -> air$wing(p, vc, s, light));
			pose.popPose();
		}
	}

	/** One wing: a quad whose texture has its root at the left edge, mirrored for the other side. */
	private static void air$wing(PoseStack.Pose pose, VertexConsumer vc, float side, int light) {
		float w = 1.55f, top = -0.78f, bottom = 0.8f;
		air$vertex(pose, vc, 0f, top, 0f, 0f, light);
		air$vertex(pose, vc, 0f, bottom, 0f, 1f, light);
		air$vertex(pose, vc, side * w, bottom, 1f, 1f, light);
		air$vertex(pose, vc, side * w, top, 1f, 0f, light);
	}

	private static void air$vertex(PoseStack.Pose pose, VertexConsumer vc, float x, float y, float u, float v, int light) {
		vc.addVertex(pose, x, y, 0f).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0f, 0f, 1f);
	}
}
