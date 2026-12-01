package gg.airclient.mixin;

import gg.airclient.modules.Personal;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Name Changer: your own nametag (visible to you in third person). */
@Mixin(EntityRenderer.class)
public abstract class NameChangerMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V", at = @At("RETURN"))
	private void air$nametag(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
		if (entity == Minecraft.getInstance().player && state.nameTag != null) state.nameTag = Personal.rename(state.nameTag, "nametag");
	}
}
