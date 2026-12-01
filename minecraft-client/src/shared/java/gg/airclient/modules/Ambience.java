package gg.airclient.modules;

import gg.airclient.compat.Compat;
import gg.airclient.core.Module;
import gg.airclient.fx.Fx;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.track.Combat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

/** Biome Ambience, Constellations and Money Rain. Drawn with Air Client's own particle renderer. */
public final class Ambience {
	private Ambience() {
	}

	private static final Minecraft mc = Minecraft.getInstance();

	private static float rnd(float lo, float hi) {
		return lo + Fx.RNG.nextFloat() * (hi - lo);
	}

	// ───────── Biome Ambience ─────────
	public static final class BiomeAmbience extends Module {
		/** set by the self-test: pretend to stand in this biome group */
		public String forced;
		/** which group was active last tick (self-test and HUD) */
		public String current = "";
		public int spawned;

		private String group() {
			if (forced != null) return forced;
			Level level = mc.level;
			if (level.dimension() == Level.END) return "end";
			Holder<Biome> b = level.getBiome(mc.player.blockPosition());
			if (b.is(Biomes.BASALT_DELTAS)) return "basalt";
			if (b.is(Biomes.NETHER_WASTES) || b.is(Biomes.CRIMSON_FOREST) || b.is(Biomes.WARPED_FOREST) || b.is(Biomes.SOUL_SAND_VALLEY)) return "nether";
			if (b.is(Biomes.SWAMP) || b.is(Biomes.MANGROVE_SWAMP)) return "swamp";
			if (b.is(BiomeTags.IS_JUNGLE)) return "jungle";
			if (b.is(BiomeTags.IS_OCEAN)) return "ocean";
			if (b.is(Biomes.JAGGED_PEAKS) || b.is(Biomes.STONY_PEAKS) || b.is(Biomes.FROZEN_PEAKS)) return "peaks";
			if (b.is(Biomes.MEADOW) || b.is(Biomes.FLOWER_FOREST) || b.is(Biomes.SUNFLOWER_PLAINS) || b.is(Biomes.CHERRY_GROVE)) return "meadow";
			if (b.is(BiomeTags.IS_FOREST)) return "forest";
			return "";
		}

		private boolean cherry() {
			return forced == null && mc.level.getBiome(mc.player.blockPosition()).is(Biomes.CHERRY_GROVE);
		}

		@Override
		public void tick() {
			LocalPlayer p = mc.player;
			if (p == null || mc.level == null || mc.isPaused()) return;
			String g = group();
			current = g;
			if (g.isEmpty() || !bool(g)) return;
			float density = f("density") * Fx.density;
			int n = (int) density + (Fx.RNG.nextFloat() < density % 1f ? 1 : 0);
			for (int i = 0; i < n * 2; i++) {
				double ang = Fx.RNG.nextDouble() * Math.PI * 2, r = 3.5 + Math.sqrt(Fx.RNG.nextDouble()) * 13;
				double x = p.getX() + Math.cos(ang) * r, z = p.getZ() + Math.sin(ang) * r, y = p.getY();
				spawned++;
				switch (g) {
					case "ocean" -> Fx.spawn(x, y + rnd(-0.5f, 1.5f), z, rnd(0.6f, 1.6f), rnd(0.4f, 1.4f), rnd(-0.3f, 0.3f), 1.2f, 0.9f, rnd(1.2f, 2.4f), rnd(2f, 3.5f), 0xFFE6F7FF, 0xFF9ED8F0,
							Fx.CIRCLE, 0.2f, 0.7f, true);
					case "swamp" -> Fx.spawn(x, y + rnd(0f, 1.2f), z, rnd(-0.15f, 0.15f), rnd(0f, 0.08f), rnd(-0.15f, 0.15f), 0f, 0.2f, rnd(4f, 7f), rnd(14f, 24f), 0x557E8F6A, 0x33A8B89A,
							Fx.CIRCLE, 0f, 0.35f, true);
					case "jungle" -> Fx.spawn(x, y + rnd(0f, 2f), z, rnd(-0.1f, 0.1f), rnd(0.02f, 0.12f), rnd(-0.1f, 0.1f), 0f, 0.2f, rnd(4f, 7f), rnd(12f, 20f), 0x44CFE8D4, 0x22FFFFFF,
							Fx.CIRCLE, 0f, 0.3f, true);
					case "nether" -> Fx.spawn(x, y + rnd(-1f, 3f), z, rnd(-0.4f, 0.4f), rnd(0.5f, 1.4f), rnd(-0.4f, 0.4f), -0.2f, 0.4f, rnd(2.5f, 4.5f), rnd(2.5f, 4f), 0xFFFFA040, 0xFFFF3B1F,
							Fx.SPARK, 0.9f, 0.95f, true);
					case "basalt" -> Fx.spawn(x, y + rnd(2f, 7f), z, rnd(-0.6f, 0.6f), rnd(-0.6f, -0.2f), rnd(-0.6f, 0.6f), 0.1f, 0.5f, rnd(4f, 7f), rnd(2.5f, 4f), 0xFF5A5A5E, 0xFF2E2E30,
							Fx.SQUARE, 0f, 0.85f, true);
					case "end" -> Fx.spawn(x, y + rnd(-1f, 4f), z, rnd(-0.2f, 0.2f), rnd(-0.05f, 0.2f), rnd(-0.2f, 0.2f), 0f, 0.1f, rnd(4f, 8f), rnd(2f, 3.5f), 0xFFC9A6FF, 0xFF6B3FC0,
							Fx.STAR, 0.8f, 0.85f, true);
					case "meadow" -> {
						boolean petal = cherry() || Fx.RNG.nextInt(4) == 0;
						Fx.spawn(x, y + rnd(0.5f, 3f), z, rnd(-0.5f, 0.5f), rnd(-0.25f, 0.15f), rnd(-0.5f, 0.5f), 0.15f, 0.6f, rnd(4f, 7f), petal ? rnd(3.5f, 5f) : rnd(1.5f, 2.5f),
								petal ? 0xFFFFB7DA : 0xFFFFF1A8, petal ? 0xFFFFF1F8 : 0xFFFFFFFF, petal ? Fx.HEART : Fx.CIRCLE, petal ? 0f : 0.6f, 0.9f, true);
					}
					case "peaks" -> {
						// a streak of wind: a fast, long-lived line of small specks
						float vx = 5f + rnd(0f, 3f), vz = rnd(-1f, 1f);
						double sy = y + rnd(0f, 4f);
						for (int k = 0; k < 4; k++)
							Fx.spawn(x - k * 0.25, sy, z, vx, rnd(-0.1f, 0.1f), vz, 0f, 0.05f, rnd(1.2f, 2f), 1.6f, 0xCCFFFFFF, 0x66DDEEFF, Fx.CIRCLE, 0f, 0.6f, true);
					}
					case "forest" -> {
						if (Fx.RNG.nextInt(2) == 0)
							Fx.spawn(x, y + rnd(4f, 8f), z, rnd(-0.4f, 0.4f), rnd(-0.4f, -0.1f), rnd(-0.4f, 0.4f), 0.4f, 0.8f, rnd(6f, 9f), rnd(4f, 6f), 0xFF6FA04A, 0xFF3F6E2C, Fx.SQUARE, 0f, 0.95f,
									true);
					}
					default -> {
					}
				}
			}
		}
	}

	// ───────── Constellations ─────────
	public static final class Constellations extends Module {
		private double[][][] stars;
		private int[] built = {-1};
		private final float[] a = new float[3], b = new float[3];
		/** set by the self-test: draw also by day */
		public boolean debugAlways;
		public int drawnStars;

		private void build(int count) {
			Random r = new Random(4242L);
			stars = new double[count][][];
			for (int c = 0; c < count; c++) {
				// a direction on the sky sphere, kept away from the poles of rotation
				double az = r.nextDouble() * Math.PI * 2, el = Math.toRadians(-55 + r.nextDouble() * 110);
				double cx = Math.cos(el) * Math.cos(az), cy = Math.cos(el) * Math.sin(az), cz = Math.sin(el);
				int n = 4 + r.nextInt(4);
				stars[c] = new double[n][];
				double x = cx, y = cy, z = cz;
				for (int i = 0; i < n; i++) {
					x += (r.nextDouble() - 0.5) * 0.16;
					y += (r.nextDouble() - 0.5) * 0.16;
					z += (r.nextDouble() - 0.5) * 0.16;
					double l = Math.sqrt(x * x + y * y + z * z);
					stars[c][i] = new double[]{x / l, y / l, z / l, 0.6 + r.nextDouble() * 0.8, r.nextDouble() * 10};
				}
			}
			built[0] = count;
		}

		@Override
		public void frame(Draw d, float dt) {
			if (d == null || mc.level == null || mc.level.dimension() != Level.OVERWORLD) return;
			long t = Compat.dayTime() % 24000L;
			// fade in at dusk and out at dawn
			float night = debugAlways ? 1f : t < 12500 || t > 23500 ? 0f : Math.min(1f, Math.min((t - 12500) / 1000f, (23500 - t) / 1000f));
			night *= 1f - mc.level.getRainLevel(1f);
			if (night <= 0.02f || !mc.level.canSeeSky(BlockPos.containing(Compat.cameraPos()))) return;
			if (built[0] != i("count")) build(i("count"));
			float gui = (float) mc.getWindow().getGuiScale();
			Fx.beginFrame(d, gui);
			d.push();
			d.scale(1f / gui, 1f / gui);
			Vec3 cam = Compat.cameraPos();
			// the sky turns once a day around the east-west axis, like the sun
			double ang = (t / 24000.0) * Math.PI * 2, ca = Math.cos(ang), sa = Math.sin(ang);
			double now = System.nanoTime() / 1e9;
			int color = color("color");
			drawnStars = 0;
			for (double[][] c : stars) {
				float px = 0, py = 0;
				boolean prev = false;
				for (double[] s : c) {
					// sky frame (x east, y south-ish, z up) turned by the time of day into world (x, y up, z)
					double wx = s[0] * ca - s[2] * sa, wy = s[0] * sa + s[2] * ca, wz = s[1];
					boolean ok = wy > 0.05 && Fx.project(cam.x + wx * 200, cam.y + wy * 200, cam.z + wz * 200, a);
					if (ok && a[0] > -50 && a[1] > -50 && a[0] < d.width() * gui + 50 && a[1] < d.height() * gui + 50) drawnStars++;
					if (ok) {
						float tw = bool("twinkle") ? 0.75f + 0.25f * (float) Math.sin(now * 2.3 + s[4]) : 1f;
						int sc = Colors.alpha(color, night * tw);
						float size = (float) (2.2 + s[3] * 2.2) * Math.max(1f, gui * 0.6f);
						Fx.line(d, a[0] - size, a[1], a[0] + size, a[1], Math.max(1f, size * 0.55f), sc);
						Fx.line(d, a[0], a[1] - size, a[0], a[1] + size, Math.max(1f, size * 0.55f), sc);
						if (prev && bool("lines")) Fx.line(d, px, py, a[0], a[1], Math.max(1f, gui * 0.6f), Colors.alpha(color, night * 0.45f));
						px = a[0];
						py = a[1];
					}
					prev = ok;
				}
			}
			d.pop();
		}
	}

	// ───────── Money Rain ─────────
	public static final class MoneyRain extends Module implements Combat.Listener {
		public int bursts;

		@Override
		public void tick() {
			LocalPlayer p = mc.player;
			if (p == null || mc.isPaused() || !bool("rain")) return;
			float density = f("density") * Fx.density;
			int n = (int) density + (Fx.RNG.nextFloat() < density % 1f ? 1 : 0);
			for (int i = 0; i < n; i++) {
				double ang = Fx.RNG.nextDouble() * Math.PI * 2, r = 2 + Math.sqrt(Fx.RNG.nextDouble()) * 7;
				boolean coin = Fx.RNG.nextInt(4) == 0;
				Fx.spawn(p.getX() + Math.cos(ang) * r, p.getY() + rnd(4f, 7f), p.getZ() + Math.sin(ang) * r, rnd(-0.4f, 0.4f), coin ? -1.5f : -0.5f, rnd(-0.4f, 0.4f), coin ? 2f : 0.25f, 0.8f,
						rnd(4f, 6f), coin ? 1.8f : 4.5f, coin ? 0xFFFFD34D : 0xFF4FBF5B, coin ? 0xFFFFF2A8 : 0xFF2E8C3E, coin ? Fx.CIRCLE : Fx.SQUARE, coin ? 0.5f : 0f, 0.95f, true);
			}
		}

		@Override
		public void onKill(LivingEntity target, Vec3 pos) {
			if (bool("onKill")) burst(pos);
		}

		public void burst(Vec3 pos) {
			bursts++;
			Fx.Style s = new Fx.Style();
			s.color1 = 0xFF4FBF5B;
			s.color2 = 0xFFFFD34D;
			s.shape = Fx.SQUARE;
			s.size = 1.4f;
			s.duration = 1.6f;
			s.glow = 0.3f;
			Fx.burst("fountain", pos, 40, s);
			Fx.ring(pos, 0.2f, 3f, 0.6f, 0xFFFFD34D, 0.8f, false);
		}
	}
}
