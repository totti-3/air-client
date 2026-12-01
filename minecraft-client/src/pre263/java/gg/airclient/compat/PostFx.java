package gg.airclient.compat;

import gg.airclient.mixin.PostFxAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.Identifier;

/** Full-screen post effects on 1.21.11: the single post-effect slot of the game renderer. */
public final class PostFx {
	/** 1.21.11 shaders use plain in/out, 26.x shaders use explicit locations. */
	public static final boolean LAYOUT_DIALECT = !Compat.FAMILY.startsWith("1.");
	/** These versions request the effect from the HUD pass. */
	public static final boolean OWN_FRAME_HOOK = false;

	private PostFx() {
	}

	/** Call once per frame with the effect that should be active (or null). Never replaces a vanilla effect. */
	public static void frame(Identifier wanted) {
		GameRenderer gr = Minecraft.getInstance().gameRenderer;
		Identifier current = gr.currentPostEffect();
		boolean ours = current != null && current.getNamespace().equals("airclient");
		if (wanted == null) {
			if (ours) gr.clearPostEffect();
		} else if (current == null || (ours && !current.equals(wanted))) {
			((PostFxAccessor) gr).air$setPostEffect(wanted);
		}
	}
}
