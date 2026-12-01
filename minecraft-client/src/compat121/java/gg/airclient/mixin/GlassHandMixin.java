package gg.airclient.mixin;

import gg.airclient.modules.Glass;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Glass Player on 1.21.11: the first-person hand uses the glass render type as well. */
@Mixin(AvatarRenderer.class)
public abstract class GlassHandMixin {
	@Redirect(method = "renderHand", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;entityTranslucent(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/rendertype/RenderType;"))
	private RenderType air$glassHand(Identifier skin) {
		// Shader Hands wins over the glass hand: it is the more specific choice for the hand
		RenderType shade = gg.airclient.modules.Shade.handType(skin);
		if (shade != null) return shade;
		return Glass.hands() ? Glass.type(skin) : RenderTypes.entityTranslucent(skin);
	}
}
