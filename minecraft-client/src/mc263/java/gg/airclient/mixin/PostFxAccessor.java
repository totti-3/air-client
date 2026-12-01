package gg.airclient.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;

/** Nothing to open up on 26.3: the game renderer has a public list of requested post effects. */
@Mixin(GameRenderer.class)
public interface PostFxAccessor {
}
