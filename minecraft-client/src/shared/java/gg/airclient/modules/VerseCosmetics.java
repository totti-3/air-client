package gg.airclient.modules;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.airclient.compat.Compat;
import gg.airclient.core.Module;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.gfx.Glow3D;
import gg.airclient.gfx.Ui;
import gg.airclient.track.Combat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cosmetics and HUD pieces from "Versefall" 1.4 (MIT licence, (c) VerseFall-Development; see
 * META-INF/licenses/versefall-MIT.txt), rebuilt for Minecraft 26.3: Headless & Bone Leg, Head Wear
 * (horns with fire, cone hat, crown, halo), Coin Pets, Comet, Target Marker, Area Titles, Item Feed
 * and Static Hands. The models (horns, crown, coins, bone) are Air Client's own geometry; none of the
 * meshes shipped with Versefall are used, and nothing is modelled after items of other games.
 */
public final class VerseCosmetics {
	private VerseCosmetics() {
	}

	private static final Minecraft mc = Minecraft.getInstance();
	private static HeadlessBone headless;
	private static HeadWear headWear;

	static float[] rgb(int argb) {
		return new float[] {(argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f};
	}

	static boolean self(HumanoidRenderState s) {
		return mc.player != null && s instanceof AvatarRenderState a && a.id == mc.player.getId();
	}

	static boolean otherPlayer(HumanoidRenderState s) {
		return s instanceof AvatarRenderState a && a.id != Integer.MIN_VALUE && (mc.player == null || a.id != mc.player.getId());
	}

	/** Brightness 0.2..1 from a packed light value, so the models are not lit up at night. */
	static float bright(int light) {
		int block = (light >> 4) & 15, sky = (light >> 20) & 15;
		return 0.22f + 0.78f * Math.max(block, sky) / 15f;
	}

	// ───────── a small mesh builder for models attached to body parts ─────────

	/** Quads in part space (one unit = one block, y points down, the back is +z). */
	static final class Mesh {
		float[] v = new float[7 * 512];
		int n;
		final float light;

		Mesh(float light) {
			this.light = light;
		}

		void vtx(double x, double y, double z, float[] c, float a, float shade) {
			if (n + 7 > v.length) v = java.util.Arrays.copyOf(v, v.length * 2);
			float k = shade * light;
			v[n] = (float) x;
			v[n + 1] = (float) y;
			v[n + 2] = (float) z;
			v[n + 3] = Math.min(1f, c[0] * k);
			v[n + 4] = Math.min(1f, c[1] * k);
			v[n + 5] = Math.min(1f, c[2] * k);
			v[n + 6] = Math.max(0f, Math.min(1f, a));
			n += 7;
		}

		/** Lambert-ish shade for a normal in part space: light from above and the front. */
		static float shade(double nx, double ny, double nz) {
			double l = Math.sqrt(nx * nx + ny * ny + nz * nz);
			if (l < 1e-9) return 1f;
			double d = (-ny * 0.8 - nz * 0.45 + nx * 0.2) / l;
			return (float) (0.62 + 0.38 * Math.max(-0.4, d));
		}

		void quad(double[] a, double[] b, double[] c, double[] d, float[] ca, float[] cb, float[] cc, float[] cd, float alpha) {
			// normal from the diagonals
			double ux = c[0] - a[0], uy = c[1] - a[1], uz = c[2] - a[2], wx = d[0] - b[0], wy = d[1] - b[1], wz = d[2] - b[2];
			float s = shade(uy * wz - uz * wy, uz * wx - ux * wz, ux * wy - uy * wx);
			vtx(a[0], a[1], a[2], ca, alpha, s);
			vtx(b[0], b[1], b[2], cb, alpha, s);
			vtx(c[0], c[1], c[2], cc, alpha, s);
			vtx(d[0], d[1], d[2], cd, alpha, s);
		}

		/** A glowing fan: bright centre, clear edge (for the additive pass). */
		void glowFan(double[] o, double[][] rim, float[] c, float alpha) {
			for (int i = 0; i < rim.length; i++) {
				double[] p = rim[i], q = rim[(i + 1) % rim.length];
				vtx(o[0], o[1], o[2], c, alpha, 1f);
				vtx(o[0], o[1], o[2], c, alpha, 1f);
				vtx(p[0], p[1], p[2], c, 0f, 1f);
				vtx(q[0], q[1], q[2], c, 0f, 1f);
			}
		}

		/** A tube along points with a radius and colour at each point. */
		void tube(double[][] pts, double[] radius, float[][] cols, int sides, float alpha) {
			int m = pts.length;
			double[][][] ring = new double[m][sides][];
			for (int i = 0; i < m; i++) {
				double[] t0 = pts[Math.max(0, i - 1)], t1 = pts[Math.min(m - 1, i + 1)];
				double tx = t1[0] - t0[0], ty = t1[1] - t0[1], tz = t1[2] - t0[2];
				double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
				tx /= tl;
				ty /= tl;
				tz /= tl;
				// any vector not parallel to the tangent
				double ax = Math.abs(ty) < 0.9 ? 0 : 1, ay = Math.abs(ty) < 0.9 ? 1 : 0, az = 0;
				double bx = ty * az - tz * ay, by = tz * ax - tx * az, bz = tx * ay - ty * ax;
				double bl = Math.sqrt(bx * bx + by * by + bz * bz);
				bx /= bl;
				by /= bl;
				bz /= bl;
				double cx = ty * bz - tz * by, cy = tz * bx - tx * bz, cz = tx * by - ty * bx;
				for (int s = 0; s < sides; s++) {
					double ang = s * Math.PI * 2 / sides, co = Math.cos(ang) * radius[i], si = Math.sin(ang) * radius[i];
					ring[i][s] = new double[] {pts[i][0] + bx * co + cx * si, pts[i][1] + by * co + cy * si, pts[i][2] + bz * co + cz * si};
				}
			}
			for (int i = 0; i < m - 1; i++) {
				for (int s = 0; s < sides; s++) {
					int s2 = (s + 1) % sides;
					quad(ring[i][s], ring[i + 1][s], ring[i + 1][s2], ring[i][s2], cols[i], cols[i + 1], cols[i + 1], cols[i], alpha);
				}
			}
		}

		/** An ellipsoid, for knobs and gems. */
		void ball(double cx, double cy, double cz, double rx, double ry, double rz, float[] top, float[] bottom, int lat, int lon, float alpha) {
			for (int i = 0; i < lat; i++) {
				double t0 = Math.PI * i / lat, t1 = Math.PI * (i + 1) / lat;
				float[] c0 = mix(top, bottom, i / (float) lat), c1 = mix(top, bottom, (i + 1) / (float) lat);
				for (int j = 0; j < lon; j++) {
					double p0 = Math.PI * 2 * j / lon, p1 = Math.PI * 2 * (j + 1) / lon;
					double[] a = sph(cx, cy, cz, rx, ry, rz, t0, p0), b = sph(cx, cy, cz, rx, ry, rz, t1, p0), c = sph(cx, cy, cz, rx, ry, rz, t1, p1),
							d = sph(cx, cy, cz, rx, ry, rz, t0, p1);
					quad(a, b, c, d, c0, c1, c1, c0, alpha);
				}
			}
		}

		private static double[] sph(double cx, double cy, double cz, double rx, double ry, double rz, double t, double p) {
			return new double[] {cx + Math.sin(t) * Math.cos(p) * rx, cy - Math.cos(t) * ry, cz + Math.sin(t) * Math.sin(p) * rz};
		}

		void submit(PoseStack pose, SubmitNodeCollector collector, RenderType type) {
			if (n < 28) return;
			float[] data = java.util.Arrays.copyOf(v, n - n % 28);
			collector.submitCustomGeometry(pose, type, (p, vc) -> {
				for (int i = 0; i < data.length; i += 7) vc.addVertex(p, data[i], data[i + 1], data[i + 2]).setColor(data[i + 3], data[i + 4], data[i + 5], data[i + 6]);
			});
		}
	}

	static float[] mix(float[] a, float[] b, float t) {
		return new float[] {a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
	}

	static float[] whiter(float[] a, float t) {
		return mix(a, new float[] {1f, 1f, 1f}, t);
	}

	// ───────── hooks for the 26.3 mixins ─────────

	/** Called after a humanoid model (body or armor) is posed: hides the head and the bone leg. */
	public static void afterPose(HumanoidModel<?> model, HumanoidRenderState state) {
		HeadlessBone m = headless;
		boolean body = model instanceof PlayerModel;
		boolean applies = m != null && m.enabled() && m.applies(state);
		if (!applies) {
			// the player model is shared by all players: undo our changes, but leave spectators (head only) alone
			if (body && state instanceof AvatarRenderState a && !a.isSpectator) {
				model.head.visible = true;
				model.rightLeg.visible = true;
				model.leftLeg.visible = true;
			}
			return;
		}
		// the hat layer and the pants are children of the head and legs, so they go with them
		if (m.bool("headless") && (body || m.bool("hideHelmets"))) model.head.visible = false;
		else if (body) model.head.visible = true;
		int legs = m.bool("bone") ? m.legs() : 0;
		if (body) {
			model.rightLeg.visible = (legs & 1) == 0;
			model.leftLeg.visible = (legs & 2) == 0;
		} else {
			// armor models choose their own visible parts per slot: only ever hide here, never show
			if ((legs & 1) != 0) model.rightLeg.visible = false;
			if ((legs & 2) != 0) model.leftLeg.visible = false;
		}
	}

	/** Called when a player's render state is extracted: takes skulls and pumpkins off a headless head. */
	public static void afterExtract(AvatarRenderState state) {
		HeadlessBone m = headless;
		if (m == null || !m.enabled() || !m.applies(state) || !m.bool("headless") || !m.bool("hideHelmets")) return;
		state.headItem.clear();
		state.headEquipment = ItemStack.EMPTY;
		state.wornHeadType = null;
		state.wornHeadProfile = null;
	}

	/** Called from a player layer after the model is posed: bone legs and head wear. */
	public static void submitLayer(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidRenderState state, HumanoidModel<?> model) {
		HeadlessBone m = headless;
		if (m != null && m.enabled() && m.bool("bone") && m.applies(state)) m.submit(pose, collector, light, model);
		HeadWear w = headWear;
		if (w != null && w.enabled() && w.applies(state)) w.submit(pose, collector, light, model);
	}

	// ───────── Headless & Bone Leg ─────────
	/** No head, and a leg swapped for a glowing bone spike. Only a look; hitboxes stay the same. */
	public static final class HeadlessBone extends Module {
		public int submitted;

		public HeadlessBone() {
			headless = this;
		}

		boolean applies(HumanoidRenderState s) {
			return self(s) ? bool("self") : bool("others") && otherPlayer(s);
		}

		int legs() {
			return switch (str("leg")) {
				case "left" -> 2;
				case "both" -> 3;
				default -> 1;
			};
		}

		void submit(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidModel<?> model) {
			int legs = legs();
			for (int side = 0; side < 2; side++) {
				if ((legs & (1 << side)) == 0) continue;
				pose.pushPose();
				(side == 0 ? model.rightLeg : model.leftLeg).translateAndRotate(pose);
				Mesh solid = new Mesh(bright(light)), glow = new Mesh(1f);
				bone(solid, glow, side == 0 ? -1 : 1);
				solid.submit(pose, collector, Glow3D.modelType());
				glow.submit(pose, collector, Glow3D.additiveType());
				pose.popPose();
				submitted++;
			}
		}

		/** The bone: a round hip knob, a tapering shaft with two ridges, a sharp glowing point. */
		private void bone(Mesh solid, Mesh glow, int side) {
			float len = f("length"), thick = f("thickness");
			float[] hip = rgb(color("hip")), tip = rgb(color("tip"));
			solid.ball(0, 0.07, 0, 0.13 * thick, 0.1, 0.13 * thick, whiter(hip, 0.15f), hip, 6, 12, 1f);
			int n = 14;
			double end = 0.12 + 0.5 * len;
			double[][] pts = new double[n][];
			double[] rad = new double[n];
			float[][] cols = new float[n][];
			for (int i = 0; i < n; i++) {
				double t = i / (double) (n - 1);
				// a slight bend backwards, the point leaning to the outside
				pts[i] = new double[] {side * 0.012 * t * t, 0.1 + (end - 0.1) * t, 0.035 * Math.sin(t * Math.PI) - 0.02 * t};
				double ridge = 0.012 * (Math.exp(-Math.pow((t - 0.32) / 0.04, 2)) + Math.exp(-Math.pow((t - 0.58) / 0.04, 2)));
				rad[i] = (0.075 * Math.pow(1 - t, 0.75) + 0.004 + ridge) * thick;
				cols[i] = mix(hip, tip, (float) Math.pow(t, 0.8));
			}
			solid.tube(pts, rad, cols, 10, 1f);
			float g = f("glow");
			if (g > 0.01f) {
				double[] p = pts[n - 1];
				for (int axis = 0; axis < 3; axis++) {
					double[][] rim = new double[10][];
					for (int i = 0; i < 10; i++) {
						double a = i * Math.PI * 2 / 10, r = 0.09 + 0.05 * g;
						double ca = Math.cos(a) * r, sa = Math.sin(a) * r;
						rim[i] = axis == 0 ? new double[] {p[0] + ca, p[1] + sa, p[2]} : axis == 1 ? new double[] {p[0], p[1] + ca, p[2] + sa} : new double[] {p[0] + ca, p[1], p[2] + sa};
					}
					glow.glowFan(p, rim, whiter(tip, 0.35f), g * 0.8f);
				}
			}
		}
	}

	// ───────── Head Wear ─────────
	/** Something on your head in third person: horns with fire between them, a cone hat, a crown or a halo. */
	public static final class HeadWear extends Module {
		public int submitted;

		public HeadWear() {
			headWear = this;
		}

		boolean applies(HumanoidRenderState s) {
			return self(s) ? bool("self") : bool("others") && otherPlayer(s);
		}

		void submit(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidModel<?> model) {
			pose.pushPose();
			model.head.translateAndRotate(pose);
			Mesh solid = new Mesh(bright(light)), glow = new Mesh(1f);
			float size = f("size");
			double t = System.currentTimeMillis() / 1000.0;
			int c1 = color("color1"), c2 = color("color2");
			if (bool("theme")) {
				c1 = Colors.ACCENT;
				c2 = Colors.lerp(Colors.ACCENT, 0xFFFFFFFF, 0.5f);
			}
			switch (str("style")) {
				case "cone" -> cone(solid, glow, size, rgb(c1), rgb(c2));
				case "crown" -> crown(solid, glow, size, t);
				case "halo" -> halo(solid, glow, size, t, rgb(c1));
				default -> horns(solid, glow, size, t, rgb(c1), rgb(color("fire")), rgb(color("fireCore")));
			}
			solid.submit(pose, collector, Glow3D.modelType());
			glow.submit(pose, collector, Glow3D.additiveType());
			pose.popPose();
			submitted++;
		}

		private void horns(Mesh solid, Mesh glow, float size, double time, float[] horn, float[] fire, float[] core) {
			for (int side = -1; side <= 1; side += 2) {
				int n = 12;
				double[][] pts = new double[n][];
				double[] rad = new double[n];
				float[][] cols = new float[n][];
				for (int i = 0; i < n; i++) {
					double t = i / (double) (n - 1);
					// out from the temples, then sweeping up and slightly back, tips turning inwards
					double out = 0.2 + 0.2 * Math.sin(t * Math.PI * 0.6) - 0.06 * t * t;
					pts[i] = new double[] {side * out * size, (-0.42 - 0.36 * t) * size, (0.02 + 0.12 * t * t) * size};
					rad[i] = (0.07 * Math.pow(1 - t, 0.9) + 0.006) * size;
					cols[i] = mix(horn, fire, (float) Math.pow(t, 2.2));
				}
				solid.tube(pts, rad, cols, 9, 1f);
				double[] tip = pts[n - 1];
				double[][] rim = new double[8][];
				for (int i = 0; i < 8; i++) {
					double a = i * Math.PI / 4;
					rim[i] = new double[] {tip[0] + Math.cos(a) * 0.06 * size, tip[1] + Math.sin(a) * 0.06 * size, tip[2]};
				}
				glow.glowFan(tip, rim, whiter(core, 0.2f), 0.9f);
			}
			if (bool("fireOn")) fire(glow, size * f("fireSize"), time * f("fireHeat"), fire, core);
		}

		/** Flickering flame tongues on top of the head, each a pair of crossed glowing leaves. */
		private static void fire(Mesh glow, float size, double time, float[] fire, float[] core) {
			int tongues = 7;
			for (int i = 0; i < tongues; i++) {
				double f = i / (double) (tongues - 1) - 0.5;
				double seed = i * 1.7;
				double h = (0.22 + 0.16 * (1 - Math.abs(f) * 1.6)) * (0.75 + 0.25 * Math.sin(time * 9 + seed) + 0.12 * Math.sin(time * 17 + seed * 2)) * size;
				double w = 0.07 * size;
				double bx = f * 0.34 * size, by = -0.52 * size, bz = 0.02 * size;
				double sway = Math.sin(time * 6 + seed) * 0.03 * size;
				for (int plane = 0; plane < 2; plane++) {
					double ox = plane == 0 ? w : 0, oz = plane == 0 ? 0 : w;
					double[] base = {bx, by, bz}, l = {bx - ox, by - h * 0.32, bz - oz}, r = {bx + ox, by - h * 0.32, bz + oz},
							top = {bx + sway, by - h, bz};
					leaf(glow, base, l, top, r, fire, 0.55f);
					double k = 0.5;
					double[] l2 = {bx - ox * k, by - h * 0.25, bz - oz * k}, r2 = {bx + ox * k, by - h * 0.25, bz + oz * k}, top2 = {bx + sway * 0.6, by - h * 0.62, bz};
					leaf(glow, base, l2, top2, r2, core, 0.75f);
				}
			}
		}

		private static void leaf(Mesh m, double[] base, double[] l, double[] top, double[] r, float[] c, float a) {
			double[] mid = {(base[0] + top[0]) / 2, (base[1] + top[1]) / 2 + (base[1] - top[1]) * 0.15, (base[2] + top[2]) / 2};
			double[][] rim = {base, l, top, r};
			for (int i = 0; i < 4; i++) {
				double[] p = rim[i], q = rim[(i + 1) % 4];
				m.vtx(mid[0], mid[1], mid[2], c, a, 1f);
				m.vtx(mid[0], mid[1], mid[2], c, a, 1f);
				m.vtx(p[0], p[1], p[2], c, i == 0 ? a * 0.6f : 0f, 1f);
				m.vtx(q[0], q[1], q[2], c, (i + 1) % 4 == 0 ? a * 0.6f : 0f, 1f);
			}
		}

		private void cone(Mesh solid, Mesh glow, float size, float[] top, float[] rim) {
			float alpha = f("opacity");
			double r = f("radius") * size, h = f("height") * size, y0 = -0.5 - f("offset");
			int n = 32;
			double[] apex = {0, y0 - h, 0};
			for (int i = 0; i < n; i++) {
				double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
				double[] p0 = {Math.cos(a0) * r, y0, Math.sin(a0) * r}, p1 = {Math.cos(a1) * r, y0, Math.sin(a1) * r};
				solid.quad(apex, apex, p1, p0, top, top, rim, rim, alpha);
			}
			if (bool("outline")) {
				for (int i = 0; i < n; i++) {
					double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
					double r2 = r + 0.012;
					glow.quad(new double[] {Math.cos(a0) * r, y0, Math.sin(a0) * r}, new double[] {Math.cos(a0) * r2, y0 + 0.004, Math.sin(a0) * r2},
							new double[] {Math.cos(a1) * r2, y0 + 0.004, Math.sin(a1) * r2}, new double[] {Math.cos(a1) * r, y0, Math.sin(a1) * r}, whiter(rim, 0.5f),
							whiter(rim, 0.5f), whiter(rim, 0.5f), whiter(rim, 0.5f), 0.8f);
				}
			}
		}

		private void crown(Mesh solid, Mesh glow, float size, double time) {
			float alpha = f("opacity");
			float[] gold = {1f, 0.78f, 0.25f}, deep = {0.72f, 0.45f, 0.08f};
			int n = 16;
			double r = 0.3 * size, y0 = -0.47, y1 = y0 - 0.13 * size;
			for (int i = 0; i < n; i++) {
				double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
				double[] b0 = {Math.cos(a0) * r, y0, Math.sin(a0) * r}, b1 = {Math.cos(a1) * r, y0, Math.sin(a1) * r};
				double[] t0 = {Math.cos(a0) * r * 1.04, y1, Math.sin(a0) * r * 1.04}, t1 = {Math.cos(a1) * r * 1.04, y1, Math.sin(a1) * r * 1.04};
				solid.quad(b0, t0, t1, b1, deep, gold, gold, deep, alpha);
				// a point on every other segment
				if (i % 2 == 0) {
					double am = (a0 + a1) / 2;
					double[] peak = {Math.cos(am) * r * 1.08, y1 - 0.13 * size, Math.sin(am) * r * 1.08};
					solid.quad(t0, peak, peak, t1, gold, whiter(gold, 0.3f), whiter(gold, 0.3f), gold, alpha);
					float[] gem = (i / 2) % 2 == 0 ? new float[] {0.9f, 0.12f, 0.25f} : new float[] {0.2f, 0.45f, 1f};
					solid.ball(peak[0], peak[1] - 0.02 * size, peak[2], 0.025 * size, 0.03 * size, 0.025 * size, whiter(gem, 0.4f), gem, 4, 6, alpha);
					double[][] rim = new double[8][];
					for (int k = 0; k < 8; k++) {
						double a = k * Math.PI / 4;
						rim[k] = new double[] {peak[0] + Math.cos(a) * 0.05 * size, peak[1] - 0.02 * size + Math.sin(a) * 0.05 * size, peak[2]};
					}
					glow.glowFan(new double[] {peak[0], peak[1] - 0.02 * size, peak[2]}, rim, gem, 0.35f + 0.25f * (float) Math.sin(time * 3 + i));
				}
			}
		}

		private void halo(Mesh solid, Mesh glow, float size, double time, float[] c) {
			float alpha = f("opacity");
			double y = -0.72 - 0.03 * Math.sin(time * 2.2), r = 0.27 * size;
			int n = 32;
			double[][] pts = new double[n + 1][];
			double[] rad = new double[n + 1];
			float[][] cols = new float[n + 1][];
			for (int i = 0; i <= n; i++) {
				double a = i * Math.PI * 2 / n;
				pts[i] = new double[] {Math.cos(a) * r, y, Math.sin(a) * r};
				rad[i] = 0.022 * size;
				cols[i] = whiter(c, 0.35f);
			}
			solid.tube(pts, rad, cols, 6, alpha);
			// a soft glow band around the ring
			for (int i = 0; i < n; i++) {
				double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
				for (int s = -1; s <= 1; s += 2) {
					double ri = r, ro = r + s * 0.09 * size;
					glow.vtx(Math.cos(a0) * ri, y, Math.sin(a0) * ri, c, 0.55f * alpha, 1f);
					glow.vtx(Math.cos(a0) * ro, y, Math.sin(a0) * ro, c, 0f, 1f);
					glow.vtx(Math.cos(a1) * ro, y, Math.sin(a1) * ro, c, 0f, 1f);
					glow.vtx(Math.cos(a1) * ri, y, Math.sin(a1) * ri, c, 0.55f * alpha, 1f);
				}
			}
		}
	}

	// ───────── world pass (Glow3D) ─────────

	/** Called once per frame from the world render with the camera-relative pose. */
	public static void worldPass(PoseStack pose, SubmitNodeCollector collector, float partial) {
		if (mc.player == null || mc.level == null) return;
		Vec3 cam = Compat.cameraPos();
		Glow3D.begin(cam.x, cam.y, cam.z);
		gg.airclient.AirClient.modules().get(CoinPets.class).render(partial);
		gg.airclient.AirClient.modules().get(Comet.class).render(partial);
		gg.airclient.AirClient.modules().get(TargetMarker.class).render(partial);
		gg.airclient.AirClient.modules().get(VerseKills.KillEffectsPlus.class).render3d();
		Glow3D.flush(pose, collector);
	}

	static int choice(Module m, String key, float phase) {
		return switch (m.str(key)) {
			case "song" -> VerseVisuals.songColor(true);
			case "white" -> 0xFFFFFFFF;
			case "custom" -> m.color("color");
			case "rainbow" -> java.awt.Color.HSBtoRGB(phase + (System.currentTimeMillis() % 6000L) / 6000f, 0.62f, 1f) | 0xFF000000;
			default -> Colors.ACCENT;
		};
	}

	static float[] vivid(int argb, float amount) {
		float[] c = rgb(argb);
		float l = c[0] * 0.3f + c[1] * 0.59f + c[2] * 0.11f;
		for (int i = 0; i < 3; i++) c[i] = Math.max(0f, Math.min(1f, l + (c[i] - l) * amount));
		return c;
	}

	static boolean thirdPersonOr(Module m) {
		return !mc.options.getCameraType().isFirstPerson() || m.bool("firstPerson");
	}

	// ───────── Coin Pets ─────────
	/** Spinning coins circle you, each with a sparkle trail. Plain coins with a star, no real currency logos. */
	public static final class CoinPets extends Module {
		private final Map<Integer, ArrayDeque<double[]>> trails = new HashMap<>();
		public int drawn;

		void render(float partial) {
			if (!enabled() || !thirdPersonOr(this)) {
				trails.clear();
				return;
			}
			Vec3 pos = mc.player.getPosition(partial);
			double h = mc.player.getBbHeight(), t = System.currentTimeMillis() / 1000.0;
			int count = i("count");
			float size = f("size") * 0.22f;
			double radius = f("radius"), speed = f("speed");
			long now = System.currentTimeMillis();
			for (int i = 0; i < count; i++) {
				double ang = t * speed * 1.1 + i * Math.PI * 2 / count;
				double y = pos.y + h * 0.55 + Math.sin(t * 2.2 + i * 1.3) * 0.12;
				double x = pos.x + Math.cos(ang) * radius, z = pos.z + Math.sin(ang) * radius;
				float[][] pal = palette(i);
				coin(x, y, z, size, t * 2.4 + i, pal[0], pal[1]);
				if (bool("sparkles")) {
					ArrayDeque<double[]> tr = trails.computeIfAbsent(i, k -> new ArrayDeque<>());
					double[] last = tr.peekLast();
					if (last == null || now - (long) last[3] >= 30) tr.addLast(new double[] {x, y, z, now});
					while (!tr.isEmpty() && now - (long) tr.peekFirst()[3] > 700) tr.removeFirst();
					int k = 0;
					for (double[] p : tr) {
						float life = 1f - (now - (long) p[3]) / 700f;
						if (k++ % 2 == 0) Glow3D.star(p[0], p[1] - (1 - life) * 0.2, p[2], 0.06 * life + 0.02, p[3] * 0.01, Glow3D.whiter(pal[0], 0.4f), life * 0.8f);
					}
				}
			}
			trails.keySet().removeIf(k -> k >= count);
			drawn++;
		}

		private float[][] palette(int i) {
			String s = str("style");
			if (s.equals("mixed")) s = switch (i % 3) {
				case 0 -> "gold";
				case 1 -> "silver";
				default -> "rose";
			};
			return switch (s) {
				case "silver" -> new float[][] {{0.86f, 0.89f, 0.95f}, {0.5f, 0.55f, 0.63f}};
				case "rose" -> new float[][] {{1f, 0.72f, 0.66f}, {0.7f, 0.38f, 0.36f}};
				case "theme" -> new float[][] {vivid(Colors.ACCENT, 1.3f), Glow3D.mix(vivid(Colors.ACCENT, 1.3f), new float[] {0.1f, 0.1f, 0.15f}, 0.45f)};
				default -> new float[][] {{1f, 0.82f, 0.3f}, {0.72f, 0.46f, 0.1f}};
			};
		}

		/** One coin: two faces with a raised star, a ribbed rim, turning around the up axis. */
		private static void coin(double x, double y, double z, double r, double spin, float[] face, float[] edge) {
			double nx = Math.cos(spin), nz = Math.sin(spin), tx = -nz, tz = nx, th = r * 0.16;
			Glow3D.solidPass(true);
			int n = 20;
			for (int side = -1; side <= 1; side += 2) {
				double ox = x + nx * th * side, oz = z + nz * th * side;
				double[] o = {ox, y, oz};
				for (int i = 0; i < n; i++) {
					double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
					double[] p0 = {ox + tx * Math.cos(a0) * r, y + Math.sin(a0) * r, oz + tz * Math.cos(a0) * r};
					double[] p1 = {ox + tx * Math.cos(a1) * r, y + Math.sin(a1) * r, oz + tz * Math.cos(a1) * r};
					Glow3D.card(o, o, p0, p1, face, edge, 1f);
				}
				// the star on the face, slightly in front
				double sx = ox + nx * 0.004 * side, sz = oz + nz * 0.004 * side;
				double[] so = {sx, y, sz};
				for (int k = 0; k < 10; k++) {
					double a0 = Math.PI / 2 + k * Math.PI / 5, a1 = Math.PI / 2 + (k + 1) * Math.PI / 5;
					double r0 = (k % 2 == 0 ? 0.62 : 0.26) * r, r1 = (k % 2 == 0 ? 0.26 : 0.62) * r;
					double[] p0 = {sx + tx * Math.cos(a0) * r0, y + Math.sin(a0) * r0, sz + tz * Math.cos(a0) * r0};
					double[] p1 = {sx + tx * Math.cos(a1) * r1, y + Math.sin(a1) * r1, sz + tz * Math.cos(a1) * r1};
					Glow3D.face(so, so, p0, p1, Glow3D.whiter(face, 0.45f), 1f);
				}
			}
			for (int i = 0; i < n; i++) {
				double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
				double c0 = Math.cos(a0) * r, s0 = Math.sin(a0) * r, c1 = Math.cos(a1) * r, s1 = Math.sin(a1) * r;
				double[] f0 = {x + tx * c0 + nx * th, y + s0, z + tz * c0 + nz * th}, f1 = {x + tx * c1 + nx * th, y + s1, z + tz * c1 + nz * th};
				double[] b0 = {x + tx * c0 - nx * th, y + s0, z + tz * c0 - nz * th}, b1 = {x + tx * c1 - nx * th, y + s1, z + tz * c1 - nz * th};
				Glow3D.face(f0, b0, b1, f1, i % 2 == 0 ? edge : Glow3D.mix(edge, face, 0.4f), 1f);
			}
			Glow3D.solidPass(false);
			Glow3D.glow(x, y, z, r * 2.2, face, 0.18f);
		}
	}

	// ───────── Comet ─────────
	/** A glowing comet circles above your head and leaves a trail. (Same motion as in Versefall.) */
	public static final class Comet extends Module {
		private final ArrayDeque<double[]> trail = new ArrayDeque<>();
		public int drawn;

		void render(float partial) {
			if (!enabled() || !thirdPersonOr(this)) {
				trail.clear();
				return;
			}
			long now = System.currentTimeMillis();
			double t = now / 1000.0;
			float k = f("size");
			Vec3 pos = mc.player.getPosition(partial);
			double h = mc.player.getBbHeight(), ang = t * Math.PI * 2 / 3 * f("speed"), radius = 0.9 * k;
			double[] head = {pos.x + Math.cos(ang) * radius, pos.y + h + 0.55 * k + Math.sin(ang * 2) * 0.1 * k, pos.z + Math.sin(ang) * radius};
			double[] last = trail.peekLast();
			if (last == null || now - (long) last[3] >= 8) trail.addLast(new double[] {head[0], head[1], head[2], now});
			while (!trail.isEmpty() && now - (long) trail.peekFirst()[3] > 1100) trail.removeFirst();
			float[] c = vivid(choice(this, "colors", 0f), 1.5f);
			int n = trail.size() + 1;
			if (n >= 3) {
				double[][] pts = new double[n][];
				double[] wd = new double[n], wide = new double[n];
				float[][] cs = new float[n][];
				float[] al = new float[n], faint = new float[n];
				int i = 0;
				for (double[] p : trail) pts[i++] = p;
				pts[n - 1] = head;
				for (int j = 0; j < n; j++) {
					float life = j == n - 1 ? 1f : 1f - (now - (long) pts[j][3]) / 1100f;
					wd[j] = (0.006 + 0.055 * life * life) * k;
					wide[j] = wd[j] * 3.6;
					cs[j] = Glow3D.whiter(c, life * life * 0.6f);
					al[j] = life * 0.95f;
					faint[j] = al[j] * 0.25f;
				}
				Glow3D.ribbon(pts, wide, cs, faint);
				Glow3D.ribbon(pts, wd, cs, al);
				for (int j = 2; j < n - 1; j += 5) {
					float life = 1f - (now - (long) pts[j][3]) / 1100f;
					double drop = (1 - life) * 0.35, side = Math.sin(pts[j][3] * 0.37) * 0.12 * (1 - life);
					Glow3D.light(pts[j][0] + side, pts[j][1] - drop, pts[j][2] - side, 0.012 * k, 0.07 * k, c, life * 0.8f);
				}
			}
			Glow3D.light(head[0], head[1], head[2], 0.055 * k, 0.5 * k, c, 1f);
			drawn++;
		}
	}

	// ───────── Target Marker ─────────
	/** Marks the one you last hit while you can see them: souls circling, a ring sliding up, or arcs at the feet. */
	public static final class TargetMarker extends Module implements Combat.Listener {
		private int targetId = -1;
		private long hitAt, lastFrame;
		private float fade;
		public int drawn;

		@Override
		public void onHit(Combat.Hit hit) {
			if (hit.target == null) return;
			if (hit.target.getId() != targetId) fade = 0f;
			targetId = hit.target.getId();
			hitAt = System.currentTimeMillis();
		}

		/** Self-test: mark an entity as if it had just been hit. */
		public void debugTarget(Entity e) {
			targetId = e.getId();
			hitAt = System.currentTimeMillis();
			fade = 1f;
		}

		void render(float partial) {
			long now = System.currentTimeMillis();
			float dt = lastFrame == 0 ? 0.016f : Math.min(0.1f, (now - lastFrame) / 1000f);
			lastFrame = now;
			if (!enabled() || targetId < 0) {
				fade = 0f;
				return;
			}
			Entity e = mc.level.getEntity(targetId);
			boolean show = e instanceof LivingEntity le && le.isAlive() && !le.isInvisible() && now - hitAt < 4000 && le.distanceToSqr(mc.player) < 1600;
			// only what you can already see: nothing through walls
			if (show && !mc.player.hasLineOfSight(e)) {
				fade = 0f;
				return;
			}
			fade = Math.max(0f, Math.min(1f, fade + (show ? dt * 5f : -dt * 3f)));
			if (fade <= 0.01f || e == null) {
				if (!show && now - hitAt > 5000) targetId = -1;
				return;
			}
			Vec3 pos = e.getPosition(partial);
			double h = e.getBbHeight(), w = e.getBbWidth(), t = now / 1000.0 * f("speed");
			float k = f("size");
			switch (str("style")) {
				case "ring" -> ring(pos.x, pos.y, pos.z, h, w, t, k);
				case "halo" -> halo(pos.x, pos.y, pos.z, h, w, t, k);
				default -> souls(pos.x, pos.y, pos.z, h, w, t, k);
			}
			drawn++;
		}

		private float[] col(float phase) {
			return vivid(choice(this, "colors", phase), 1.6f);
		}

		private void souls(double x, double y, double z, double h, double w, double t, float k) {
			double radius = (w * 0.5 + 0.45) * k;
			for (int i = 0; i < 3; i++) {
				int n = 18;
				double[][] pts = new double[n][];
				double[] wd = new double[n], wide = new double[n];
				float[][] cs = new float[n][];
				float[] al = new float[n], faint = new float[n];
				float[] ci = col(i / 3f);
				for (int s = 0; s < n; s++) {
					double q = s / (double) (n - 1);
					pts[s] = soul(x, y, z, h, radius, t - (1 - q) * 0.6, i);
					wd[s] = (0.01 + 0.065 * q * q) * k;
					wide[s] = wd[s] * 3.5;
					cs[s] = Glow3D.whiter(ci, (float) (q * q * 0.5));
					al[s] = (float) q * 0.95f * fade;
					faint[s] = al[s] * 0.25f;
				}
				Glow3D.ribbon(pts, wide, cs, faint);
				Glow3D.ribbon(pts, wd, cs, al);
				double[] hd = pts[n - 1];
				Glow3D.light(hd[0], hd[1], hd[2], 0.06 * k, 0.42 * k, ci, fade);
			}
		}

		private static double[] soul(double x, double y, double z, double h, double radius, double t, int i) {
			double a = t * Math.PI * 2 / 1.5 + i * Math.PI * 2 / 3;
			double up = y + h * (0.5 + 0.42 * Math.sin(t * 1.9 + i * 2.1));
			double r = radius * (0.85 + 0.15 * Math.sin(t * 3 + i));
			return new double[] {x + Math.cos(a) * r, up, z + Math.sin(a) * r};
		}

		private void ring(double x, double y, double z, double h, double w, double t, float k) {
			double radius = (w * 0.5 + 0.3) * k;
			double p = (Math.sin(t * 2.2) + 1) / 2, eased = p * p * (3 - 2 * p);
			double ry = y + 0.05 + eased * (h - 0.1), dir = Math.cos(t * 2.2) >= 0 ? -1 : 1;
			for (int echo = 3; echo >= 1; echo--) Glow3D.flatRing(x, ry + dir * echo * 0.08, z, radius, 0.03 * k, col(0f), fade * 0.16f * (4 - echo));
			Glow3D.flatRing(x, ry, z, radius, 0.085 * k, col(0f), fade);
			Glow3D.flatRing(x, ry, z, radius, 0.3 * k, col(0f), fade * 0.18f);
			for (int i = 0; i < 4; i++) {
				double a = t * 3 + i * Math.PI / 2;
				Glow3D.star(x + Math.cos(a) * radius, ry, z + Math.sin(a) * radius, 0.11 * k, t * 2, col(i / 4f), fade);
			}
		}

		private void halo(double x, double y, double z, double h, double w, double t, float k) {
			double radius = (w * 0.5 + 0.55) * k;
			float[] c0 = col(0f);
			Glow3D.pool(x, y + 0.02, z, radius * 1.1, c0, 0.32f * fade);
			for (int arc = 0; arc < 3; arc++) {
				double start = t * 2.4 + arc * Math.PI * 2 / 3;
				Glow3D.flatArc(x, y + 0.03, z, radius, start, start + Math.PI / 2, 0.1 * k, col(arc / 3f), fade);
			}
			Glow3D.flatRing(x, y + 0.03, z, radius * 0.62, 0.025 * k, c0, fade * (0.45f + 0.35f * (float) Math.sin(t * 5)));
			double my = y + h + 0.5 + Math.sin(t * 3) * 0.08, spin = Math.abs(Math.cos(t * 2.5));
			Glow3D.glow(x, my, z, 0.45 * k, c0, 0.25f * fade);
			Glow3D.shard(x, my, z, new double[] {0, -1, 0}, 0.42 * k, 0.24 * k * Math.max(0.2, spin), c0, 0.95f * fade);
		}
	}

	// ───────── Area Titles ─────────
	/** Walking into a new biome fades its name in near the top of the screen. */
	public static final class AreaTitles extends Module {
		private String current = "", pending = "", title = "";
		private int pendingTicks;
		private Object lastWorld;
		private long shownAt;
		public int shown;

		@Override
		public void tick() {
			if (mc.player == null || mc.level == null) {
				lastWorld = null;
				return;
			}
			String id = mc.level.getBiome(mc.player.blockPosition()).unwrapKey().map(k -> k.identifier().toString()).orElse("");
			if (mc.level != lastWorld) {
				lastWorld = mc.level;
				current = id;
				pending = "";
			} else if (id.equals(current)) {
				pending = "";
			} else if (!id.equals(pending)) {
				pending = id;
				pendingTicks = 0;
			} else if (++pendingTicks >= 30) {
				current = id;
				pending = "";
				show(name(id));
			}
		}

		public void show(String name) {
			title = name;
			shownAt = System.currentTimeMillis();
			shown++;
		}

		static String name(String id) {
			int colon = id.indexOf(':');
			String key = "biome." + (colon < 0 ? "minecraft." + id : id.substring(0, colon) + "." + id.substring(colon + 1));
			String translated = Component.translatable(key).getString();
			if (!translated.equals(key)) return translated;
			StringBuilder sb = new StringBuilder();
			for (String word : (colon < 0 ? id : id.substring(colon + 1)).replace('/', '_').split("_")) {
				if (!word.isEmpty()) sb.append(sb.length() == 0 ? "" : " ").append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
			}
			return sb.toString();
		}

		@Override
		public void frame(Draw d, float dt) {
			float age = System.currentTimeMillis() - shownAt;
			if (d == null || shownAt == 0 || age > 3400f || title.isEmpty() || mc.player == null || Compat.hudHidden()) return;
			float a = Math.min(VerseVisuals.ease(age / 500f), 1f - VerseVisuals.ease((age - 2700f) / 700f));
			if (a <= 0.01f) return;
			float k = f("size");
			float size = 13f * k;
			String font = "airclient:lyrics_montserrat_bold";
			float tw = VerseVisuals.width(d, font, title, size);
			float cx = d.width() / 2f, cy = d.height() * 0.2f + (1f - VerseVisuals.ease(age / 700f)) * 4f;
			VerseVisuals.text(d, font, title, cx - tw / 2f, cy - size * 0.5f, size, Colors.alpha(0xFFFFFFFF, a));
			float line = 46f * k * VerseVisuals.ease((age - 150f) / 900f), gap = 10f * k;
			if (line > 0.5f) {
				int ly = Math.round(cy + 0.25f);
				d.fill(Math.round(cx - tw / 2f - gap - line), ly, Math.round(cx - tw / 2f - gap), ly + 1, Colors.alpha(0xFFFFFFFF, a * 0.55f));
				d.fill(Math.round(cx + tw / 2f + gap), ly, Math.round(cx + tw / 2f + gap + line), ly + 1, Colors.alpha(0xFFFFFFFF, a * 0.55f));
			}
		}
	}

	// ───────── Item Feed ─────────
	/** A pill slides in on the right when items land in your inventory (or leave it): the item, how many and its name. */
	public static final class ItemFeed extends Module {
		private static final class Entry {
			final Item item;
			final ItemStack icon;
			final String name;
			final boolean lost;
			int count;
			long at, bumped;

			Entry(Item item, ItemStack icon, String name, boolean lost, int count, long at) {
				this.item = item;
				this.icon = icon;
				this.name = name;
				this.lost = lost;
				this.count = count;
				this.at = at;
				this.bumped = at;
			}
		}
		private final List<Entry> entries = new ArrayList<>();
		private Map<Item, Integer> last = new HashMap<>();
		private Map<Item, ItemStack> lastSamples = new HashMap<>();
		private Object lastWorld, lastPlayer;
		private long joinedAt;
		public int shown;

		private long life() {
			return Math.round(f("time") * 1000f);
		}

		@Override
		public void tick() {
			long now = System.currentTimeMillis();
			if (mc.player == null || mc.level == null) {
				last.clear();
				lastSamples.clear();
				lastWorld = null;
				return;
			}
			if (mc.level != lastWorld || mc.player != lastPlayer) {
				lastWorld = mc.level;
				lastPlayer = mc.player;
				joinedAt = now;
			}
			Map<Item, Integer> counts = new HashMap<>();
			Map<Item, ItemStack> samples = new HashMap<>();
			Inventory inv = mc.player.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) count(counts, samples, inv.getItem(i));
			count(counts, samples, mc.player.containerMenu.getCarried());
			if (now - joinedAt > 1500) {
				for (Map.Entry<Item, Integer> e : counts.entrySet()) {
					int gained = e.getValue() - last.getOrDefault(e.getKey(), 0);
					if (gained > 0) {
						ItemStack s = samples.get(e.getKey());
						add(e.getKey(), s.copy(), s.getHoverName().getString(), false, gained, now);
					}
				}
				boolean wiped = counts.isEmpty() && last.size() > 2;
				if (bool("removed") && !wiped) {
					for (Map.Entry<Item, Integer> e : last.entrySet()) {
						int lost = e.getValue() - counts.getOrDefault(e.getKey(), 0);
						ItemStack s = samples.containsKey(e.getKey()) ? samples.get(e.getKey()) : lastSamples.get(e.getKey());
						if (lost > 0 && s != null) add(e.getKey(), s.copy(), s.getHoverName().getString(), true, lost, now);
					}
				}
			}
			last = counts;
			lastSamples = samples;
			entries.removeIf(en -> now - en.at > life() + 400);
		}

		private static void count(Map<Item, Integer> counts, Map<Item, ItemStack> samples, ItemStack s) {
			if (s == null || s.isEmpty()) return;
			counts.merge(s.getItem(), s.getCount(), Integer::sum);
			samples.putIfAbsent(s.getItem(), s.copy());
		}

		private void add(Item item, ItemStack icon, String name, boolean lost, int amount, long now) {
			for (Entry e : entries) {
				if (e.item == item && e.lost == lost && now - e.at < life()) {
					e.count += amount;
					e.at = now;
					e.bumped = now;
					return;
				}
			}
			entries.add(0, new Entry(item, icon, name, lost, amount, now));
			shown++;
			while (entries.size() > Math.max(1, i("max"))) entries.remove(entries.size() - 1);
		}

		@Override
		public void frame(Draw d, float dt) {
			if (d == null || entries.isEmpty() || mc.player == null || Compat.hudHidden()) return;
			long now = System.currentTimeMillis();
			float y = d.height() * 0.72f;
			String semi = "airclient:lyrics_montserrat_bold", med = "airclient:lyrics_montserrat";
			for (Entry e : entries) {
				float age = now - e.at;
				float in = VerseVisuals.ease(age / 220f), out = 1f - VerseVisuals.ease((age - life()) / 400f);
				float a = Math.min(VerseVisuals.ease(age / 160f), out);
				if (a <= 0.01f) {
					y -= 20f * a;
					continue;
				}
				float pop = 1f + 0.18f * (1f - VerseVisuals.ease((now - e.bumped) / 200f));
				String plus = (e.lost ? "-" : "+") + e.count;
				float plusW = VerseVisuals.width(d, semi, plus, 6.6f);
				String name = VerseVisuals.fit(d, med, e.name, 6.2f, 110f);
				float w = 23f + plusW + 4f + VerseVisuals.width(d, med, name, 6.2f) + 8f;
				float x = d.width() - 6f - w + (1f - in) * 24f, top = y - 17f, cy = top + 8.5f;
				Ui.round(d, Math.round(x), Math.round(top), Math.round(w), 17, 8, Colors.alpha(0xE60A0C12, a));
				Ui.roundOutline(d, Math.round(x), Math.round(top), Math.round(w), 17, 8, Colors.alpha(0x30FFFFFF, a));
				d.push();
				d.translate(x + 6f, cy - 6f);
				d.scale(0.75f, 0.75f);
				d.item(e.icon, 0, 0);
				d.pop();
				float tx = x + 23f;
				VerseVisuals.text(d, semi, plus, tx, cy - 6.6f * pop * 0.5f, 6.6f * pop, Colors.alpha(e.lost ? 0xFFFF8A8A : 0xFFFFFFFF, a));
				VerseVisuals.text(d, med, name, tx + plusW + 4f, cy - 3.1f, 6.2f, Colors.alpha(0xFF969AA3, a));
				y -= 20f * Math.min(1f, a * 1.5f);
			}
		}
	}

	// ───────── Static Hands ─────────
	/** Your hands and held item stay still when you look around instead of swaying behind the mouse. */
	public static final class StaticHands extends Module {
		public int frames;

		/** Called before the hand is drawn. */
		public void apply() {
			if (!enabled() || mc.player == null) return;
			float yaw = mc.player.getYRot(), pitch = mc.player.getXRot();
			mc.player.yBob = yaw;
			mc.player.yBobO = yaw;
			mc.player.xBob = pitch;
			mc.player.xBobO = pitch;
			frames++;
		}
	}
}
