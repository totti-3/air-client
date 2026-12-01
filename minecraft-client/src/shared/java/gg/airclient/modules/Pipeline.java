package gg.airclient.modules;

import com.mojang.blaze3d.platform.NativeImage;
import gg.airclient.AirClient;
import gg.airclient.compat.Compat;
import gg.airclient.core.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.Arrays;

/**
 * Air Client's shader pipeline: one full-screen post effect that adds a procedural sky, screen-space
 * reflections on wet ground, bloom, colour grading, colour mood, vignette, chromatic aberration, film
 * grain and motion blur to the rendered world.
 *
 * Minecraft's post effects only accept fixed uniforms from their JSON file, so every parameter -
 * including the camera angles the reflections and the sky need - is written into a tiny texture that
 * the shaders read each frame.
 */
public final class Pipeline {
	/** Post effects find texture inputs under textures/effect/&lt;name&gt;.png. */
	private static final Identifier CONFIG = Identifier.fromNamespaceAndPath("airclient", "textures/effect/pipeline_config.png");
	private static final int TEXELS = 16;
	private static DynamicTexture texture;
	private static final int[] current = new int[TEXELS];
	private static final int[] next = new int[TEXELS];
	private static final long startedAt = System.currentTimeMillis();
	/** self-test only: 1 depth, 2 normals, 3 upward-facing surfaces */
	public static int debugView;
	/** self-test only: stops the animation clock, so the config texture is not re-uploaded every frame */
	public static boolean freezeTime;

	private Pipeline() {
	}

	/** A complete look: everything the pipeline needs, so one enum value can restyle the game. */
	private record Look(int skyStyle, double skyIntensity, int sky1, int sky2, double bloom, double threshold, double saturation, double contrast, int tint, double tintStrength,
			double vignette, double chromatic) {
	}

	private static Look look(String name) {
		return switch (name) {
			// orange energy veins, warm and heavy
			case "ember" -> new Look(1, 1.0, 0xFF8A1A, 0x7A2A05, 0.42, 0.72, 1.22, 1.12, 0xFFB070, 0.3, 0.4, 0.15);
			// cyan and magenta, strong bloom
			case "neon" -> new Look(1, 0.9, 0x38E8FF, 0xB018FF, 0.5, 0.68, 1.4, 1.1, 0x9FD8FF, 0.25, 0.35, 0.3);
			// purple nebula with stars
			case "void" -> new Look(3, 1.0, 0x9B4DFF, 0x2A6BFF, 0.42, 0.7, 1.2, 1.15, 0xB79BFF, 0.3, 0.5, 0.1);
			// green and teal aurora, cold
			case "frost" -> new Look(2, 1.0, 0x4DFFC3, 0x4D9BFF, 0.4, 0.72, 1.1, 1.05, 0xA8E0FF, 0.25, 0.3, 0.05);
			default -> null;
		};
	}

	/** The visual module: everything except motion blur, which has its own switch. */
	public static final class Shaders extends Module {
	}

	/** Depth of Field: lens blur away from the focus distance; runs in the same post effect. */
	public static final class DepthOfField extends Module {
	}

	/** Sun Rays: screen-space light shafts from the sun (or the moon); runs in the same post effect. */
	public static final class SunRays extends Module {
	}

	/** Direction to the sun in world space for a time of day (x east, y up). */
	static double[] sunDirection(long dayTime) {
		double f = ((dayTime % 24000L) / 24000.0 - 0.25 + 1.0) % 1.0;
		double smoothed = 1.0 - (Math.cos(f * Math.PI) + 1.0) / 2.0;
		double angle = (f + (smoothed - f) / 3.0) * Math.PI * 2;
		return new double[]{-Math.sin(angle), Math.cos(angle), 0};
	}

	/** Must run on the render thread once the texture manager exists. */
	public static void init() {
		if (texture != null) return;
		texture = new DynamicTexture(() -> "airclient shader pipeline config", new NativeImage(TEXELS, 1, true));
		Minecraft.getInstance().getTextureManager().register(CONFIG, texture);
		Arrays.fill(current, -1);
	}

	private static int channel(double v) {
		return (int) Math.round(Math.max(0, Math.min(1, v)) * 255.0);
	}

	private static int texel(double r, double g, double b, double a) {
		return (channel(a) << 24) | (channel(r) << 16) | (channel(g) << 8) | channel(b);
	}

	/** Two 16-bit values in one texel: (hi, lo, hi, lo). */
	private static int texel16(double a, double b) {
		int x = (int) Math.round(Math.max(0, Math.min(1, a)) * 65535.0), y = (int) Math.round(Math.max(0, Math.min(1, b)) * 65535.0);
		return ((y & 0xFF) << 24) | ((x >> 8) << 16) | ((x & 0xFF) << 8) | (y >> 8);
	}

	private static int rgbTexel(int rgb, double a) {
		return (channel(a) << 24) | (rgb & 0xFFFFFF);
	}

	/**
	 * Writes this frame's parameters and returns the post effect to run, or null when nothing is on.
	 *
	 * @param layoutDialect true for the 26.x shader dialect
	 */
	public static Identifier frame(boolean layoutDialect) {
		Minecraft mc = Minecraft.getInstance();
		if (texture == null || mc.level == null) return null;
		Module fx = AirClient.modules().get("shaders");
		Module blur = AirClient.modules().get("motion-blur");
		Module dof = AirClient.modules().get("depth-of-field");
		Module rays = AirClient.modules().get("sun-rays");
		VerseVisuals.DeathEffect death = VerseVisuals.death();
		if (!fx.enabled() && !blur.enabled() && !dof.enabled() && !rays.enabled() && death == null) return null;

		boolean on = fx.enabled();
		Look look = on ? look(fx.str("look")) : null;
		double strength = on ? fx.num("strength") : 0;
		double motion = blur.enabled() ? 0.3 + blur.num("strength") * 0.14 : 0;

		boolean bloom = on && fx.bool("bloom");
		double bloomIntensity = look != null ? look.bloom * strength : fx.num("bloomIntensity");
		next[0] = texel(bloom ? bloomIntensity : 0, on ? (look != null ? look.threshold : fx.num("bloomThreshold")) : 1, on ? fx.num("bloomRadius") : 0, motion);

		double sat = !on ? 1 : look != null ? 1 + (look.saturation - 1) * strength : fx.num("saturation");
		double con = !on ? 1 : look != null ? 1 + (look.contrast - 1) * strength : fx.num("contrast");
		double vig = !on ? 0 : look != null ? look.vignette * strength : fx.num("vignette");
		next[1] = texel(sat / 2, con / 2, on ? fx.num("brightness") / 2 : 0.5, vig);

		int tint = look != null ? look.tint : fx.color("tintColor");
		double tintStrength = !on ? 0 : look != null ? look.tintStrength * strength : fx.bool("tint") ? fx.num("tintStrength") : 0;
		next[2] = rgbTexel(tint, tintStrength);

		// wet ground: always, or following the weather
		double wet = 0;
		if (on) {
			double rain = mc.level.getRainLevel(1f);
			wet = switch (fx.str("reflections")) {
				case "always" -> 1;
				case "rain" -> rain;
				default -> 0;
			} * fx.num("reflectionStrength");
		}
		double grain = on ? fx.num("grain") : 0;
		double seconds = freezeTime ? 0 : (System.currentTimeMillis() - startedAt) / 1000.0;
		next[3] = texel(!on ? 0 : look != null ? look.chromatic * strength : fx.num("chromatic"), grain, grain > 0 ? (seconds * 7 % 1.0) : 0, wet);

		float yaw = Compat.cameraYaw() % 360f;
		if (yaw < 0) yaw += 360f;
		next[4] = texel16((Compat.cameraPitch() + 90.0) / 180.0, yaw / 360.0);
		double tan = Math.tan(Math.toRadians(Compat.fov()) / 2.0);
		double aspect = mc.getWindow().getWidth() / (double) Math.max(1, mc.getWindow().getHeight());
		next[5] = texel16(tan / 4.0, aspect / 4.0);

		int style = !on ? 0 : look != null ? look.skyStyle : switch (fx.str("sky")) {
			case "energy" -> 1;
			case "aurora" -> 2;
			case "nebula" -> 3;
			// skies ported from Versefall (MIT): they replace the whole sky
			case "northern" -> 4;
			case "starfall" -> 5;
			case "storm" -> 6;
			case "blackhole" -> 7;
			default -> 0;
		};
		double skyIntensity = !on ? 0 : look != null ? look.skyIntensity * strength : fx.num("skyIntensity");
		boolean animate = style != 0 || wet > 0;
		int packedTime = texel16(0, animate ? (seconds % 600.0) / 600.0 : 0);
		next[6] = (packedTime & 0xFF0000FF) | (channel(style / 8.0) << 16) | (channel(skyIntensity) << 8);
		next[7] = rgbTexel(look != null ? look.sky1 : fx.color("skyColor1"), on ? fx.num("ripples") : 0);
		next[8] = rgbTexel(look != null ? look.sky2 : fx.color("skyColor2"), debugView / 8.0);
		next[9] = texel(Compat.REVERSE_DEPTH ? 1 : 0, 0, 0, 0);
		next[10] = !dof.enabled() ? 0 : texel(dof.num("strength"), dof.str("focus").equals("distance") ? 1 : 0, dof.num("distance") / 256.0, dof.num("range") / 64.0);
		double rayStrength = 0;
		double[] sun = sunDirection(Compat.dayTime());
		boolean moon = false;
		if (rays.enabled() && mc.level.dimension() == net.minecraft.world.level.Level.OVERWORLD) {
			if (sun[1] < -0.05 && rays.bool("moon")) {
				sun = new double[]{-sun[0], -sun[1], -sun[2]};
				moon = true;
			}
			// fade the rays out while the light source sets, and under clouds of rain
			rayStrength = rays.num("strength") / 1.5 * Math.max(0, Math.min(1, (sun[1] + 0.05) / 0.2)) * (1 - 0.8 * mc.level.getRainLevel(1f)) * (moon ? 0.45 : 1);
		}
		next[11] = texel(rayStrength, rays.num("length") / 2.0, sun[0] * 0.5 + 0.5, sun[1] * 0.5 + 0.5);
		next[12] = texel(sun[2] * 0.5 + 0.5, moon ? 1 : 0, 0, 0);
		if (death != null) {
			// the death effect from Versefall, played inside this pass
			float t = death.seconds();
			int[] deathTint = death.tints();
			double drained = 0.9 * Math.max(0, Math.min(1, t / 1.4)) * Math.max(0, Math.min(1, t / 1.4));
			next[13] = texel16(t / 16.0, death.beat() / 2.0);
			next[14] = rgbTexel(deathTint[0], drained);
			next[15] = rgbTexel(deathTint[1], (1 + death.mode() + (death.cracks() ? 4 : 0)) / 8.0);
		} else {
			next[13] = 0;
			next[14] = 0;
			next[15] = 0;
		}

		if (!Arrays.equals(current, next)) {
			NativeImage img = texture.getPixels();
			if (img != null) {
				for (int i = 0; i < TEXELS; i++) img.setPixel(i, 0, next[i]);
				texture.upload();
				System.arraycopy(next, 0, current, 0, TEXELS);
			}
		}
		return Identifier.fromNamespaceAndPath("airclient", layoutDialect ? "pipeline_l" : "pipeline");
	}
}
