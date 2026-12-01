package gg.airclient.fx;

import gg.airclient.compat.Compat;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Air Client's visual effects engine. Particles live in world space, are
 * simulated per frame and projected to the screen with the real camera, then
 * drawn as shaped, glowing sprites in the HUD pass. Because it only draws 2D
 * primitives it behaves identically on every supported Minecraft version.
 *
 * Purely cosmetic: nothing here touches gameplay, entities or packets.
 */
public final class Fx {
	public static final int CIRCLE = 0, SQUARE = 1, STAR = 2, SPARK = 3, RING = 4, HEART = 5;

	public static int shape(String name) {
		return switch (name) {
			case "square" -> SQUARE;
			case "star" -> STAR;
			case "spark" -> SPARK;
			case "ring" -> RING;
			case "heart" -> HEART;
			default -> CIRCLE;
		};
	}

	// 9x9 row masks: for each row, [from, to) pairs. Scaled per particle.
	private static final int N = 9;
	private static final int[][][] MASKS = new int[6][][];

	static {
		String[][] art = {
				{"..#####..", ".#######.", "#########", "#########", "#########", "#########", "#########", ".#######.", "..#####.."},
				{"#########", "#########", "#########", "#########", "#########", "#########", "#########", "#########", "#########"},
				{"....#....", "....#....", "...###...", ".#######.", "#########", ".#######.", "...###...", "....#....", "....#...."},
				{"....#....", "....#....", "....#....", "...###...", "#########", "...###...", "....#....", "....#....", "....#...."},
				{"..#####..", ".##...##.", "##.....##", "#.......#", "#.......#", "#.......#", "##.....##", ".##...##.", "..#####.."},
				{".##...##.", "####.####", "#########", "#########", "#########", ".#######.", "..#####..", "...###...", "....#...."},
		};
		for (int s = 0; s < art.length; s++) {
			MASKS[s] = new int[N][];
			for (int r = 0; r < N; r++) {
				List<Integer> runs = new ArrayList<>();
				String row = art[s][r];
				int start = -1;
				for (int c = 0; c <= N; c++) {
					boolean on = c < N && row.charAt(c) == '#';
					if (on && start < 0) start = c;
					if (!on && start >= 0) {
						runs.add(start);
						runs.add(c);
						start = -1;
					}
				}
				MASKS[s][r] = runs.stream().mapToInt(Integer::intValue).toArray();
			}
		}
	}

	// ── particle pool (structure of arrays) ──
	private static final int CAP = 4096;
	private static final double[] px = new double[CAP], py = new double[CAP], pz = new double[CAP];
	private static final float[] vx = new float[CAP], vy = new float[CAP], vz = new float[CAP];
	private static final float[] gravity = new float[CAP], drag = new float[CAP];
	private static final float[] life = new float[CAP], maxLife = new float[CAP], size = new float[CAP], glow = new float[CAP], alpha = new float[CAP];
	private static final int[] c1 = new int[CAP], c2 = new int[CAP], shape = new int[CAP];
	private static final boolean[] fade = new boolean[CAP], shrink = new boolean[CAP];
	private static int count;

	private static final class Ring {
		double x, y, z;
		float radius, grow, life, maxLife, alpha;
		int color;
		boolean vertical;
	}

	private static final class Number {
		double x, y, z;
		float vy, vxz, life, maxLife, scale;
		String text;
		int color;
		int motion;
		float angle;
	}

	private static final class Flash {
		int color;
		float life, maxLife;
		boolean vignette;
	}

	/** A jagged streak of light between world points (lightning). */
	private static final class Bolt {
		double[] points;
		float life, maxLife, width;
		int color;
	}

	/** A step of a multi-stage effect that runs after a delay. */
	private static final class Delayed {
		float in;
		Runnable run;
	}

	private static final List<Bolt> bolts = new ArrayList<>();
	private static final List<Delayed> delayed = new ArrayList<>();
	private static final List<Ring> rings = new ArrayList<>();
	private static final List<Number> numbers = new ArrayList<>();
	private static final List<Flash> flashes = new ArrayList<>();
	public static final Random RNG = new Random();

	// global controls (Particle Customizer module)
	public static float density = 1f;
	public static float sizeScale = 1f;
	public static int limit = 1200;
	public static boolean performanceMode;
	/** Aspect Ratio: how much the world is stretched sideways (window aspect / drawn aspect). */
	public static float stretchX = 1f;
	public static boolean occlusion = true;

	private Fx() {
	}

	/** Self-test: the particles closest to the camera, as colour/shape/size/life. */
	public static String nearCamera(double within) {
		net.minecraft.world.phys.Vec3 cam = gg.airclient.compat.Compat.cameraPos();
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < count; i++) {
			double dx = px[i] - cam.x, dy = py[i] - cam.y, dz = pz[i] - cam.z;
			if (dx * dx + dy * dy + dz * dz < within * within) b.append(String.format("[%08X shape %d size %.1f life %.1f/%.1f v %.1f,%.1f,%.1f] ", c1[i], shape[i], size[i], life[i], maxLife[i], vx[i], vy[i], vz[i]));
		}
		return b.toString();
	}

	public static int count() {
		return count;
	}

	public static void clear() {
		count = 0;
		bolts.clear();
		delayed.clear();
		rings.clear();
		numbers.clear();
		flashes.clear();
	}

	/** Scales a requested particle amount by the global density, never below one. */
	public static int amount(double requested) {
		return Math.max(1, (int) Math.round(requested * density));
	}

	public static void spawn(double x, double y, double z, float dx, float dy, float dz, float grav, float dragK, float seconds, float sz, int col1, int col2,
			int shp, float glowK, float a, boolean fadeOut) {
		if (count >= Math.min(CAP, limit)) return;
		int i = count++;
		px[i] = x;
		py[i] = y;
		pz[i] = z;
		vx[i] = dx;
		vy[i] = dy;
		vz[i] = dz;
		gravity[i] = grav;
		drag[i] = dragK;
		life[i] = seconds;
		maxLife[i] = seconds;
		size[i] = sz * sizeScale;
		c1[i] = col1;
		c2[i] = col2;
		shape[i] = shp;
		glow[i] = performanceMode ? 0f : glowK;
		alpha[i] = a;
		fade[i] = fadeOut;
		shrink[i] = true;
	}

	public static void ring(Vec3 pos, float startRadius, float growPerSecond, float seconds, int color, float a, boolean vertical) {
		if (rings.size() > 32) return;
		Ring r = new Ring();
		r.x = pos.x;
		r.y = pos.y;
		r.z = pos.z;
		r.radius = startRadius;
		r.grow = growPerSecond;
		r.life = seconds;
		r.maxLife = seconds;
		r.color = color;
		r.alpha = a;
		r.vertical = vertical;
		rings.add(r);
	}

	/** Runs a later stage of an effect after the given time (game time, pauses with the game). */
	public static void later(float seconds, Runnable run) {
		if (delayed.size() > 96) return;
		Delayed d = new Delayed();
		d.in = seconds;
		d.run = run;
		delayed.add(d);
	}

	/** A lightning bolt from one point to another with random kinks. */
	public static void bolt(Vec3 from, Vec3 to, int segments, float jitter, float seconds, float width, int color) {
		if (bolts.size() > 12) return;
		Bolt b = new Bolt();
		b.points = new double[(segments + 1) * 3];
		for (int i = 0; i <= segments; i++) {
			double t = i / (double) segments;
			// no kink at either end, the most in the middle
			double k = Math.sin(t * Math.PI) * jitter;
			b.points[i * 3] = from.x + (to.x - from.x) * t + (RNG.nextDouble() - 0.5) * 2 * k;
			b.points[i * 3 + 1] = from.y + (to.y - from.y) * t;
			b.points[i * 3 + 2] = from.z + (to.z - from.z) * t + (RNG.nextDouble() - 0.5) * 2 * k;
		}
		b.life = seconds;
		b.maxLife = seconds;
		b.width = width;
		b.color = color;
		bolts.add(b);
	}

	public static void number(Vec3 pos, String text, int color, float scale, float seconds, int motion) {
		if (numbers.size() > 48) numbers.remove(0);
		Number n = new Number();
		n.x = pos.x + (RNG.nextFloat() - 0.5) * 0.6;
		n.y = pos.y;
		n.z = pos.z + (RNG.nextFloat() - 0.5) * 0.6;
		n.vy = motion == 2 ? 0f : motion == 1 ? 2.2f : 0.9f;
		n.vxz = motion == 1 ? 0.8f : 0f;
		n.angle = RNG.nextFloat() * 6.283f;
		n.text = text;
		n.color = color;
		n.scale = scale;
		n.life = seconds;
		n.maxLife = seconds;
		n.motion = motion;
		numbers.add(n);
	}

	public static void flash(int color, float seconds, boolean vignette) {
		if (flashes.size() > 6) flashes.remove(0);
		Flash f = new Flash();
		f.color = color;
		f.life = seconds;
		f.maxLife = seconds;
		f.vignette = vignette;
		flashes.add(f);
	}

	/** Parameters shared by the particle effect modules. */
	public static final class Style {
		public int shape, color1, color2;
		public float size = 1f, speed = 1f, duration = 0.7f, opacity = 1f, glow = 0.6f;
		public boolean fade = true;
	}

	private static float rnd(float lo, float hi) {
		return lo + RNG.nextFloat() * (hi - lo);
	}

	private static int mix(Style s) {
		return Colors.lerp(s.color1, s.color2, RNG.nextFloat());
	}

	/** Emits one of the named burst styles at a world position. */
	public static void burst(String style, Vec3 p, int amount, Style s) {
		int n = amount(amount);
		float sp = s.speed;
		switch (style) {
			case "fountain" -> {
				for (int i = 0; i < n; i++) {
					float a = rnd(0, 6.283f);
					float r = rnd(0.4f, 1.6f) * sp;
					spawn(p.x, p.y, p.z, (float) Math.cos(a) * r, rnd(3.5f, 6.5f) * sp, (float) Math.sin(a) * r, 12f, 0.6f, s.duration * rnd(0.8f, 1.3f),
							s.size * rnd(2.2f, 3.6f), mix(s), s.color2, s.shape, s.glow, s.opacity, s.fade);
				}
			}
			case "spiral" -> {
				for (int i = 0; i < n; i++) {
					float t = i / (float) n;
					float a = t * 12.566f;
					float r = 0.25f + t * 0.5f;
					spawn(p.x + Math.cos(a) * r, p.y - 0.5 + t * 1.6, p.z + Math.sin(a) * r, (float) -Math.sin(a) * 2.2f * sp, 0.9f * sp, (float) Math.cos(a) * 2.2f * sp, 0f,
							1.8f, s.duration * (0.7f + t * 0.6f), s.size * rnd(2.4f, 3.4f), Colors.lerp(s.color1, s.color2, t), s.color2, s.shape, s.glow, s.opacity, s.fade);
				}
			}
			case "shockwave" -> {
				for (int i = 0; i < n; i++) {
					float a = i / (float) n * 6.283f;
					float r = rnd(4.5f, 5.5f) * sp;
					spawn(p.x, p.y, p.z, (float) Math.cos(a) * r, rnd(-0.2f, 0.4f), (float) Math.sin(a) * r, 0f, 3.2f, s.duration, s.size * rnd(2.4f, 3.2f), mix(s), s.color2, s.shape,
							s.glow, s.opacity, s.fade);
				}
				ring(p, 0.2f, 5f * sp, s.duration * 0.8f, s.color1, s.opacity, false);
			}
			case "confetti" -> {
				for (int i = 0; i < n; i++) {
					float a = rnd(0, 6.283f);
					float r = rnd(1.5f, 4.5f) * sp;
					int col = RNG.nextInt(3) == 0 ? Colors.hsv(RNG.nextFloat(), 0.6f, 1f) : mix(s);
					spawn(p.x, p.y, p.z, (float) Math.cos(a) * r, rnd(2f, 6f) * sp, (float) Math.sin(a) * r, 9f, 1.4f, s.duration * rnd(1.1f, 1.8f), s.size * rnd(2f, 3.2f), col, col,
							RNG.nextBoolean() ? SQUARE : s.shape, s.glow * 0.5f, s.opacity, s.fade);
				}
			}
			case "nova" -> {
				for (int i = 0; i < n; i++) {
					// uniform directions on a sphere
					float u = rnd(-1f, 1f);
					float a = rnd(0, 6.283f);
					float h = (float) Math.sqrt(1 - u * u);
					float r = rnd(3.5f, 7f) * sp;
					spawn(p.x, p.y, p.z, h * (float) Math.cos(a) * r, u * r, h * (float) Math.sin(a) * r, 2f, 2.6f, s.duration * rnd(0.7f, 1.2f), s.size * rnd(2.4f, 4f), mix(s), s.color2,
							s.shape, s.glow, s.opacity, s.fade);
				}
			}
			case "lightning" -> {
				// a bolt from the sky with a side branch, sparks where it lands
				Vec3 top = p.add(rnd(-2.5f, 2.5f), 16, rnd(-2.5f, 2.5f));
				bolt(top, p, 12, 1.1f, 0.6f, 3.6f, s.color1);
				Vec3 mid = p.add((top.x - p.x) * 0.45, 7, (top.z - p.z) * 0.45);
				bolt(mid, p.add(rnd(-3f, 3f), 1.5, rnd(-3f, 3f)), 6, 0.6f, 0.45f, 2f, s.color2);
				later(0.12f, () -> bolt(top, p, 12, 0.8f, 0.45f, 2.6f, s.color2));
				later(0.3f, () -> bolt(top, p, 12, 0.5f, 0.3f, 2f, s.color1));
				for (int i = 0; i < n; i++) {
					float a = rnd(0, 6.283f);
					float r = rnd(2f, 6f) * sp;
					spawn(p.x, p.y - 0.4, p.z, (float) Math.cos(a) * r, rnd(1f, 5f) * sp, (float) Math.sin(a) * r, 11f, 2.4f, s.duration * rnd(0.4f, 0.8f), s.size * rnd(1.8f, 3f),
							Colors.lerp(s.color1, 0xFFFFFFFF, 0.5f), s.color2, SPARK, s.glow, s.opacity, s.fade);
				}
				ring(p.add(0, -0.4, 0), 0.2f, 6f * sp, s.duration * 0.5f, s.color1, s.opacity, false);
			}
			case "vortex" -> {
				// three waves swirling in and up around the spot
				int per = Math.max(1, n / 3);
				for (int wave = 0; wave < 3; wave++) {
					final int w = wave;
					later(wave * 0.12f, () -> {
						for (int i = 0; i < per; i++) {
							float a = i / (float) per * 6.283f + w * 0.9f;
							float r = rnd(1.1f, 1.9f);
							float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
							spawn(p.x + cos * r, p.y - 0.7 + w * 0.25, p.z + sin * r, (-sin * 4.2f - cos * 1.5f) * sp, rnd(1.6f, 3.6f) * sp, (cos * 4.2f - sin * 1.5f) * sp, -0.5f, 0.9f,
									s.duration * rnd(0.8f, 1.2f), s.size * rnd(2.2f, 3.4f), mix(s), s.color2, s.shape, s.glow, s.opacity, s.fade);
						}
					});
				}
			}
			case "blackhole" -> {
				// everything falls into one point, then it bursts
				float pull = Math.max(0.35f, s.duration * 0.5f);
				for (int i = 0; i < n; i++) {
					float u = rnd(-1f, 1f);
					float a = rnd(0, 6.283f);
					float h = (float) Math.sqrt(1 - u * u);
					float r = rnd(2.2f, 3.6f);
					float t = pull * rnd(0.7f, 1f);
					float x = h * (float) Math.cos(a), z = h * (float) Math.sin(a);
					spawn(p.x + x * r, p.y + u * r, p.z + z * r, -x * r / t, -u * r / t, -z * r / t, 0f, 0f, t, s.size * rnd(2.4f, 3.8f), s.color2, s.color1, s.shape, s.glow, s.opacity,
							false);
				}
				ring(p, 3.2f, -3.2f / pull, pull, s.color2, s.opacity, false);
				later(pull, () -> {
					for (int i = 0; i < n / 2 + 4; i++) {
						float u = rnd(-1f, 1f);
						float a = rnd(0, 6.283f);
						float h = (float) Math.sqrt(1 - u * u);
						float r = rnd(5f, 9f) * sp;
						spawn(p.x, p.y, p.z, h * (float) Math.cos(a) * r, u * r, h * (float) Math.sin(a) * r, 0f, 3.4f, s.duration * rnd(0.4f, 0.7f), s.size * rnd(2f, 3.2f),
								Colors.lerp(s.color1, 0xFFFFFFFF, 0.6f), s.color2, s.shape, s.glow, s.opacity, s.fade);
					}
					ring(p, 0.2f, 7f * sp, s.duration * 0.5f, s.color1, s.opacity, false);
					ring(p, 0.2f, 5f * sp, s.duration * 0.5f, s.color2, s.opacity, true);
				});
			}
			case "firework" -> {
				// a rocket climbs with a spark trail and bursts above the spot
				float climb = 0.42f, height = 2.8f;
				for (int k = 0; k < 9; k++) {
					final float t = k / 9f;
					later(t * climb, () -> {
						for (int j = 0; j < 2; j++) {
							spawn(p.x, p.y + t * height, p.z, rnd(-0.4f, 0.4f), rnd(-1.5f, -0.3f), rnd(-0.4f, 0.4f), 2f, 1.5f, 0.35f, s.size * rnd(1.6f, 2.4f), 0xFFFFFFFF, s.color1, SPARK,
									s.glow, s.opacity, true);
						}
					});
				}
				later(climb, () -> {
					Vec3 top = p.add(0, height, 0);
					for (int i = 0; i < n; i++) {
						float u = rnd(-1f, 1f);
						float a = rnd(0, 6.283f);
						float h = (float) Math.sqrt(1 - u * u);
						float r = rnd(4.6f, 5.4f) * sp;
						spawn(top.x, top.y, top.z, h * (float) Math.cos(a) * r, u * r, h * (float) Math.sin(a) * r, 3.5f, 2.2f, s.duration * rnd(0.8f, 1.1f), s.size * rnd(2.2f, 3.2f),
								i % 2 == 0 ? s.color1 : s.color2, s.color2, s.shape, s.glow, s.opacity, s.fade);
					}
					later(0.28f, () -> {
						for (int i = 0; i < n / 3 + 2; i++) {
							spawn(top.x + rnd(-2.2f, 2.2f), top.y + rnd(-2f, 2f), top.z + rnd(-2.2f, 2.2f), 0f, rnd(-0.6f, 0.2f), 0f, 1.5f, 0.5f, rnd(0.15f, 0.4f), s.size * rnd(1.6f, 2.6f),
									0xFFFFFFFF, s.color1, STAR, s.glow, s.opacity, true);
						}
					});
				});
			}
			case "shatter" -> {
				// shards thrown out flat and pulled down hard, like breaking glass
				for (int i = 0; i < n; i++) {
					float a = rnd(0, 6.283f);
					float r = rnd(1.2f, 4.2f) * sp;
					int col = RNG.nextInt(4) == 0 ? 0xFFFFFFFF : mix(s);
					spawn(p.x, p.y + rnd(-0.6f, 0.6f), p.z, (float) Math.cos(a) * r, rnd(0.5f, 4.5f) * sp, (float) Math.sin(a) * r, 15f, 0.9f, s.duration * rnd(0.7f, 1.2f),
							s.size * rnd(2.6f, 5f), col, s.color2, SQUARE, s.glow * 0.4f, s.opacity, s.fade);
				}
				ring(p, 0.2f, 6.5f * sp, s.duration * 0.45f, 0xFFFFFFFF, s.opacity * 0.8f, false);
			}
			case "galaxy" -> {
				// a flat, slowly turning disc with three arms and a bright core
				for (int i = 0; i < n; i++) {
					float t = i / (float) n;
					float a = (i % 3) * 2.094f + t * 5.2f;
					float r = 0.25f + t * 2.3f;
					float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
					float v = (1.3f + t * 1.4f) * sp;
					spawn(p.x + cos * r, p.y + rnd(-0.08f, 0.08f), p.z + sin * r, -sin * v + cos * 0.5f, 0f, cos * v + sin * 0.5f, 0f, 0.35f, s.duration * rnd(1f, 1.5f),
							s.size * rnd(1.8f, 3.2f), Colors.lerp(s.color1, s.color2, t), s.color2, s.shape, s.glow, s.opacity, s.fade);
				}
				for (int i = 0; i < 6; i++) {
					spawn(p.x, p.y, p.z, rnd(-0.3f, 0.3f), rnd(-0.3f, 0.3f), rnd(-0.3f, 0.3f), 0f, 1f, s.duration * 1.2f, s.size * rnd(4f, 6f), 0xFFFFFFFF, s.color1, CIRCLE, s.glow, s.opacity,
							s.fade);
				}
			}
			case "pillar" -> {
				// a column of light shooting up, with rings climbing it
				for (int i = 0; i < n; i++) {
					float a = rnd(0, 6.283f);
					float r = rnd(0f, 0.4f);
					spawn(p.x + Math.cos(a) * r, p.y - 0.8 + rnd(0f, 1.2f), p.z + Math.sin(a) * r, 0f, rnd(5f, 12f) * sp, 0f, 0f, 0.7f, s.duration * rnd(0.6f, 1f), s.size * rnd(2.2f, 3.6f),
							Colors.lerp(s.color1, 0xFFFFFFFF, rnd(0f, 0.6f)), s.color2, s.shape, s.glow, s.opacity, s.fade);
				}
				for (int k = 0; k < 6; k++) {
					final int step = k;
					later(k * 0.07f, () -> ring(p.add(0, -0.6 + step * 0.75, 0), 0.25f, 1.6f * sp, s.duration * 0.5f, Colors.lerp(s.color1, s.color2, step / 5f), s.opacity, false));
				}
			}
			case "soul" -> {
				// slow wisps drifting up and apart
				for (int i = 0; i < n; i++) {
					float a = rnd(0, 6.283f);
					float r = rnd(0.1f, 0.45f);
					float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
					spawn(p.x + cos * r, p.y + rnd(-0.8f, 0.6f), p.z + sin * r, -sin * 0.9f * sp, rnd(1.1f, 2.6f) * sp, cos * 0.9f * sp, -0.4f, 0.35f, s.duration * rnd(1.1f, 1.7f),
							s.size * rnd(2.4f, 4.4f), Colors.lerp(s.color1, 0xFFFFFFFF, 0.35f), s.color2, CIRCLE, Math.max(s.glow, 0.8f), s.opacity * 0.85f, true);
				}
				later(0.2f, () -> spawn(p.x, p.y + 0.4, p.z, 0f, 1.6f * sp, 0f, 0f, 0.3f, s.duration * 1.4f, s.size * 7f, 0xFFFFFFFF, s.color1, s.shape == CIRCLE ? HEART : s.shape, s.glow,
						s.opacity, true));
			}
			default -> { // burst
				for (int i = 0; i < n; i++) {
					float u = rnd(-0.6f, 1f);
					float a = rnd(0, 6.283f);
					float h = (float) Math.sqrt(1 - u * u);
					float r = rnd(1.8f, 4.2f) * sp;
					spawn(p.x, p.y, p.z, h * (float) Math.cos(a) * r, u * r + 1.2f, h * (float) Math.sin(a) * r, 7f, 2.2f, s.duration * rnd(0.7f, 1.2f), s.size * rnd(2.2f, 3.6f), mix(s),
							s.color2, s.shape, s.glow, s.opacity, s.fade);
				}
			}
		}
	}

	// ── simulation + rendering ──
	private static double camX, camY, camZ;
	private static float fwdX, fwdY, fwdZ, rightX, rightZ, upX, upY, upZ;
	private static float focal;
	private static int screenW, screenH;
	private static final float[] proj = new float[3];

	private static void setupCamera(int pixelW, int pixelH) {
		Vec3 cam = Compat.cameraPos();
		camX = cam.x;
		camY = cam.y;
		camZ = cam.z;
		float yaw = (float) Math.toRadians(Compat.cameraYaw());
		float pitch = (float) Math.toRadians(Compat.cameraPitch());
		float cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
		float cy = (float) Math.cos(yaw), sy = (float) Math.sin(yaw);
		fwdX = -sy * cp;
		fwdY = -sp;
		fwdZ = cy * cp;
		rightX = -cy;
		rightZ = -sy;
		// up = right x forward
		upX = -rightZ * fwdY;
		upY = rightZ * fwdX - rightX * fwdZ;
		upZ = rightX * fwdY;
		screenW = pixelW;
		screenH = pixelH;
		focal = (float) (pixelH / 2.0 / Math.tan(Math.toRadians(Compat.fov()) / 2.0));
	}

	/** World -> screen pixels. Returns false when behind the camera. proj = {x, y, depth}. */
	private static boolean project(double x, double y, double z) {
		float dx = (float) (x - camX), dy = (float) (y - camY), dz = (float) (z - camZ);
		float depth = dx * fwdX + dy * fwdY + dz * fwdZ;
		if (depth < 0.15f) return false;
		float sx = dx * rightX + dz * rightZ;
		float sy = dx * upX + dy * upY + dz * upZ;
		proj[0] = screenW / 2f + sx / depth * focal * stretchX;
		proj[1] = screenH / 2f - sy / depth * focal;
		proj[2] = depth;
		return true;
	}

	/** Prepares the projection for this frame; needed before {@link #project(double, double, double, float[])}. */
	public static void beginFrame(Draw d, float guiScale) {
		setupCamera(Math.round(d.width() * guiScale), Math.round(d.height() * guiScale));
	}

	/** World -> real screen pixels into out = {x, y, depth}. False when behind the camera. */
	public static boolean project(double x, double y, double z, float[] out) {
		if (!project(x, y, z)) return false;
		out[0] = proj[0];
		out[1] = proj[1];
		out[2] = proj[2];
		return true;
	}

	/** How many real pixels one block covers at the given depth (after beginFrame). */
	public static float pixelsPerBlock(float depth) {
		return focal / Math.max(0.05f, depth);
	}

	/** A straight line in real pixels, drawn as one rotated quad. */
	public static void line(Draw d, float x1, float y1, float x2, float y2, float width, int argb) {
		float dx = x2 - x1, dy = y2 - y1;
		float len = (float) Math.sqrt(dx * dx + dy * dy);
		if (len < 0.5f || len > 8000f) return;
		d.push();
		d.translate(x1, y1);
		d.rotate((float) Math.atan2(dy, dx));
		int h = Math.max(1, Math.round(width));
		d.fill(0, -h / 2, Math.round(len), h - h / 2, argb);
		statFills++;
		d.pop();
	}

	private static boolean visible(double x, double y, double z) {
		Minecraft mc = Minecraft.getInstance();
		if (!occlusion || mc.level == null || mc.player == null) return true;
		Vec3 from = new Vec3(camX, camY, camZ);
		Vec3 to = new Vec3(x, y, z);
		if (from.distanceToSqr(to) < 1.0) return true;
		return mc.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() == HitResult.Type.MISS;
	}

	private static void drawShape(Draw d, int shp, float cx, float cy, float s, int argb) {
		if ((argb >>> 24) < 4) return;
		int[][] mask = MASKS[shp];
		float cell = s / N;
		if (cell < 0.5f) {
			// too small for the mask: a single quad reads the same
			int h = Math.max(1, Math.round(s / 2f));
			d.fill(Math.round(cx) - h, Math.round(cy) - h, Math.round(cx) + h, Math.round(cy) + h, argb);
			statFills++;
			return;
		}
		float x0 = cx - s / 2f, y0 = cy - s / 2f;
		for (int r = 0; r < N; r++) {
			int[] runs = mask[r];
			int y1 = Math.round(y0 + r * cell), y2 = Math.round(y0 + (r + 1) * cell);
			if (y2 <= y1) continue;
			for (int k = 0; k < runs.length; k += 2) {
				int x1 = Math.round(x0 + runs[k] * cell), x2 = Math.round(x0 + runs[k + 1] * cell);
				if (x2 > x1) {
					d.fill(x1, y1, x2, y2, argb);
					statFills++;
				}
			}
		}
	}

	/** A filled circle with as few rows as its size needs; used for the soft glow behind particles. */
	private static void disc(Draw d, float cx, float cy, float s, int argb) {
		if ((argb >>> 24) < 4) return;
		int rows = s < 9f ? 3 : s < 20f ? 5 : 7;
		float r = s / 2f, rowH = s / rows;
		for (int i = 0; i < rows; i++) {
			float mid = -r + (i + 0.5f) * rowH;
			float half = (float) Math.sqrt(Math.max(0f, r * r - mid * mid));
			int y1 = Math.round(cy - r + i * rowH), y2 = Math.round(cy - r + (i + 1) * rowH);
			int x1 = Math.round(cx - half), x2 = Math.round(cx + half);
			if (y2 > y1 && x2 > x1) {
				d.fill(x1, y1, x2, y2, argb);
				statFills++;
			}
		}
	}

	private static int occlusionCursor;
	private static final boolean[] hidden = new boolean[CAP];

	/**
	 * Advances and draws everything. `d` must be in GUI coordinates; rendering
	 * happens in real pixels for crisp small particles.
	 */
	public static void render(Draw d, float dt, float guiScale) {
		long started = System.nanoTime();
		simulateAndDraw(d, dt, guiScale);
		statNanos += System.nanoTime() - started;
		statFrames++;
	}

	// cost counters, read by the self-test
	public static long statNanos;
	public static int statFrames, statFills;

	public static void resetStats() {
		statNanos = 0;
		statFrames = 0;
		statFills = 0;
	}

	private static void simulateAndDraw(Draw d, float dt, float guiScale) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) {
			clear();
			return;
		}
		boolean paused = mc.isPaused();
		float step = paused ? 0f : dt;
		int pw = Math.round(d.width() * guiScale), ph = Math.round(d.height() * guiScale);

		// screen flashes first so particles sit on top
		for (int i = flashes.size() - 1; i >= 0; i--) {
			Flash f = flashes.get(i);
			f.life -= step;
			if (f.life <= 0) {
				flashes.remove(i);
				continue;
			}
			float k = f.life / f.maxLife;
			int c = Colors.alpha(f.color, k);
			if (f.vignette) vignette(d, c);
			else d.fill(0, 0, d.width(), d.height(), c);
		}

		// later stages of running effects
		for (int i = delayed.size() - 1; i >= 0; i--) {
			Delayed dl = delayed.get(i);
			dl.in -= step;
			if (dl.in <= 0) {
				delayed.remove(i);
				dl.run.run();
			}
		}

		if (count == 0 && rings.isEmpty() && numbers.isEmpty() && bolts.isEmpty()) return;
		setupCamera(pw, ph);
		d.push();
		d.scale(1f / guiScale, 1f / guiScale);

		// occlusion is re-tested for a slice of particles each frame to stay cheap
		int tests = Math.min(count, 48);
		for (int t = 0; t < tests; t++) {
			occlusionCursor = (occlusionCursor + 1) % Math.max(1, count);
			hidden[occlusionCursor] = !visible(px[occlusionCursor], py[occlusionCursor], pz[occlusionCursor]);
		}

		boolean crowded = count > 400;
		for (int i = 0; i < count; i++) {
			life[i] -= step;
			if (life[i] <= 0) {
				int last = --count;
				px[i] = px[last];
				py[i] = py[last];
				pz[i] = pz[last];
				vx[i] = vx[last];
				vy[i] = vy[last];
				vz[i] = vz[last];
				gravity[i] = gravity[last];
				drag[i] = drag[last];
				life[i] = life[last];
				maxLife[i] = maxLife[last];
				size[i] = size[last];
				glow[i] = glow[last];
				alpha[i] = alpha[last];
				c1[i] = c1[last];
				c2[i] = c2[last];
				shape[i] = shape[last];
				fade[i] = fade[last];
				hidden[i] = hidden[last];
				i--;
				continue;
			}
			float k = (float) Math.exp(-drag[i] * step);
			vx[i] *= k;
			vy[i] = vy[i] * k - gravity[i] * step;
			vz[i] *= k;
			px[i] += vx[i] * step;
			py[i] += vy[i] * step;
			pz[i] += vz[i] * step;
			if (hidden[i] || !project(px[i], py[i], pz[i])) continue;
			float depth = proj[2];
			if (depth > 96f) continue;
			float age = 1f - life[i] / maxLife[i];
			// size is in "world centimetres": perspective-correct like a real particle
			float s = size[i] * 0.022f * focal / depth * (1f - age * 0.45f);
			if (s < 0.6f) continue;
			if (depth < 0.5f) continue;
			s = Math.min(s, 64f);
			float a = alpha[i] * (fade[i] ? Math.min(1f, (1f - age) * 1.6f) : 1f) * Math.min(1f, age * 12f + 0.3f) * Math.min(1f, (depth - 0.5f) / 1.1f);
			int col = Colors.lerp(c1[i], c2[i], age);
			float x = proj[0], y = proj[1];
			if (x < -s || y < -s || x > pw + s || y > ph + s) continue;
			if (glow[i] > 0.01f && s > 2.5f) {
				// with many particles on screen one glow layer is enough
				if (!crowded) disc(d, x, y, s * 2.6f, Colors.alpha(col, a * 0.10f * glow[i]));
				disc(d, x, y, s * 1.7f, Colors.alpha(col, a * (crowded ? 0.26f : 0.20f) * glow[i]));
			}
			drawShape(d, shape[i], x, y, s, Colors.alpha(col, a));
			if (shape[i] != RING && s > 7f) {
				int h = Math.max(1, Math.round(s * 0.2f));
				d.fill(Math.round(x) - h, Math.round(y) - h, Math.round(x) + h, Math.round(y) + h, Colors.alpha(Colors.lerp(col, 0xFFFFFFFF, 0.7f), a * 0.85f));
				statFills++;
			}
		}

		for (int i = rings.size() - 1; i >= 0; i--) {
			Ring r = rings.get(i);
			r.life -= step;
			if (r.life <= 0) {
				rings.remove(i);
				continue;
			}
			r.radius += r.grow * step;
			if (r.radius <= 0.02f) continue;
			float k = r.life / r.maxLife;
			// a closed loop of straight pieces: one rectangle per piece instead of a dotted circle
			int segs = performanceMode ? 24 : 40;
			int col = Colors.alpha(r.color, r.alpha * k);
			float lastX = 0, lastY = 0, lastDepth = -1;
			for (int sgm = 0; sgm <= segs; sgm++) {
				double a = sgm / (double) segs * Math.PI * 2;
				double x = r.x + Math.cos(a) * r.radius;
				double y = r.vertical ? r.y + Math.sin(a) * r.radius : r.y;
				double z = r.vertical ? r.z : r.z + Math.sin(a) * r.radius;
				if (!project(x, y, z) || proj[2] > 96f) {
					lastDepth = -1;
					continue;
				}
				if (lastDepth > 0) {
					float w = Math.max(1.5f, 0.05f * focal / Math.min(lastDepth, proj[2]));
					if (!performanceMode) line(d, lastX, lastY, proj[0], proj[1], w * 2.6f, Colors.alpha(col, 0.2f));
					line(d, lastX, lastY, proj[0], proj[1], w, col);
				}
				lastX = proj[0];
				lastY = proj[1];
				lastDepth = proj[2];
			}
		}

		for (int i = bolts.size() - 1; i >= 0; i--) {
			Bolt b = bolts.get(i);
			b.life -= step;
			if (b.life <= 0) {
				bolts.remove(i);
				continue;
			}
			// flickers while it fades
			float k = b.life / b.maxLife;
			float a = (float) Math.sqrt(k) * (0.75f + 0.25f * (float) Math.sin(b.life * 90f));
			float lastX = 0, lastY = 0, lastDepth = -1;
			for (int p = 0; p < b.points.length / 3; p++) {
				if (!project(b.points[p * 3], b.points[p * 3 + 1], b.points[p * 3 + 2]) || proj[2] > 96f) {
					lastDepth = -1;
					continue;
				}
				if (lastDepth > 0) {
					float w = Math.max(1.5f, b.width * 0.03f * focal / Math.min(lastDepth, proj[2]));
					if (!performanceMode) line(d, lastX, lastY, proj[0], proj[1], w * 3.2f, Colors.alpha(b.color, a * 0.22f));
					line(d, lastX, lastY, proj[0], proj[1], w * 1.5f, Colors.alpha(b.color, a * 0.7f));
					line(d, lastX, lastY, proj[0], proj[1], Math.max(1f, w * 0.5f), Colors.alpha(0xFFFFFFFF, a));
				}
				lastX = proj[0];
				lastY = proj[1];
				lastDepth = proj[2];
			}
		}

		for (int i = numbers.size() - 1; i >= 0; i--) {
			Number n = numbers.get(i);
			n.life -= step;
			if (n.life <= 0) {
				numbers.remove(i);
				continue;
			}
			n.y += n.vy * step;
			if (n.motion == 1) {
				n.vy -= 5.5f * step;
				n.x += Math.cos(n.angle) * n.vxz * step;
				n.z += Math.sin(n.angle) * n.vxz * step;
			}
			if (!project(n.x, n.y, n.z) || proj[2] > 64f) continue;
			float age = 1f - n.life / n.maxLife;
			float pop = age < 0.12f ? 0.6f + age / 0.12f * 0.6f : 1.2f - Math.min(0.2f, (age - 0.12f) * 0.8f);
			float sc = Math.max(1f, Math.min(6f, n.scale * pop * 0.055f * focal / proj[2]));
			int col = Colors.alpha(n.color, Math.min(1f, (1f - age) * 2.2f));
			d.push();
			d.translate(proj[0], proj[1]);
			d.scale(sc, sc);
			d.text(n.text, -d.textWidth(n.text) / 2, -4, col, true);
			d.pop();
		}
		d.pop();
	}

	/** Darkened / tinted screen edges, cheap layered frame. */
	public static void vignette(Draw d, int argb) {
		int w = d.width(), h = d.height();
		int layers = 10;
		int band = Math.max(2, Math.min(w, h) / 28);
		for (int i = 0; i < layers; i++) {
			int c = Colors.alpha(argb, (1f - i / (float) layers) * 0.42f);
			int o = i * band;
			d.fill(o, o, w - o, o + band, c);
			d.fill(o, h - o - band, w - o, h - o, c);
			d.fill(o, o + band, o + band, h - o - band, c);
			d.fill(w - o - band, o + band, w - o, h - o - band, c);
		}
	}
}
