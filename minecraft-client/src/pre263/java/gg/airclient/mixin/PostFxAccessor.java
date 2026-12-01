package gg.airclient.mixin;

import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets Motion Blur switch on a post effect (up to 26.2 the game exposes no public way). */
@Mixin(GameRenderer.class)
public interface PostFxAccessor {
	@Invoker("setPostEffect")
	void air$setPostEffect(Identifier id);
}
