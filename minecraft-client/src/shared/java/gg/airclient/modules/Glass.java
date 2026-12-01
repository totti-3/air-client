package gg.airclient.modules;

import gg.airclient.core.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Glass Player: players are drawn with an own shader that turns the body into reflective glass.
 * Purely a different look for the player model; armor, held items and capes are untouched.
 */
public final class Glass {
	private static GlassPlayer module;

	private Glass() {
	}

	/** The glass render type for one skin texture. */
	public static RenderType type(Identifier skin) {
		return gg.airclient.compat.Pipes.glass(skin);
	}

	public static boolean applies(AvatarRenderState state) {
		GlassPlayer m = module;
		if (m == null || !m.enabled()) return false;
		Minecraft mc = Minecraft.getInstance();
		return m.str("players").equals("everyone") || (mc.player != null && state.id == mc.player.getId());
	}

	/** The first-person hand is glass too. */
	public static boolean hands() {
		GlassPlayer m = module;
		return m != null && m.enabled() && m.bool("hands");
	}

	/** Model tint: colour = glass tint, alpha = opacity; the shader reads both from the vertex colour. */
	public static int tint() {
		GlassPlayer m = module;
		int alpha = Math.round(Math.max(0.15f, Math.min(0.99f, m.f("opacity"))) * 255f);
		return (alpha << 24) | (m.color("tint") & 0xFFFFFF);
	}

	public static final class GlassPlayer extends Module {
		public GlassPlayer() {
			module = this;
		}
	}
}
