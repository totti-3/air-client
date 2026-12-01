package gg.airclient.modules;

import gg.airclient.AirClient;
import gg.airclient.compat.Compat;
import gg.airclient.core.Module;
import gg.airclient.fx.Fx;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * World-space visuals drawn with Air Client's own projected renderer: jump circles, landing dust,
 * footprints, ribbon trails, totem and explosion bursts, ambience, shooting stars, halo and hat.
 */
public final class WorldFx {
	private WorldFx() {
	}

	private static final Minecraft mc = Minecraft.getInstance();
	private static final float[] a = new float[3], b = new float[3];

	private static float rnd(float lo, float hi) {
		return lo + Fx.RNG.nextFloat() * (hi - lo);
	}

	private static double seconds() {
		return System.nanoTime() / 1e9;
	}

	/** Switches the surface to real pixels and prepares the projection; pair with {@link #end(Draw)}. */
	private static void begin(Draw d) {
		float gui = (float) mc.getWindow().getGuiScale();
		Fx.beginFrame(d, gui);
		d.push();
		d.scale(1f / gui, 1f / gui);
	}

	private static void end(Draw d) {
		d.pop();
	}

	/** A line between two world points whose width is given in blocks, so it shrinks with distance. */
	private static void seg(Draw d, double x1, double y1, double z1, double x2, double y2, double z2, float worldWidth, float minPx, int color, boolean glow) {
		if (!Fx.project(x1, y1, z1, a) || !Fx.project(x2, y2, z2, b)) return;
		if (a[2] < 0.35f || b[2] < 0.35f) return;
		float w = Math.max(minPx, Math.min(48f, worldWidth * Fx.pixelsPerBlock((a[2] + b[2]) * 0.5f)));
		if (glow) Fx.line(d, a[0], a[1], b[0], b[1], w * 3f, Colors.alpha(color, 0.2f));
		Fx.line(d, a[0], a[1], b[0], b[1], w, color);
	}

	private static void circle(Draw d, double cx, double y, double cz, double radius, int segs, float worldWidth, int color, boolean glow, double phase) {
		for (int i = 0; i < segs; i++) {
			double p = phase + i / (double) segs * Math.PI * 2, q = phase + (i + 1) / (double) segs * Math.PI * 2;
			seg(d, cx + Math.cos(p) * radius, y, cz + Math.sin(p) * radius, cx + Math.cos(q) * radius, y, cz + Math.sin(q) * radius, worldWidth, 1f, color, glow);
		}
	}

	private static boolean hiddenBehindBlocks(double x, double y, double z) {
		Vec3 cam = Compat.cameraPos(), point = new Vec3(x, y, z);
		if (cam.distanceToSqr(point) < 1.0) return false;
		return mc.level.clip(new ClipContext(cam, point, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() != HitResult.Type.MISS;
	}

	private static boolean thirdPerson() {
		return !mc.options.getCameraType().isFirstPerson();
	}

	/** Jump and landing detection, shared by the modules below and updated once per client tick. */
	private static final class Ground {
		static int tick = -1;
		static boolean on = true, landed, jumped;
		static double peakY, fall;

		static void update() {
			LocalPlayer p = mc.player;
			if (p == null || p.tickCount == tick) return;
			tick = p.tickCount;
			boolean g = p.onGround();
			landed = g && !on;
			jumped = !g && on && p.getY() - p.yo > 0.05;
			if (!g) peakY = Math.max(peakY, p.getY());
			if (landed) fall = peakY - p.getY();
			if (g) peakY = p.getY();
			on = g;
		}
	}

	// ───────── Jump Circles ─────────
	public static final class JumpCircles extends Module {
		@Override
		public void tick() {
			Ground.update();
			String when = str("when");
			if ((Ground.landed && !when.equals("jump")) || (Ground.jumped && !when.equals("landing"))) emit(mc.player.position());
		}

		public int fired;

		public void emit(Vec3 feet) {
			fired++;
			Vec3 p = feet.add(0, 0.03, 0);
			float r = f("radius"), t = f("duration"), o = f("opacity");
			int c1 = color("color"), c2 = color("color2");
			float grow = (r - 0.15f) / t;
			Fx.ring(p, 0.15f, grow, t, c1, o, false);
			switch (str("style")) {
				case "double" -> Fx.later(0.12f, () -> Fx.ring(p, 0.1f, grow * 0.8f, t, c2, o, false));
				case "pulse" -> {
					Fx.later(0.15f, () -> Fx.ring(p, 0.1f, grow, t, c2, o * 0.8f, false));
					Fx.later(0.3f, () -> Fx.ring(p, 0.1f, grow, t, c1, o * 0.6f, false));
				}
				case "reactor" -> {
					Fx.ring(p, r * 0.5f, -r * 0.4f / t, t, c2, o, false);
					for (int i = 0; i < 12; i++) {
						double ang = i / 12.0 * Math.PI * 2;
						Fx.spawn(p.x, p.y + 0.05, p.z, (float) Math.cos(ang) * r / t, 0.15f, (float) Math.sin(ang) * r / t, 0f, 1.2f, t, 3.5f, c1, c2, Fx.SPARK, 0.7f, o, true);
					}
				}
				default -> {
				}
			}
		}
	}

	// ───────── Landing FX ─────────
	public static final class LandingFx extends Module {
		@Override
		public void tick() {
			Ground.update();
			if (Ground.landed && Ground.fall >= num("minFall")) emit(mc.player.position(), Ground.fall);
		}

		public int fired;

		public void emit(Vec3 feet, double fall) {
			fired++;
			float power = (float) Math.min(1.0, fall / 8.0);
			if (bool("dust")) {
				BlockPos below = BlockPos.containing(feet.x, feet.y - 0.2, feet.z);
				int rgb = mc.level.getBlockState(below).getMapColor(mc.level, below).col;
				int c = rgb == 0 ? 0xFFB8B8B8 : 0xFF000000 | rgb;
				int light = Colors.lerp(c, 0xFFFFFFFF, 0.35f);
				int n = Fx.amount(i("amount") * (0.5 + power));
				for (int k = 0; k < n; k++) {
					double ang = Fx.RNG.nextDouble() * Math.PI * 2;
					float sp = rnd(1.2f, 3.2f) * (0.6f + power);
					Fx.spawn(feet.x + Math.cos(ang) * 0.25, feet.y + 0.06, feet.z + Math.sin(ang) * 0.25, (float) Math.cos(ang) * sp, rnd(0.3f, 1.4f), (float) Math.sin(ang) * sp, 2.5f, 2.6f,
							rnd(0.45f, 0.9f), rnd(3f, 5.5f), c, light, Fx.CIRCLE, 0f, 0.75f, true);
				}
			}
			Vec3 p = feet.add(0, 0.03, 0);
			if (bool("ring")) Fx.ring(p, 0.2f, 2.2f + power * 3f, 0.45f, color("ringColor"), 0.8f, false);
			if (bool("shockwave") && fall >= 6) {
				Fx.ring(p, 0.3f, 9f, 0.6f, color("ringColor"), 0.9f, false);
				Fx.later(0.1f, () -> Fx.ring(p, 0.2f, 7f, 0.6f, color("ringColor"), 0.55f, false));
			}
		}
	}

	// ───────── Footsteps ─────────
	public static final class Footsteps extends Module {
		private record Print(double x, double y, double z, float yaw, boolean left, double at) {
		}

		private final ArrayDeque<Print> prints = new ArrayDeque<>();
		private double walked;
		private boolean left;

		@Override
		protected void onDisable() {
			prints.clear();
		}

		@Override
		public void tick() {
			LocalPlayer p = mc.player;
			if (p == null || !p.onGround() || (bool("sprintOnly") && !p.isSprinting())) return;
			double dx = p.getX() - p.xo, dz = p.getZ() - p.zo;
			walked += Math.sqrt(dx * dx + dz * dz);
			if (walked < (p.isSprinting() ? 1.15 : 0.8)) return;
			walked = 0;
			add(p.getX(), p.getY(), p.getZ(), (float) Math.toDegrees(Math.atan2(-dx, dz)));
		}

		public void add(double x, double y, double z, float yawDeg) {
			left = !left;
			double yaw = Math.toRadians(yawDeg), side = (left ? 1 : -1) * 0.14;
			// sideways is perpendicular to the walking direction (-sin yaw, cos yaw)
			prints.add(new Print(x + Math.cos(yaw) * side, y + 0.02, z + Math.sin(yaw) * side, yawDeg, left, seconds()));
			while (prints.size() > 64) prints.poll();
		}

		@Override
		public void frame(Draw d, float dt) {
			if (d == null || prints.isEmpty() || mc.level == null) return;
			double now = seconds(), keep = num("seconds");
			while (!prints.isEmpty() && now - prints.peek().at > keep) prints.poll();
			String style = str("style");
			float size = f("size");
			begin(d);
			int index = 0;
			for (Print p : prints) {
				index++;
				float life = (float) (1.0 - (now - p.at) / keep);
				if (hiddenBehindBlocks(p.x, p.y + 0.1, p.z)) continue;
				int base = bool("chroma") ? Colors.chroma(index * 0.05f) : color("color");
				int c = Colors.alpha(base, Math.min(1f, life * 1.6f));
				double yaw = Math.toRadians(p.yaw), fx = -Math.sin(yaw), fz = Math.cos(yaw);
				switch (style) {
					case "glow" -> seg(d, p.x - fx * 0.06 * size, p.y, p.z - fz * 0.06 * size, p.x + fx * 0.06 * size, p.y, p.z + fz * 0.06 * size, 0.13f * size, 1.5f, c, true);
					case "rings" -> circle(d, p.x, p.y, p.z, 0.14 * size * (1.4 - life * 0.4), 12, 0.025f, c, false, 0);
					case "sparks" -> {
						for (int k = 0; k < 4; k++) {
							double ang = yaw + k * Math.PI / 2 + Math.PI / 4, r = 0.16 * size * (1.5 - life * 0.5);
							seg(d, p.x + Math.cos(ang) * r * 0.35, p.y, p.z + Math.sin(ang) * r * 0.35, p.x + Math.cos(ang) * r, p.y, p.z + Math.sin(ang) * r, 0.03f, 1f, c, true);
						}
					}
					default -> {
						// sole and heel as two short, thick strokes along the walking direction
						double len = 0.13 * size;
						seg(d, p.x + fx * 0.02 * size, p.y, p.z + fz * 0.02 * size, p.x + fx * (0.02 * size + len), p.y, p.z + fz * (0.02 * size + len), 0.11f * size, 1.5f, c, false);
						seg(d, p.x - fx * 0.14 * size, p.y, p.z - fz * 0.14 * size, p.x - fx * 0.06 * size, p.y, p.z - fz * 0.06 * size, 0.09f * size, 1.5f, c, false);
					}
				}
			}
			end(d);
		}

		public int count() {
			return prints.size();
		}
	}

	// ───────── Player Trails ─────────
	public static final class PlayerTrails extends Module {
		private record Point(double x, double y, double z, double at) {
		}

		private final ArrayList<Point> points = new ArrayList<>();

		@Override
		protected void onDisable() {
			points.clear();
		}

		public int count() {
			return points.size();
		}

		@Override
		public void frame(Draw d, float dt) {
			LocalPlayer p = mc.player;
			if (p == null || mc.level == null) return;
			double now = seconds(), keep = num("seconds");
			float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			Vec3 pos = p.getPosition(partial);
			double h = switch (str("height")) {
				case "feet" -> 0.1;
				case "head" -> p.getBbHeight() * 0.95;
				default -> p.getBbHeight() * 0.6;
			};
			Point last = points.isEmpty() ? null : points.get(points.size() - 1);
			if (last == null || sq(last.x - pos.x) + sq(last.y - (pos.y + h)) + sq(last.z - pos.z) > 0.01) points.add(new Point(pos.x, pos.y + h, pos.z, now));
			points.removeIf(q -> now - q.at > keep);
			if (points.size() > 400) points.subList(0, points.size() - 400).clear();
			if (d == null || points.size() < 2 || !thirdPerson()) return;

			String style = str("style");
			boolean glow = bool("glow");
			float width = f("width");
			int c1 = color("color"), c2 = color("color2");
			begin(d);
			for (int i = 1; i < points.size(); i++) {
				Point q = points.get(i - 1), r = points.get(i);
				float age = (float) ((now - r.at) / keep), k = 1f - age;
				int c = switch (style) {
					case "rainbow" -> Colors.hsv((float) ((r.at * 0.6) % 1.0), 0.6f, 1f);
					case "flame" -> Colors.lerp(0xFFFFE08A, 0xFFFF3B1F, age);
					default -> Colors.lerp(c1, c2, age);
				};
				c = Colors.alpha(c, k);
				float w = 0.02f * width * (style.equals("flame") ? k : 0.4f + 0.6f * k);
				if (style.equals("twin")) {
					// two ribbons left and right of the walking direction
					double dx = r.x - q.x, dz = r.z - q.z, len = Math.sqrt(dx * dx + dz * dz);
					if (len < 1e-4) continue;
					double ox = -dz / len * 0.28, oz = dx / len * 0.28;
					seg(d, q.x + ox, q.y, q.z + oz, r.x + ox, r.y, r.z + oz, w * 0.7f, 1f, c, glow);
					seg(d, q.x - ox, q.y, q.z - oz, r.x - ox, r.y, r.z - oz, w * 0.7f, 1f, c, glow);
				} else {
					double lift = style.equals("flame") ? age * 0.5 : 0;
					seg(d, q.x, q.y + lift, q.z, r.x, r.y + lift, r.z, w, 1f, c, glow);
				}
			}
			end(d);
		}

		private static double sq(double v) {
			return v * v;
		}
	}

	// ───────── Totem Particles ─────────
	public static final class TotemParticles extends Module {
		public int fired;

		public void pop(Entity e) {
			if (e == null || mc.level == null) return;
			if (e != mc.player && !bool("others")) return;
			burst(e.position().add(0, e.getBbHeight() * 0.55, 0));
		}

		public void burst(Vec3 p) {
			fired++;
			Fx.Style s = new Fx.Style();
			s.color1 = color("color1");
			s.color2 = color("color2");
			s.size = 1.1f;
			s.duration = 1.3f;
			s.glow = 0.8f;
			String style = str("style");
			s.shape = style.equals("hearts") ? Fx.HEART : style.equals("sparks") ? Fx.SPARK : Fx.STAR;
			String burst = switch (style) {
				case "nova" -> "nova";
				case "firework" -> "firework";
				case "galaxy" -> "galaxy";
				default -> "fountain";
			};
			Fx.burst(burst, p, i("amount"), s);
			if (bool("rings")) {
				Fx.ring(p, 0.2f, 3.2f, 0.7f, s.color1, 0.9f, false);
				Fx.later(0.15f, () -> Fx.ring(p, 0.2f, 2.4f, 0.7f, s.color2, 0.7f, true));
			}
		}
	}

	/** Called by the network hook when any entity uses a totem. */
	public static void onTotem(Entity e) {
		if (AirClient.modules() == null) return;
		TotemParticles m = AirClient.modules().get(TotemParticles.class);
		if (m.enabled()) m.pop(e);
	}

	// ───────── Explosion FX ─────────
	public static final class ExplosionFx extends Module {
		public int fired;

		public void explode(Vec3 p, float radius) {
			if (mc.player == null) return;
			double dist = Math.sqrt(mc.player.distanceToSqr(p));
			if (dist > 72) return;
			fired++;
			float r = Math.max(2f, Math.min(8f, radius));
			Fx.Style s = new Fx.Style();
			s.color1 = color("color1");
			s.color2 = color("color2");
			s.size = 1.3f;
			s.duration = 1.1f;
			s.speed = 0.7f + r * 0.12f;
			s.glow = 0.9f;
			String style = str("style");
			s.shape = style.equals("void") ? Fx.CIRCLE : Fx.SPARK;
			Fx.burst(switch (style) {
				case "inferno" -> "fountain";
				case "nova" -> "nova";
				case "void" -> "blackhole";
				default -> "shockwave";
			}, p, i("amount"), s);
			Fx.ring(p, 0.3f, r * 3.2f, 0.5f, 0xFFFFFFFF, 0.9f, false);
			Fx.later(0.08f, () -> Fx.ring(p, 0.3f, r * 2.4f, 0.6f, s.color1, 0.8f, false));
			Fx.later(0.05f, () -> Fx.ring(p, 0.2f, r * 2.2f, 0.5f, s.color2, 0.6f, true));
			// slow embers that hang in the air for a moment
			for (int k = 0, n = Fx.amount(i("amount") * 0.4); k < n; k++) {
				Fx.spawn(p.x + rnd(-r, r) * 0.4, p.y + rnd(0, r) * 0.4, p.z + rnd(-r, r) * 0.4, rnd(-1.2f, 1.2f), rnd(0.6f, 2.6f), rnd(-1.2f, 1.2f), 1.4f, 0.9f, rnd(1.2f, 2.4f), rnd(2f, 3.5f),
						s.color1, s.color2, Fx.CIRCLE, 0.8f, 0.9f, true);
			}
			if (bool("flash") && dist < num("flashRange")) Fx.flash(Colors.alpha(s.color1, 0.3f * (float) (1 - dist / num("flashRange"))), 0.28f, false);
		}
	}

	public static void onExplosion(Vec3 center, float radius) {
		if (AirClient.modules() == null) return;
		ExplosionFx m = AirClient.modules().get(ExplosionFx.class);
		if (m.enabled()) m.explode(center, radius);
	}

	// ───────── World Effects ─────────
	public static final class WorldEffects extends Module {
		private float groundTimer;

		private int c1(int def) {
			return bool("customColors") ? color("color1") : def;
		}

		private int c2(int def) {
			return bool("customColors") ? color("color2") : def;
		}

		private boolean roll(float perTick) {
			return Fx.RNG.nextFloat() < perTick * f("density") * Fx.density;
		}

		/** A random spot on the ground near the player, or null when the surface is too far above or below. */
		private Vec3 groundSpot(double radius) {
			LocalPlayer p = mc.player;
			double ang = Fx.RNG.nextDouble() * Math.PI * 2, r = Math.sqrt(Fx.RNG.nextDouble()) * radius;
			double x = p.getX() + Math.cos(ang) * r, z = p.getZ() + Math.sin(ang) * r;
			int y = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z));
			if (Math.abs(y - p.getY()) > 8) return null;
			return new Vec3(x, y + 0.04, z);
		}

		@Override
		public void tick() {
			LocalPlayer p = mc.player;
			if (p == null || mc.level == null || mc.isPaused()) return;
			double radius = num("radius");
			for (int pass = 0; pass < 2; pass++) {
				double ang = Fx.RNG.nextDouble() * Math.PI * 2, r = Math.sqrt(Fx.RNG.nextDouble()) * radius;
				double x = p.getX() + Math.cos(ang) * r, z = p.getZ() + Math.sin(ang) * r, y = p.getY();
				if (bool("leaves") && roll(0.5f)) {
					Fx.spawn(x, y + rnd(4f, 9f), z, rnd(-0.5f, 0.5f), rnd(-0.3f, 0f), rnd(-0.5f, 0.5f), 0.55f, 0.8f, rnd(5f, 8f), rnd(4f, 6.5f), c1(Fx.RNG.nextBoolean() ? 0xFFEFA348 : 0xFFD9772E),
							c2(0xFFB94C36), Fx.SQUARE, 0f, 0.95f, true);
				}
				if (bool("bubbles") && roll(0.2f)) {
					Fx.spawn(x, y + rnd(-1f, 3f), z, rnd(-0.15f, 0.15f), rnd(0.2f, 0.5f), rnd(-0.15f, 0.15f), -0.12f, 0.4f, rnd(4f, 7f), rnd(5f, 9f), c1(0xFFBDA1FF), c2(0xFFA6F8EE), Fx.RING, 0.25f,
							0.85f, true);
				}
				if (bool("souls") && roll(0.12f)) {
					Fx.spawn(x, y + rnd(0.3f, 4f), z, rnd(-0.6f, 0.6f), rnd(-0.1f, 0.3f), rnd(-0.6f, 0.6f), 0f, 0.05f, rnd(6f, 9f), rnd(3.5f, 5f), c1(0xFF99F4EC), c2(0xFFD8C0FF), Fx.CIRCLE, 1f, 0.8f,
							true);
				}
				if (bool("shards") && roll(0.1f)) {
					Fx.spawn(x, y + rnd(1f, 6f), z, rnd(-0.1f, 0.1f), rnd(-0.05f, 0.12f), rnd(-0.1f, 0.1f), 0f, 0f, rnd(6f, 10f), rnd(5f, 8f), c1(0xFFA893FF), c2(0xFFD9F6FF), Fx.STAR, 0.6f, 0.9f,
							true);
				}
				if (bool("moths") && roll(0.15f)) {
					Fx.spawn(x, y + rnd(0.5f, 5f), z, rnd(-1.4f, 1.4f), rnd(-0.2f, 0.7f), rnd(-1.4f, 1.4f), -0.1f, 0.35f, rnd(4f, 7f), rnd(3f, 4.5f), c1(0xFFE8DDFF), c2(0xFFB88CFF), Fx.SPARK, 0.7f,
							0.9f, true);
				}
			}
			groundTimer -= 0.05f * f("density");
			if (groundTimer > 0) return;
			groundTimer = rnd(0.5f, 1.1f);
			Vec3 g = groundSpot(radius);
			if (g == null) return;
			int pick = Fx.RNG.nextInt(3);
			if (pick == 0 && bool("runes")) rune(g);
			else if (pick == 1 && bool("pillars")) pillar(g);
			else if (pick == 2 && bool("rifts")) rift(g);
		}

		private void rune(Vec3 g) {
			int a1 = c1(0xFFB88CFF), a2 = c2(0xFFF4DDFF);
			Fx.ring(g, 0.9f, 0.08f, 3.2f, a1, 0.85f, false);
			Fx.ring(g, 0.45f, 0.06f, 3.2f, a2, 0.7f, false);
			for (int k = 0; k < 6; k++) {
				double ang = k / 6.0 * Math.PI * 2;
				Fx.spawn(g.x + Math.cos(ang) * 0.9, g.y + 0.05, g.z + Math.sin(ang) * 0.9, 0f, rnd(0.15f, 0.4f), 0f, 0f, 0f, 3f, 4f, a2, a1, Fx.STAR, 0.7f, 0.9f, true);
			}
		}

		private void pillar(Vec3 g) {
			int a1 = c1(0xFFC4A0FF), a2 = c2(0xFFFFFFFF);
			Fx.bolt(g, g.add(0, rnd(5f, 9f), 0), 1, 0f, 2.4f, 3f, a1);
			Fx.ring(g, 0.2f, 0.35f, 2.4f, a2, 0.8f, false);
		}

		private void rift(Vec3 g) {
			int a1 = c1(0xFFB984FF);
			Vec3 from = g.add(rnd(-0.6f, 0.6f), rnd(1.2f, 2.6f), rnd(-0.6f, 0.6f)), to = from.add(rnd(-1.4f, 1.4f), rnd(0.6f, 1.8f), rnd(-1.4f, 1.4f));
			Fx.bolt(from, to, 6, 0.3f, 0.3f, 2f, a1);
			Fx.later(0.22f, () -> Fx.bolt(from, to, 6, 0.3f, 0.25f, 2f, c2(0xFFFFFFFF)));
		}
	}

	// ───────── Shooting Stars ─────────
	public static final class ShootingStars extends Module {
		private static final class Star {
			double sx, sy, sz, vx, vy, vz;
			float age, life, speed, tail;
		}

		private final List<Star> stars = new ArrayList<>();
		private float timer;
		private int showerLeft;

		@Override
		protected void onDisable() {
			stars.clear();
		}

		public int count() {
			return stars.size();
		}

		private boolean skyVisible() {
			if (mc.level == null) return false;
			if (bool("nightOnly")) {
				long t = Compat.dayTime() % 24000L;
				if (t < 13000 || t > 23000) return false;
			}
			return mc.level.canSeeSky(BlockPos.containing(Compat.cameraPos()));
		}

		public void spawn() {
			Star s = new Star();
			double az = Fx.RNG.nextDouble() * Math.PI * 2, el = Math.toRadians(rnd(22f, 70f));
			s.sx = Math.cos(el) * Math.cos(az);
			s.sy = Math.sin(el);
			s.sz = Math.cos(el) * Math.sin(az);
			// travel sideways and slightly down along the sky dome
			double dir = az + Math.PI / 2 * (Fx.RNG.nextBoolean() ? 1 : -1) + rnd(-0.5f, 0.5f);
			s.vx = Math.cos(dir);
			s.vy = -rnd(0.25f, 0.7f);
			s.vz = Math.sin(dir);
			s.life = rnd(0.6f, 1.3f);
			s.speed = rnd(0.35f, 0.7f);
			s.tail = rnd(0.1f, 0.2f) * f("length");
			if (stars.size() < 48) stars.add(s);
		}

		@Override
		public void frame(Draw d, float dt) {
			if (mc.level == null) return;
			boolean sky = skyVisible();
			if (sky && !mc.isPaused()) {
				timer -= dt;
				if (timer <= 0) {
					if (showerLeft > 0) {
						showerLeft--;
						timer = rnd(0.08f, 0.35f);
					} else {
						timer = 60f / Math.max(1f, f("frequency")) * rnd(0.5f, 1.5f);
						if (Fx.RNG.nextFloat() < f("showerChance") * 0.25f) showerLeft = 6 + Fx.RNG.nextInt(10);
					}
					spawn();
				}
			}
			if (stars.isEmpty()) return;
			if (d != null && sky) begin(d);
			Vec3 cam = Compat.cameraPos();
			int color = color("color");
			for (Iterator<Star> it = stars.iterator(); it.hasNext();) {
				Star s = it.next();
				if (!mc.isPaused()) s.age += dt;
				if (s.age >= s.life) {
					it.remove();
					continue;
				}
				if (d == null || !sky) continue;
				float k = s.age / s.life, alpha = Math.min(1f, Math.min(k * 6f, (1f - k) * 3f));
				double head = s.age * s.speed, tail = Math.max(0, head - s.tail);
				double hx = s.sx + s.vx * head, hy = s.sy + s.vy * head, hz = s.sz + s.vz * head;
				double tx = s.sx + s.vx * tail, ty = s.sy + s.vy * tail, tz = s.sz + s.vz * tail;
				double hl = 200 / Math.sqrt(hx * hx + hy * hy + hz * hz), tl = 200 / Math.sqrt(tx * tx + ty * ty + tz * tz);
				if (hy < 0.03) continue;
				if (!Fx.project(cam.x + hx * hl, cam.y + hy * hl, cam.z + hz * hl, a) || !Fx.project(cam.x + tx * tl, cam.y + ty * tl, cam.z + tz * tl, b)) continue;
				// tail in three pieces that get thinner and fainter
				for (int piece = 0; piece < 3; piece++) {
					float p0 = piece / 3f, p1 = (piece + 1) / 3f;
					float x0 = a[0] + (b[0] - a[0]) * p0, y0 = a[1] + (b[1] - a[1]) * p0, x1 = a[0] + (b[0] - a[0]) * p1, y1 = a[1] + (b[1] - a[1]) * p1;
					Fx.line(d, x0, y0, x1, y1, 3f - piece, Colors.alpha(color, alpha * (1f - p0 * 0.75f)));
				}
				Fx.line(d, a[0] - 2, a[1], a[0] + 2, a[1], 4f, Colors.alpha(0xFFFFFFFF, alpha));
			}
			if (d != null && sky) end(d);
		}
	}

	// ───────── Halo ─────────
	public static final class Halo extends Module {
		@Override
		public void frame(Draw d, float dt) {
			LocalPlayer p = mc.player;
			if (d == null || p == null || !thirdPerson() || p.isInvisible()) return;
			float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			Vec3 pos = p.getPosition(partial);
			double t = seconds();
			double y = pos.y + p.getBbHeight() + 0.12 + num("height") + (bool("bob") ? Math.sin(t * 2.2) * 0.03 : 0);
			double r = 0.3 * num("size");
			int c = color("color");
			begin(d);
			String style = str("style");
			circle(d, pos.x, y, pos.z, r, 28, 0.04f, c, true, 0);
			switch (style) {
				case "double" -> circle(d, pos.x, y + 0.1, pos.z, r * 0.62, 22, 0.03f, Colors.lerp(c, 0xFFFFFFFF, 0.5f), true, 0);
				case "spiked" -> {
					for (int k = 0; k < 10; k++) {
						double ang = t * 0.6 + k / 10.0 * Math.PI * 2;
						seg(d, pos.x + Math.cos(ang) * r, y, pos.z + Math.sin(ang) * r, pos.x + Math.cos(ang) * r * 1.45, y + 0.02, pos.z + Math.sin(ang) * r * 1.45, 0.03f, 1f, c, true);
					}
				}
				case "orbit" -> {
					for (int k = 0; k < 3; k++) {
						double ang = t * 2.4 + k / 3.0 * Math.PI * 2, q = ang + 0.35;
						seg(d, pos.x + Math.cos(ang) * r * 1.35, y, pos.z + Math.sin(ang) * r * 1.35, pos.x + Math.cos(q) * r * 1.35, y, pos.z + Math.sin(q) * r * 1.35, 0.05f, 1.5f, 0xFFFFFFFF,
								true);
					}
				}
				default -> {
				}
			}
			end(d);
		}
	}

	// ───────── China Hat ─────────
	public static final class ChinaHat extends Module {
		@Override
		public void frame(Draw d, float dt) {
			LocalPlayer p = mc.player;
			if (d == null || p == null || !thirdPerson() || p.isInvisible()) return;
			float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			Vec3 pos = p.getPosition(partial);
			float size = f("size");
			double rimY = pos.y + p.getBbHeight() + 0.04, apexY = rimY + 0.36 * size, r = 0.62 * size;
			double phase = seconds() * num("spin") * 0.8;
			int spokes = i("spokes");
			boolean chroma = bool("chroma");
			begin(d);
			for (int k = 0; k < spokes; k++) {
				double ang = phase + k / (double) spokes * Math.PI * 2;
				int c = chroma ? Colors.chroma(k / (float) spokes) : color("color");
				seg(d, pos.x, apexY, pos.z, pos.x + Math.cos(ang) * r, rimY, pos.z + Math.sin(ang) * r, 0.025f, 1f, Colors.alpha(c, 0.85f), false);
			}
			circle(d, pos.x, rimY, pos.z, r, 32, 0.04f, chroma ? Colors.chroma(0.5f) : color("color2"), true, phase);
			end(d);
		}
	}
}
