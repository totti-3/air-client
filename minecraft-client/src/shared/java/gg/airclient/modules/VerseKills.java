package gg.airclient.modules;

import gg.airclient.compat.Compat;
import gg.airclient.core.Module;
import gg.airclient.fx.Fx;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.gfx.Glow3D;
import gg.airclient.track.Combat;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The cinematic kill effects of "Versefall" (MIT licence, (c) VerseFall-Development; see
 * META-INF/licenses/versefall-MIT.txt), rebuilt for Minecraft 26.3: Shatter, Soul Rift, Thunderclap,
 * Black Hole, Disintegrate and Judgement, and from Versefall 1.4 Soul Spiral, Crystal Burst, Nova Ring and
 * Ascend (3D shapes through Glow3D). Timings, shapes and sounds follow the original. Versefall
 * re-renders the victim's model mesh; Air Client has no mesh snapshot, so the body is broken up into
 * glowing shards and dust drawn with Air Client's own projected renderer instead. Purely visual.
 */
public final class VerseKills {
	private VerseKills() {
	}

	public static final String[] KINDS = {"shatter", "soul", "thunder", "blackhole", "disintegrate", "judgement", "spiral", "crystal", "nova", "ascend"};
	private static final float[] LIFE = {1.7f, 2.4f, 1.2f, 1.7f, 2.1f, 1.8f, 2.0f, 1.7f, 1.6f, 2.4f};
	private static final Minecraft mc = Minecraft.getInstance();
	private static final float[] a = new float[3], b = new float[3];
	private static final Random RNG = new Random();

	private static final class Effect {
		int type, fired;
		double x, y, z;
		float height, width, windX, windZ;
		long born, seed;
		int c1, c2;
	}

	public static final class KillEffectsPlus extends Module implements Combat.Listener {
		private final List<Effect> effects = new ArrayList<>();
		private long flashAt = -1;
		public int spawned, lastType = -1, drawnFrames;

		@Override
		public void onKill(LivingEntity target, Vec3 pos) {
			if (bool("playersOnly") && !(target instanceof Player)) return;
			spawn(pick(), target.position(), target.getBbHeight(), target.getBbWidth());
		}

		/** Self-test: plays an effect a few blocks in front of the player. */
		public void preview(int type) {
			if (mc.player == null) return;
			Vec3 look = Vec3.directionFromRotation(0f, mc.player.getYRot());
			spawn(type >= 0 && type < KINDS.length ? type : pick(), mc.player.position().add(look.scale(4.5)), 1.8f, 0.6f);
		}

		public int active() {
			return effects.size();
		}

		private int pick() {
			String s = str("effect");
			for (int i = 0; i < KINDS.length; i++) if (KINDS[i].equals(s)) return i;
			return RNG.nextInt(KINDS.length);
		}

		private int[] tints() {
			return switch (str("colors")) {
				case "white" -> new int[] {0xFFFFFFFF, 0xFFDDE6FF};
				case "custom" -> new int[] {color("color1"), color("color1")};
				case "two" -> new int[] {color("color1"), color("color2")};
				default -> new int[] {Colors.ACCENT, Colors.lerp(Colors.ACCENT, 0xFFFFFFFF, 0.45f)};
			};
		}

		private void spawn(int type, Vec3 at, float height, float width) {
			Effect e = new Effect();
			e.type = type;
			e.x = at.x;
			e.y = at.y;
			e.z = at.z;
			e.height = height;
			e.width = Math.max(0.4f, width);
			e.born = System.currentTimeMillis();
			e.seed = RNG.nextLong();
			float wind = RNG.nextFloat() * 6.2831855f;
			e.windX = (float) Math.cos(wind);
			e.windZ = (float) Math.sin(wind);
			int[] t = tints();
			e.c1 = t[0];
			e.c2 = t[1];
			if (effects.size() > 8) effects.remove(0);
			effects.add(e);
			spawned++;
			lastType = type;
			burst(e);
			if (type == 2 && bool("flash")) flashAt = e.born;
		}

		// ───────── particles and sounds at the start and at the key moments ─────────

		private void sound(Effect e, SoundEvent s, float volume, float pitch) {
			if (!bool("sounds") || mc.level == null) return;
			mc.level.playLocalSound(e.x, e.y, e.z, s, SoundSource.PLAYERS, volume * f("volume"), pitch, false);
		}

		private void burst(Effect e) {
			double cy = e.y + e.height * 0.5;
			Random r = new Random(e.seed);
			switch (e.type) {
				case 0 -> {
					// the body breaks into glass shards that fly out and fall
					int n = Fx.amount(70 * f("amount"));
					for (int i = 0; i < n; i++) {
						double px = e.x + (r.nextFloat() - 0.5f) * e.width, py = e.y + r.nextFloat() * e.height, pz = e.z + (r.nextFloat() - 0.5f) * e.width;
						float ox = (float) (px - e.x), oy = (float) (py - cy), oz = (float) (pz - e.z);
						float sp = 2.2f + r.nextFloat() * 3.2f;
						float len = (float) Math.max(0.05, Math.sqrt(ox * ox + oy * oy + oz * oz));
						Fx.spawn(px, py, pz, ox / len * sp, oy / len * sp + 2.4f, oz / len * sp, 9f, 1.1f, 0.9f + r.nextFloat() * 0.8f, 7f + r.nextFloat() * 9f,
								Colors.lerp(e.c1, 0xFFFFFFFF, r.nextFloat() * 0.6f), e.c2, r.nextBoolean() ? Fx.SQUARE : Fx.SPARK, 0.7f, 0.95f, true);
					}
					sparks(e, cy, 22, 4f, 0xFFFFFFFF);
					sound(e, SoundEvents.AMETHYST_BLOCK_BREAK, 1f, 0.7f);
					sound(e, SoundEvents.GLASS_BREAK, 0.8f, 1.25f);
				}
				case 1 -> {
					int n = Fx.amount(18 * f("amount"));
					for (int i = 0; i < n; i++) {
						float ang = r.nextFloat() * 6.283f, rr = 0.2f + r.nextFloat() * 0.4f;
						Fx.spawn(e.x + Math.cos(ang) * rr, e.y + 0.3, e.z + Math.sin(ang) * rr, 0f, 0.6f + r.nextFloat(), 0f, -0.4f, 0.8f, 1.2f + r.nextFloat(), 8f,
								0xFF6FE7FF, e.c1, Fx.CIRCLE, 0.9f, 0.9f, true);
					}
					sound(e, SoundEvents.SOUL_ESCAPE.value(), 1f, 0.8f);
					sound(e, SoundEvents.BEACON_ACTIVATE, 0.6f, 1.6f);
				}
				case 2 -> {
					sparks(e, e.y + 0.3, 40, 9f, Colors.lerp(e.c1, 0xFFFFFFFF, 0.5f));
					for (int i = 0; i < 6; i++) {
						Fx.spawn(e.x + (r.nextFloat() - 0.5f), e.y + 0.2, e.z + (r.nextFloat() - 0.5f), (r.nextFloat() - 0.5f) * 0.6f, 0.4f + r.nextFloat() * 0.4f,
								(r.nextFloat() - 0.5f) * 0.6f, -0.2f, 0.6f, 1.6f, 30f, 0x803A3A42, 0x00202024, Fx.CIRCLE, 0f, 0.55f, true);
					}
					sound(e, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.55f, 1.3f);
				}
				case 3 -> {
					sound(e, SoundEvents.ENDERMAN_TELEPORT, 0.8f, 0.5f);
					sound(e, SoundEvents.END_PORTAL_FRAME_FILL, 1f, 0.6f);
				}
				case 4 -> {
					// the body turns to dust that the wind carries away, top first
					int n = Fx.amount(120 * f("amount"));
					for (int i = 0; i < n; i++) {
						float h = r.nextFloat();
						double px = e.x + (r.nextFloat() - 0.5f) * e.width, py = e.y + h * e.height, pz = e.z + (r.nextFloat() - 0.5f) * e.width;
						float delay = (1f - h) * 0.7f + r.nextFloat() * 0.25f;
						float sp = 1.2f + r.nextFloat() * 1.8f;
						int c = Colors.lerp(r.nextFloat() < 0.35f ? e.c1 : 0xFF3A3236, 0xFF8A7F86, r.nextFloat() * 0.5f);
						float vx = e.windX * sp + (r.nextFloat() - 0.5f) * 0.5f, vz = e.windZ * sp + (r.nextFloat() - 0.5f) * 0.5f, vy = 0.4f + r.nextFloat() * 0.9f;
						float size = 4f + r.nextFloat() * 5f;
						Fx.later(delay, () -> Fx.spawn(px, py, pz, vx, vy, vz, -0.25f, 0.35f, 1.1f + r.nextFloat() * 0.6f, size, c, c & 0x00FFFFFF, Fx.SQUARE, 0.35f, 0.9f, true));
					}
					sound(e, SoundEvents.BLAZE_SHOOT, 0.5f, 0.55f);
					sound(e, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 0.6f);
				}
				case 5 -> sound(e, SoundEvents.ARROW_SHOOT, 0.8f, 0.45f);
				case 6 -> {
					sound(e, SoundEvents.SOUL_ESCAPE.value(), 1f, 1.1f);
					sound(e, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
				}
				case 7 -> {
					sound(e, SoundEvents.AMETHYST_BLOCK_BREAK, 1f, 1.2f);
					sound(e, SoundEvents.GLASS_BREAK, 0.6f, 1.6f);
				}
				case 8 -> {
					sound(e, SoundEvents.BEACON_POWER_SELECT, 0.8f, 1.2f);
					sound(e, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 0.8f);
				}
				default -> {
					sound(e, SoundEvents.BEACON_ACTIVATE, 0.7f, 1.5f);
					sound(e, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.2f);
				}
			}
		}

		private static void sparks(Effect e, double y, int amount, float speed, int color) {
			int n = Fx.amount(amount);
			for (int i = 0; i < n; i++) {
				double th = Fx.RNG.nextDouble() * Math.PI * 2, ph = Math.acos(Fx.RNG.nextDouble() * 2 - 1);
				float sp = speed * (0.4f + Fx.RNG.nextFloat() * 0.6f);
				Fx.spawn(e.x, y, e.z, (float) (Math.sin(ph) * Math.cos(th)) * sp, (float) Math.cos(ph) * sp, (float) (Math.sin(ph) * Math.sin(th)) * sp, 4f, 2.4f,
						0.4f + Fx.RNG.nextFloat() * 0.4f, 4f, color, color, Fx.SPARK, 1f, 1f, true);
			}
		}

		private void moments(Effect e, float t) {
			double cy = e.y + e.height * 0.5;
			if (e.type == 3 && t >= 0.78f && (e.fired & 1) == 0) {
				e.fired |= 1;
				sparks(e, cy, 34, 6f, 0xFFFFFFFF);
				sparks(e, cy, 18, 3f, e.c1);
				sound(e, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 1f, 1.4f);
			}
			if (e.type == 3 && t < 0.78f && (e.fired & 2) == 0) {
				// matter is pulled into the hole from all around
				e.fired |= 2;
				int n = Fx.amount(46 * f("amount"));
				for (int i = 0; i < n; i++) {
					double th = Fx.RNG.nextDouble() * Math.PI * 2, rr = 1.6 + Fx.RNG.nextDouble() * 1.6, yy = (Fx.RNG.nextDouble() - 0.5) * 2.2;
					double px = e.x + Math.cos(th) * rr, py = cy + yy, pz = e.z + Math.sin(th) * rr;
					float k = 1.25f;
					Fx.spawn(px, py, pz, (float) ((e.x - px) * k - Math.sin(th) * 1.4), (float) ((cy - py) * k), (float) ((e.z - pz) * k + Math.cos(th) * 1.4), 0f, 0f, 0.7f,
							4f + Fx.RNG.nextFloat() * 4f, Colors.lerp(e.c1, 0xFFFFFFFF, Fx.RNG.nextFloat() * 0.5f), 0xFF000000 | (e.c2 & 0xFFFFFF), Fx.CIRCLE, 0.9f, 0.9f, true);
				}
			}
			if (e.type == 5 && t >= 0.22f && (e.fired & 1) == 0) {
				e.fired |= 1;
				sparks(e, e.y + 0.4, 26, 5f, 0xFFFFFFFF);
				sparks(e, e.y + 0.2, 30, 9f, Colors.lerp(e.c1, 0xFFFFFFFF, 0.4f));
				sound(e, SoundEvents.ANVIL_LAND, 0.5f, 0.6f);
				sound(e, SoundEvents.BEACON_POWER_SELECT, 0.7f, 1.5f);
			}
		}

		// ───────── drawing ─────────

		@Override
		public void frame(Draw d, float dt) {
			if (d == null || mc.level == null || mc.player == null) {
				effects.clear();
				return;
			}
			long now = System.currentTimeMillis();
			effects.removeIf(e -> (now - e.born) / 1000f > LIFE[e.type]);
			if (flashAt >= 0) {
				float t = (now - flashAt) / 1000f;
				if (t > 0.3f) flashAt = -1;
				else d.fill(0, 0, d.width(), d.height(), Colors.alpha(0xFFFFFFFF, t < 0.05f ? 0.22f : 0.22f * (1f - (t - 0.05f) / 0.25f)));
			}
			if (effects.isEmpty()) return;
			float gui = (float) mc.getWindow().getGuiScale();
			Fx.beginFrame(d, gui);
			d.push();
			d.scale(1f / gui, 1f / gui);
			for (Effect e : effects) {
				float t = (now - e.born) / 1000f;
				moments(e, t);
				switch (e.type) {
					case 0 -> shatter(d, e, t);
					case 1 -> soul(d, e, t);
					case 2 -> thunder(d, e, t);
					case 3 -> blackHole(d, e, t);
					case 4 -> dust(d, e, t);
					case 5 -> judgement(d, e, t);
					default -> {
						// Soul Spiral, Crystal Burst, Nova Ring and Ascend are 3D shapes drawn in the world pass
					}
				}
			}
			d.pop();
			drawnFrames++;
		}

		private static void shatter(Draw d, Effect e, float t) {
			float k = t / 0.35f;
			if (k < 1f) {
				float al = (1f - k) * (1f - k);
				groundRing(d, e.x, e.y + 0.05, e.z, 0.4f + 3.2f * easeOut(k), 0.35f * (1f - k) + 0.05f, Colors.alpha(e.c1, al * 0.9f));
				groundRing(d, e.x, e.y + 0.05, e.z, 0.2f + 1.6f * easeOut(k), 0.12f, Colors.alpha(0xFFFFFFFF, al));
			}
			// the afterglow of the body's outline, cracking apart
			float fade = 1f - smooth(0.05f, 0.5f, t);
			if (fade > 0.01f) {
				Random r = new Random(e.seed);
				double cy = e.y + e.height * 0.5;
				for (int i = 0; i < 14; i++) {
					double y1 = e.y + r.nextFloat() * e.height, ang = r.nextFloat() * Math.PI * 2;
					double len = 0.25 + r.nextFloat() * 0.35, spread = t * 2.2;
					double ox = Math.cos(ang) * (e.width * 0.5 + spread), oz = Math.sin(ang) * (e.width * 0.5 + spread);
					seg(d, e.x + ox * 0.6, y1 + (y1 - cy) * t, e.z + oz * 0.6, e.x + ox, y1 + (y1 - cy) * t + len, e.z + oz, 0.035f, 1f, Colors.alpha(Colors.lerp(e.c1, 0xFFFFFFFF, 0.5f), fade),
							true);
				}
			}
		}

		private static void soul(Draw d, Effect e, float t) {
			float k = t / LIFE[1];
			float env = smooth(0f, 0.18f, t) * (1f - smooth(0.6f, 1f, k));
			if (env <= 0.01f) return;
			float flicker = 0.9f + 0.1f * (float) Math.sin(t * 40f);
			beam(d, e.x, e.y, e.z, 40f, 0.95f, Colors.alpha(e.c1, 0.42f * env * flicker));
			beam(d, e.x, e.y, e.z, 40f, 0.16f, Colors.alpha(0xFFFFFFFF, 0.85f * env));
			for (int i = 0; i < 4; i++) {
				float rt = t - i * 0.22f;
				if (rt < 0f || rt > 1.2f) continue;
				float q = rt / 1.2f, y = 0.1f + 14f * q * q + 2f * q;
				groundRing(d, e.x, e.y + y, e.z, 1.5f * (1f - q) + 0.25f, 0.18f + 0.1f * (1f - q), Colors.alpha(Colors.lerp(e.c1, e.c2, q), (1f - q) * env));
			}
			groundRing(d, e.x, e.y + 0.05, e.z, 0.9f + 0.4f * smooth(0f, 0.4f, t), 0.5f, Colors.alpha(e.c1, 0.35f * env));
			// the soul: a stretched, swaying ghost of the body rising up the beam
			float fade = smooth(0f, 0.12f, t) * (1f - smooth(0.55f, 1f, k));
			float rise = 0.3f * t + 1.9f * t * t, stretch = 1f + 0.9f * t * t, squeeze = 1f / (1f + 0.75f * t * t);
			for (int i = 0; i < 9; i++) {
				float f = i / 8f;
				double y = e.y + rise + f * e.height * stretch;
				float sway = (float) Math.sin(t * 5f + f * 4f) * 0.07f * t;
				float w = e.width * squeeze * (f > 0.72f ? 0.75f : 1f);
				seg(d, e.x - w * 0.5 + sway, y, e.z, e.x + w * 0.5 + sway, y, e.z, 0.12f, 1f, Colors.alpha(Colors.lerp(0xFF8FF3FF, e.c1, f), 0.35f * fade), true);
			}
		}

		private static void thunder(Draw d, Effect e, float t) {
			boolean on = t < 0.09f || (t > 0.13f && t < 0.21f) || (t > 0.27f && t < 0.45f);
			if (on) {
				float al = t > 0.27f ? 1f - (t - 0.27f) / 0.18f * 0.6f : 1f;
				Random r = new Random(e.seed + (long) (t / 0.07f));
				Vec3 feet = new Vec3(e.x, e.y + 0.05, e.z);
				Vec3 top = new Vec3(e.x + (r.nextFloat() - 0.5f) * 5f, e.y + 26, e.z + (r.nextFloat() - 0.5f) * 5f);
				List<Vec3> main = zigzag(top, feet, 5, 0.2f, r);
				bolt(d, main, e, al, 1f);
				for (int i = 0; i < 3; i++) {
					Vec3 start = main.get(3 + r.nextInt(Math.max(1, main.size() - 8)));
					Vec3 dir = new Vec3(r.nextFloat() - 0.5f, -0.6f - r.nextFloat() * 0.6f, r.nextFloat() - 0.5f).normalize();
					bolt(d, zigzag(start, start.add(dir.scale(3.5f + r.nextFloat() * 4f)), 3, 0.22f, r), e, al * 0.7f, 0.55f);
				}
			}
			for (int i = 0; i < 2; i++) {
				float q = (t - i * 0.12f) / 0.85f;
				if (q <= 0f || q >= 1f) continue;
				float radius = (i == 0 ? 7.5f : 4.5f) * easeOut(q), al = (1f - q) * (1f - q);
				groundRing(d, e.x, e.y + 0.06, e.z, radius, 0.55f * (1f - q) + 0.08f, Colors.alpha(e.c1, al));
				groundRing(d, e.x, e.y + 0.07, e.z, radius, 0.1f, Colors.alpha(0xFFFFFFFF, al * 0.8f));
			}
			float scorch = 1f - smooth(0.1f, 1.1f, t);
			if (scorch > 0.01f) groundRing(d, e.x, e.y + 0.04, e.z, 0.5f, 0.6f, Colors.alpha(e.c2, 0.6f * scorch));
		}

		private static float voidRadius(float t) {
			return 0.55f * smooth(0f, 0.3f, t) * (1f - smooth(0.78f, 0.88f, t));
		}

		private static void blackHole(Draw d, Effect e, float t) {
			double cy = e.y + e.height * 0.5;
			float rs = voidRadius(t);
			if (rs > 0.01f && Fx.project(e.x, cy, e.z, a) && a[2] > 0.4f) {
				float ppb = Fx.pixelsPerBlock(a[2]), rp = rs * ppb;
				// spiral arms of light falling in
				for (int arm = 0; arm < 3; arm++) {
					float px = 0, py = 0;
					for (int j = 0; j <= 18; j++) {
						float f = j / 18f;
						double ang = arm * Math.PI * 2 / 3 + t * 7f + f * 3.2;
						float r = rp * (1.3f + (1f - f) * 2.4f);
						float x = a[0] + (float) Math.cos(ang) * r, y = a[1] + (float) Math.sin(ang) * r;
						if (j > 0) Fx.line(d, px, py, x, y, Math.max(1.5f, 0.09f * ppb), Colors.alpha(Colors.lerp(e.c2, e.c1, f), 0.55f * smooth(0f, 0.25f, t)));
						px = x;
						py = y;
					}
				}
				disc(d, a[0], a[1], rp * 1.25f, 0x60000000);
				disc(d, a[0], a[1], rp, 0xF8000000);
				ring(d, a[0], a[1], rp * 1.35f, Math.max(2f, 0.16f * ppb), Colors.alpha(e.c1, 0.9f));
				ring(d, a[0], a[1], rp * 1.05f, Math.max(1f, 0.05f * ppb), 0xE6FFFFFF);
			}
			float q = (t - 0.78f) / 0.7f;
			if (q > 0f && q < 1f && Fx.project(e.x, cy, e.z, a) && a[2] > 0.4f) {
				float al = (1f - q) * (1f - q), ppb = Fx.pixelsPerBlock(a[2]);
				for (int i = 0; i < 3; i++) {
					float qi = Math.min(1f, q * (1f + i * 0.35f));
					ring(d, a[0], a[1], (0.3f + 4.5f * easeOut(qi)) * ppb, Math.max(1f, (0.25f * (1f - qi) + 0.05f) * ppb), Colors.alpha(e.c1, al * (1f - i * 0.25f)));
				}
				groundRing(d, e.x, e.y + 0.06, e.z, 0.3f + 5.5f * easeOut(q), 0.4f * (1f - q) + 0.06f, Colors.alpha(e.c2, al));
				beam(d, e.x, e.y, e.z, 5f * (1f - q) + 1f, 0.5f, Colors.alpha(0xFFFFFFFF, al));
			}
		}

		private static void dust(Draw d, Effect e, float t) {
			// a fading glow where the body stood, burning away from the top
			float burn = smooth(0f, 0.9f, t);
			float fade = 1f - smooth(0.6f, 1.2f, t);
			if (fade <= 0.01f) return;
			double top = e.y + e.height * (1f - burn);
			for (int i = 0; i < 7; i++) {
				double y = e.y + (top - e.y) * i / 6.0;
				seg(d, e.x - e.width * 0.45, y, e.z, e.x + e.width * 0.45, y, e.z, 0.1f, 1f, Colors.alpha(0xFF3A3236, 0.25f * fade), false);
			}
			seg(d, e.x - e.width * 0.55, top, e.z, e.x + e.width * 0.55, top, e.z, 0.05f, 1.5f, Colors.alpha(Colors.lerp(e.c1, 0xFFFFFFFF, 0.4f), fade), true);
		}

		private static void judgement(Draw d, Effect e, float t) {
			float fall = Math.min(1f, t / 0.22f);
			float tipY = 14f + (-0.465f - 14f) * fall * fall;
			float shake = t > 0.22f ? (float) Math.sin(t * 90f) * 0.05f * Math.max(0f, 1f - (t - 0.22f) / 0.3f) : 0f;
			float env = smooth(0f, 0.04f, t) * (1f - smooth(0.95f, 1.7f, t));
			Vec3 cam = Compat.cameraPos();
			double sx = -(e.z - cam.z), sz = e.x - cam.x, sl = Math.sqrt(sx * sx + sz * sz);
			if (sl < 1e-4) {
				sx = 1;
				sz = 0;
				sl = 1;
			}
			sx /= sl;
			sz /= sl;
			double tx = e.x + sx * shake, ty = e.y + tipY, tz = e.z + sz * shake;
			if (env > 0.01f) {
				float size = 0.62f;
				sword(d, tx, ty, tz, sx, sz, size, 1.8f, Colors.alpha(e.c1, 0.12f * env));
				sword(d, tx, ty, tz, sx, sz, size, 1.35f, Colors.alpha(e.c1, 0.22f * env));
				sword(d, tx, ty, tz, sx, sz, size, 1f, Colors.alpha(Colors.lerp(e.c1, 0xFFFFFFFF, 0.5f), 0.92f * env));
				sword(d, tx, ty, tz, sx, sz, size, 0.45f, Colors.alpha(0xFFFFFFFF, 0.9f * env));
				if (t < 0.22f) beam(d, tx, ty + 2.85, tz, 8f, 0.3f, Colors.alpha(e.c1, 0.45f * env));
			}
			float q = (t - 0.22f) / 1.1f;
			if (q > 0f && q < 1f) {
				float al = (1f - q) * (1f - q);
				double fy = e.y + 0.05;
				groundRing(d, e.x, fy, e.z, 0.4f + 5f * easeOut(Math.min(1f, q * 1.6f)), 0.45f * (1f - q) + 0.06f, Colors.alpha(e.c1, al));
				Random r = new Random(e.seed);
				float crackA = 0.9f * (1f - smooth(0.35f, 1f, q));
				for (int i = 0; i < 7; i++) {
					double ang = Math.PI * 2 * i / 7 + r.nextFloat() * 0.5;
					float len = (2.2f + r.nextFloat() * 1.8f) * easeOut(Math.min(1f, q * 4f));
					double px = e.x, pz = e.z;
					for (int j = 1; j <= 6; j++) {
						float f = j / 6f;
						double wob = ang + (r.nextFloat() - 0.5f) * 0.5f;
						double nx = e.x + Math.cos(wob) * len * f, nz = e.z + Math.sin(wob) * len * f;
						seg(d, px, fy, pz, nx, fy, nz, 0.07f, 1f, Colors.alpha(Colors.lerp(e.c1, 0xFFFFFFFF, 0.3f), crackA), true);
						px = nx;
						pz = nz;
					}
				}
				if (q < 0.25f) beam(d, e.x, e.y, e.z, 7f, 0.7f, Colors.alpha(0xFFFFFFFF, 1f - q / 0.25f));
			}
		}

		/** A great sword pointing down, flat to the camera; width scales the glow passes. */
		private static void sword(Draw d, double tx, double ty, double tz, double sx, double sz, float size, float width, int color) {
			float g = (width - 1f) * 0.14f;
			// blade from the tip up, cross guard, then the grip
			double[][] parts = {{0, -g, 0.25f * width, 3.4f}, {0, 3.36f - g, 0.95f * width, 3.64f + g}, {0, 3.64f, 0.1f * width, 4.45f}};
			for (double[] p : parts) {
				double y0 = ty + p[1] * size, y1 = ty + p[3] * size, half = p[2] * size;
				int n = Math.max(1, (int) Math.round((y1 - y0) / 0.12));
				if (p[2] > 0.5) {
					seg(d, tx - sx * half, (y0 + y1) / 2, tz - sz * half, tx + sx * half, (y0 + y1) / 2, tz + sz * half, (float) (y1 - y0), 2f, color, false);
					continue;
				}
				for (int i = 0; i < n; i++) {
					double ya = y0 + (y1 - y0) * i / n, yb = y0 + (y1 - y0) * (i + 1) / n;
					// the blade narrows to the tip
					double wa = p == parts[0] ? half * Math.min(1, (ya - y0) / (0.55 * size) + 0.05) : half;
					seg(d, tx, ya, tz, tx, yb, tz, (float) (wa * 2), 1.5f, color, false);
				}
			}
		}

		private static List<Vec3> zigzag(Vec3 from, Vec3 to, int levels, float rough, Random r) {
			List<Vec3> pts = new ArrayList<>(List.of(from, to));
			float amount = (float) from.distanceTo(to) * rough;
			for (int l = 0; l < levels; l++) {
				List<Vec3> next = new ArrayList<>();
				for (int i = 0; i < pts.size() - 1; i++) {
					Vec3 p = pts.get(i), q = pts.get(i + 1);
					next.add(p);
					next.add(p.add(q).scale(0.5).add((r.nextFloat() - 0.5f) * amount, (r.nextFloat() - 0.5f) * amount * 0.4f, (r.nextFloat() - 0.5f) * amount));
				}
				next.add(pts.get(pts.size() - 1));
				pts = next;
				amount *= 0.55f;
			}
			return pts;
		}

		private static void bolt(Draw d, List<Vec3> pts, Effect e, float al, float width) {
			int glow = Colors.lerp(e.c1, 0xFFFFFFFF, 0.4f);
			for (int i = 0; i < pts.size() - 1; i++) {
				Vec3 p = pts.get(i), q = pts.get(i + 1);
				seg(d, p.x, p.y, p.z, q.x, q.y, q.z, 0.55f * width, 2f, Colors.alpha(e.c1, 0.3f * al), false);
				seg(d, p.x, p.y, p.z, q.x, q.y, q.z, 0.2f * width, 1.5f, Colors.alpha(glow, 0.75f * al), false);
				seg(d, p.x, p.y, p.z, q.x, q.y, q.z, 0.06f * width, 1f, Colors.alpha(0xFFFFFFFF, al), false);
			}
		}


		// ───────── 3D effects from Versefall 1.4 (Soul Spiral, Crystal Burst, Nova Ring, Ascend) ─────────

		public int drawn3d;

		/** Called from the world pass while Glow3D collects shapes. */
		public void render3d() {
			if (!enabled() || effects.isEmpty()) return;
			long now = System.currentTimeMillis();
			for (Effect e : effects) {
				if (e.type < 6) continue;
				float age = (now - e.born) / 1000f, p = age / LIFE[e.type];
				if (p >= 1f) continue;
				float[] a = vividC(e.c1), b = vividC(e.c2);
				double[] q = {e.x, e.y, e.z, Math.max(0.5f, e.height), Math.max(0.3f, e.width)};
				Random r = new Random(e.seed);
				switch (e.type) {
					case 7 -> crystals(q, age, p, r, a, b);
					case 8 -> nova(q, age, p, r, a, b);
					case 9 -> ascend(q, age, p, r, a, b);
					default -> spiral(q, age, p, r, a, b, e.seed);
				}
				drawn3d++;
			}
		}

		private static float[] vividC(int argb) {
			float[] c = {(argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f};
			float l = c[0] * 0.3f + c[1] * 0.59f + c[2] * 0.11f;
			for (int i = 0; i < 3; i++) c[i] = Math.max(0f, Math.min(1f, l + (c[i] - l) * 2.2f));
			return c;
		}

		private static void flash3d(double[] e, float age, float[] c, float strength) {
			double x = e[0], y = e[1], z = e[2], h = e[3];
			float f = (float) Math.exp(-age * 7.0) * strength;
			Glow3D.glow(x, y + h * 0.55, z, h * 0.85, Glow3D.whiter(c, 0.35f), 0.85f * f);
			Glow3D.glow(x, y + h * 0.55, z, h * 0.3, Glow3D.WHITE, 0.9f * f);
			Glow3D.pool(x, y + 0.03, z, 0.9 + age * 1.4, c, 0.3f * (float) Math.exp(-age * 4.5) * strength);
			if (age < 0.55f) {
				double q = age / 0.55;
				Glow3D.flatRing(x, y + 0.04, z, 0.3 + Glow3D.ease(q) * 1.7, 0.16 * (1 - q) + 0.03, c, (float) (1 - q) * strength);
			}
		}

		private static double[] spiralAt(double[] e, double start, double q, int i, int souls) {
			double ang = start + i * Math.PI * 2 / souls + q * Math.PI * 3.4;
			double rad = (e[4] * 0.55 + 0.45) * (1 - 0.75 * q);
			double yy = e[1] + e[3] * 0.3 + Glow3D.ease(q) * (e[3] + 2.2);
			return new double[] {e[0] + Math.cos(ang) * rad, yy, e[2] + Math.sin(ang) * rad};
		}

		private static void spiral(double[] e, float age, float p, Random r, float[] a, float[] b, long seed) {
			flash3d(e, age, a, 1f);
			double start = r.nextDouble() * Math.PI * 2;
			float fade = (float) (1 - Glow3D.smooth(0.74, 1, p));
			int souls = 3;
			double head = Math.min(1, p * 1.25);
			for (int i = 0; i < souls; i++) {
				float[] ci = i == 0 ? a : i == 1 ? b : Glow3D.mix(a, b, 0.5f);
				int n = 30;
				double[][] pts = new double[n][];
				double[] wd = new double[n], wide = new double[n];
				float[][] cs = new float[n][];
				float[] al = new float[n], faint = new float[n];
				for (int k = 0; k < n; k++) {
					double t = k / (double) (n - 1), q = Math.max(0, head - (1 - t) * 0.32);
					pts[k] = spiralAt(e, start, q, i, souls);
					wd[k] = 0.012 + 0.12 * t * t;
					wide[k] = wd[k] * 3.4;
					cs[k] = Glow3D.whiter(ci, (float) (t * t * 0.55));
					al[k] = (float) (t * 0.95) * fade;
					faint[k] = al[k] * 0.22f;
				}
				Glow3D.ribbon(pts, wide, cs, faint);
				Glow3D.ribbon(pts, wd, cs, al);
				double[] hd = pts[n - 1];
				if (head < 1) Glow3D.light(hd[0], hd[1], hd[2], 0.07, 0.45, ci, fade);
			}
			for (int k = 0; k < 30; k++) {
				double born = r.nextDouble() * 0.75;
				int soul = r.nextInt(souls);
				double dx = r.nextDouble() * 2 - 1, dz = r.nextDouble() * 2 - 1, since = p - born;
				if (since < 0 || since > 0.4) continue;
				double[] at = spiralAt(e, start, born * 1.25, soul, souls);
				double u = since / 0.4;
				Glow3D.light(at[0] + dx * u * 0.7, at[1] - u * 0.3, at[2] + dz * u * 0.7, 0.02, 0.11, soul == 1 ? b : a, (float) (1 - u) * 0.9f);
			}
			if (p > 0.78f) {
				double q = (p - 0.78) / 0.22;
				double[] top = spiralAt(e, start, 1, 0, souls);
				double tx = e[0], ty = top[1], tz = e[2];
				Glow3D.facingRing(tx, ty, tz, 0.2 + Glow3D.ease(q) * 1.5, 0.07, Glow3D.whiter(a, 0.4f), (float) (1 - q));
				Glow3D.glow(tx, ty, tz, 1.0 * (1 - q) + 0.2, Glow3D.whiter(b, 0.3f), (float) (1 - q) * 0.8f);
				Random g = new Random(seed * 31L);
				for (int k = 0; k < 12; k++) {
					double yaw = g.nextDouble() * Math.PI * 2, pitch = g.nextDouble() * Math.PI - Math.PI / 2, d = Glow3D.ease(q) * (0.8 + g.nextDouble() * 0.9);
					Glow3D.star(tx + Math.cos(yaw) * Math.cos(pitch) * d, ty + Math.sin(pitch) * d, tz + Math.sin(yaw) * Math.cos(pitch) * d, 0.13 * (1 - q), q * 3 + k, k % 2 == 0 ? a : b,
							(float) (1 - q));
				}
			}
		}

		private static void crystals(double[] e, float age, float p, Random r, float[] a, float[] b) {
			flash3d(e, age, a, 1.15f);
			double x = e[0], z = e[2], cy = e[1] + e[3] * 0.55;
			if (age < 0.45f) {
				double q = age / 0.45;
				Glow3D.facingRing(x, cy, z, 0.25 + Glow3D.ease(q) * 2.4, 0.18 * (1 - q) + 0.03, Glow3D.whiter(a, 0.5f), (float) (1 - q) * 0.9f);
			}
			float fade = (float) (1 - Glow3D.smooth(0.55, 1, p));
			for (int i = 0; i < 18; i++) {
				double yaw = r.nextDouble() * Math.PI * 2, up = 0.12 + r.nextDouble() * 0.85, speed = 3.5 + r.nextDouble() * 3.5, len = 0.3 + r.nextDouble() * 0.32;
				double spin = (r.nextDouble() * 2 - 1) * 9, ax = r.nextDouble() * 2 - 1, ay = r.nextDouble() * 2 - 1, az = r.nextDouble() * 2 - 1;
				double flat = Math.sqrt(1 - up * up);
				double[] dir = {Math.cos(yaw) * flat, up, Math.sin(yaw) * flat};
				double k = 3.2, travel = speed * (1 - Math.exp(-k * age)) / k, fall = 3 * Math.pow(Math.max(0, age - 0.25), 2);
				double px = x + dir[0] * travel, py = Math.max(e[1] + 0.07, cy + dir[1] * travel - fall), pz = z + dir[2] * travel;
				double[] axis = {dir[1] * az - dir[2] * ay, dir[2] * ax - dir[0] * az, dir[0] * ay - dir[1] * ax};
				double al = Math.sqrt(axis[0] * axis[0] + axis[1] * axis[1] + axis[2] * axis[2]), turn = spin * age;
				double[] d = al < 1e-6 ? dir
						: new double[] {dir[0] * Math.cos(turn) + axis[0] / al * Math.sin(turn), dir[1] * Math.cos(turn) + axis[1] / al * Math.sin(turn),
								dir[2] * Math.cos(turn) + axis[2] / al * Math.sin(turn)};
				float[] ci = i % 2 == 0 ? a : b;
				Glow3D.glow(px, py, pz, len * 0.95, ci, 0.16f * fade);
				Glow3D.shard(px, py, pz, d, len, len * 0.36, ci, 0.95f * fade);
				double now = speed * Math.exp(-k * age);
				if (now > 0.8) {
					double tl = Math.min(0.9, now * 0.12);
					double[][] tr = {{px - dir[0] * tl, py - dir[1] * tl, pz - dir[2] * tl}, {px, py, pz}};
					Glow3D.ribbon(tr, new double[] {0, 0.05}, new float[][] {ci, Glow3D.whiter(ci, 0.5f)}, new float[] {0f, 0.6f * fade});
				}
			}
			for (int i = 0; i < 12; i++) {
				double gx = x + (r.nextDouble() * 2 - 1) * 1.3, gy = cy + (r.nextDouble() * 2 - 1) * 0.9, gz = z + (r.nextDouble() * 2 - 1) * 1.3, ph = r.nextDouble() * 6;
				float tw = (float) Math.max(0, Math.sin(age * 7 + ph));
				Glow3D.star(gx, gy + age * 0.15, gz, 0.11, age * 1.5 + ph, i % 2 == 0 ? a : b, tw * fade * (float) Glow3D.smooth(0.1, 0.3, age));
			}
		}

		private static void nova(double[] e, float age, float p, Random r, float[] a, float[] b) {
			flash3d(e, age, a, 0.9f);
			double x = e[0], y0 = e[1] + 0.04, z = e[2];
			float span = LIFE[8] * 0.78f;
			for (int k = 0; k < 3; k++) {
				double q = (age - k * 0.09) / span;
				if (q <= 0 || q >= 1) continue;
				double rad = 0.25 + Glow3D.ease(q) * (3.8 - k * 0.6);
				float[] ck = k == 1 ? Glow3D.whiter(a, 0.6f) : k == 0 ? a : b;
				Glow3D.flatRing(x, y0, z, rad, 0.3 * (1 - q) + 0.05, ck, (float) Math.pow(1 - q, 1.3) * (k == 1 ? 0.8f : 1f));
				if (k == 0) Glow3D.pool(x, y0 - 0.01, z, rad, a, 0.14f * (float) (1 - q));
			}
			float bp = (float) (1 - Glow3D.smooth(0, 0.85, p));
			double width = (e[4] * 0.5 + 0.25) * Math.pow(1 - p, 0.6) + 0.03;
			Glow3D.beam(x, y0, z, 9, width * 2.8, a, 0.35f * bp);
			Glow3D.beam(x, y0, z, 9, width, Glow3D.whiter(a, 0.65f), 0.95f * bp);
			for (int j = 0; j < 3; j++) {
				double q = (age - j * 0.16) / 0.9;
				if (q > 0 && q < 1) Glow3D.flatRing(x, y0 + Glow3D.ease(q) * 5.5, z, (0.95 - 0.6 * q) * (e[4] + 0.4), 0.07, Glow3D.whiter(b, 0.3f), (float) (1 - q) * 0.85f);
			}
			for (int i = 0; i < 28; i++) {
				double ang = r.nextDouble() * Math.PI * 2, delay = r.nextDouble() * 0.55, speed = 1.1 + r.nextDouble() * 1.7, ph = r.nextDouble() * 6, u = age - delay;
				if (u < 0 || u > 1.1) continue;
				double rad = 0.25 + Glow3D.ease(delay / span) * 3.6, sway = Math.sin(age * 3 + ph) * 0.12;
				float tw = 0.6f + 0.4f * (float) Math.sin(age * 11 + ph);
				Glow3D.light(x + Math.cos(ang) * (rad + sway), y0 + 0.1 + u * speed, z + Math.sin(ang) * (rad + sway), 0.025, 0.14, i % 2 == 0 ? a : b, (float) (1 - u / 1.1) * tw);
			}
		}

		private static void ascend(double[] e, float age, float p, Random r, float[] a, float[] b) {
			flash3d(e, age, Glow3D.whiter(a, 0.3f), 0.7f);
			double x = e[0], y = e[1], z = e[2], h = e[3], w = e[4];
			float fade = (float) (1 - Glow3D.smooth(0.86, 1, p));
			Glow3D.beam(x, y, z, h * 1.15, w * 0.9 + 0.2, a, 0.6f * (float) (1 - Glow3D.smooth(0, 0.4, p)));
			double rise = 4.4 * Math.pow(Glow3D.smooth(0.04, 1, p), 1.3), oy = y + h * 0.6 + rise;
			Glow3D.beam(x, oy, z, 14, 0.55, a, 0.3f * fade * (float) Glow3D.smooth(0, 0.2, p));
			double[][] teth = new double[8][];
			double[] tw = new double[8];
			float[][] tc = new float[8][];
			float[] ta = new float[8];
			for (int i = 0; i < 8; i++) {
				double t = i / 7.0;
				teth[i] = new double[] {x, y + h * 0.6 + (oy - y - h * 0.6) * t, z};
				tw[i] = 0.035;
				tc[i] = Glow3D.whiter(a, 0.4f);
				ta[i] = 0.5f * fade * (1 - p) * (float) t;
			}
			Glow3D.ribbon(teth, tw, tc, ta);
			if (p < 0.86f) {
				Glow3D.light(x, oy, z, 0.15, 1.15, a, fade);
				double spin = age * 1.4;
				Glow3D.flatRing(x, oy + 0.5 + Math.sin(spin) * 0.03, z, 0.42, 0.07, Glow3D.whiter(b, 0.3f), fade);
				Glow3D.flatRing(x, oy + 0.5, z, 0.62, 0.035, b, fade * 0.5f);
			} else {
				double q = (p - 0.86) / 0.14;
				Glow3D.facingRing(x, oy, z, 0.3 + Glow3D.ease(q) * 1.8, 0.07, Glow3D.whiter(a, 0.5f), (float) (1 - q));
				Glow3D.glow(x, oy, z, 1.3 * (1 - q) + 0.2, Glow3D.whiter(b, 0.4f), (float) (1 - q));
			}
			for (int i = 0; i < 30; i++) {
				double ang0 = r.nextDouble() * Math.PI * 2, rad0 = 0.35 + r.nextDouble() * 0.5, speed = 0.9 + r.nextDouble() * 1.5, delay = r.nextDouble() * 0.7;
				double y1 = r.nextDouble() * h, ph = r.nextDouble() * 6, u = age - delay;
				if (u < 0 || u > 2) continue;
				double ang = ang0 + u * 2.3, rad = rad0 * (1 - 0.45 * Math.min(1, u / 2));
				float twk = 0.45f + 0.55f * (float) Math.max(0, Math.sin(age * 6 + ph));
				Glow3D.star(x + Math.cos(ang) * rad, y + y1 + u * speed, z + Math.sin(ang) * rad, 0.15, age * 2 + ph, i % 3 == 0 ? Glow3D.WHITE : i % 2 == 0 ? a : b,
						fade * twk * (float) (1 - u / 2));
			}
		}

		// ───────── projected primitives ─────────

		private static void seg(Draw d, double x1, double y1, double z1, double x2, double y2, double z2, float worldWidth, float minPx, int color, boolean glow) {
			if ((color >>> 24) < 2) return;
			if (!Fx.project(x1, y1, z1, a) || !Fx.project(x2, y2, z2, b)) return;
			if (a[2] < 0.35f || b[2] < 0.35f) return;
			float w = Math.max(minPx, Math.min(96f, worldWidth * Fx.pixelsPerBlock((a[2] + b[2]) * 0.5f)));
			if (glow) Fx.line(d, a[0], a[1], b[0], b[1], w * 3f, Colors.alpha(color, 0.2f));
			Fx.line(d, a[0], a[1], b[0], b[1], w, color);
		}

		/** A flat ring lying on the ground; thickness in blocks. */
		private static void groundRing(Draw d, double cx, double y, double cz, float radius, float thick, int color) {
			int segs = Math.max(20, Math.min(64, Math.round(radius * 10)));
			for (int i = 0; i < segs; i++) {
				double p = i / (double) segs * Math.PI * 2, q = (i + 1) / (double) segs * Math.PI * 2;
				seg(d, cx + Math.cos(p) * radius, y, cz + Math.sin(p) * radius, cx + Math.cos(q) * radius, y, cz + Math.sin(q) * radius, thick, 1f, color, false);
			}
		}

		/** A vertical pillar of light from base up by height. */
		private static void beam(Draw d, double x, double y, double z, float height, float width, int color) {
			for (int i = 0; i < 8; i++) {
				double y1 = y + height * i / 8.0, y2 = y + height * (i + 1) / 8.0;
				int c = Colors.alpha(color, 1f - i / 8f * 0.85f);
				seg(d, x, y1, z, x, y2, z, width, 1.5f, c, false);
			}
		}

		private static void disc(Draw d, float cx, float cy, float r, int argb) {
			VerseVisuals.circle(d, cx, cy, r, argb);
		}

		private static void ring(Draw d, float cx, float cy, float r, float width, int argb) {
			VerseVisuals.ring(d, cx, cy, r, width, argb);
		}

		private static float smooth(float lo, float hi, float x) {
			float t = Math.max(0f, Math.min(1f, (x - lo) / (hi - lo)));
			return t * t * (3f - 2f * t);
		}

		private static float easeOut(float x) {
			float t = 1f - Math.max(0f, Math.min(1f, x));
			return 1f - t * t * t;
		}
	}
}
