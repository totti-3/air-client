package gg.airclient.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Full-screen post effects on 26.3: effects are requested per frame through a public list. */
public final class PostFx {
	public static final boolean LAYOUT_DIALECT = true;
	/** The frame hook mixin drives the effect on this version, independent of the HUD. */
	public static final boolean OWN_FRAME_HOOK = true;

	private PostFx() {
	}

	/** Call once per frame, before the frame is extracted, with the effect that should be active (or null). */
	public static void frame(Identifier wanted) {
		if (wanted == null) return;
		List<Identifier> requested = Minecraft.getInstance().gameRenderer.getRequestedPostEffects();
		if (!requested.contains(wanted)) requested.add(wanted);
	}
}
