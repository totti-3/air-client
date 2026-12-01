package gg.airclient.modules;

import gg.airclient.compat.Compat;
import gg.airclient.core.Module;
import gg.airclient.core.TextHud;
import gg.airclient.fx.Fx;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.track.Combat;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Hitboxes in the Air Client look, and Toggle Sprint. */
public final class Hitboxes {
	private Hitboxes() {
	}

	/**
	 * Draws the hitbox of entities you can see: glowing corner brackets, a full box or rings.
	 * An entity whose middle is hidden behind blocks gets no hitbox, so nothing shows through walls.
	 */
	public static final class Boxes extends Module {
		private final float[] a = new float[3], b = new float[3];

		private boolean hiddenBehindBlocks(Vec3 point) {
			Vec3 cam = Compat.cameraPos();
			if (cam.distanceToSqr(point) < 1.0) return false;
			return mc.level.clip(new ClipContext(cam, point, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player)).getType() != HitResult.Type.MISS;
		}

		/** One straight piece between two world points, with an optional soft glow under it. */
		private void piece(Draw d, double x1, double y1, double z1, double x2, double y2, double z2, float width, int color, boolean glow) {
			if (!Fx.project(x1, y1, z1, a) || !Fx.project(x2, y2, z2, b)) return;
			if (glow) Fx.line(d, a[0], a[1], b[0], b[1], width * 3.2f, Colors.alpha(color, 0.22f));
			Fx.line(d, a[0], a[1], b[0], b[1], width, color);
		}

		private void ring(Draw d, double cx, double y, double cz, double radius, float width, int color, boolean glow) {
			int segs = 28;
			for (int i = 0; i < segs; i++) {
				double p = i / (double) segs * Math.PI * 2, q = (i + 1) / (double) segs * Math.PI * 2;
				piece(d, cx + Math.cos(p) * radius, y, cz + Math.sin(p) * radius, cx + Math.cos(q) * radius, y, cz + Math.sin(q) * radius, width, color, glow);
			}
		}

		@Override
		public void frame(Draw d, float dt) {
			if (d == null || mc.level == null || mc.player == null) return;
			float gui = (float) mc.getWindow().getGuiScale();
			Fx.beginFrame(d, gui);
			float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			String targets = str("targets"), style = str("style");
			double range = num("range");
			boolean thirdPerson = !mc.options.getCameraType().isFirstPerson();
			boolean glow = bool("glow");
			float width = f("width") * Math.max(1f, gui * 0.5f);
			int drawn = 0;

			d.push();
			d.scale(1f / gui, 1f / gui);
			for (Entity e : mc.level.entitiesForRendering()) {
				if (!(e instanceof LivingEntity living) || !living.isAlive() || living.isInvisible() || Pets.isPet(e)) continue;
				if (e == mc.player) {
					if (!thirdPerson || !bool("self")) continue;
				} else if (targets.equals("players") && !(e instanceof Player)) {
					continue;
				} else if (targets.equals("target") && e != Combat.target && e != mc.crosshairPickEntity) {
					continue;
				}
				if (e.distanceToSqr(mc.player) > range * range) continue;
				Vec3 pos = e.getPosition(partial);
				AABB box = e.getBoundingBox().move(pos.x - e.getX(), pos.y - e.getY(), pos.z - e.getZ());
				if (e != mc.player && hiddenBehindBlocks(box.getCenter())) continue;
				if (drawn++ >= 32) break;

				int color = bool("chroma") ? Colors.chroma(e.getId() * 0.07f) : color("color");
				// flashes in the second colour while the entity is hurt
				if (living.hurtTime > 0) color = Colors.lerp(color, color("hurtColor"), Math.min(1f, living.hurtTime / 8f));

				if (style.equals("ring")) {
					double r = box.getXsize() * 0.8;
					ring(d, pos.x, box.minY + 0.03, pos.z, r, width, color, glow);
					ring(d, pos.x, box.maxY, pos.z, r * 0.55, width, color, glow);
					continue;
				}
				double[] xs = {box.minX, box.maxX}, ys = {box.minY, box.maxY}, zs = {box.minZ, box.maxZ};
				// the twelve edges: every pair of corners that differs in exactly one axis
				for (int i = 0; i < 8; i++) {
					for (int axis = 0; axis < 3; axis++) {
						int bit = 1 << axis;
						if ((i & bit) != 0) continue;
						int j = i | bit;
						double x1 = xs[i & 1], y1 = ys[(i >> 1) & 1], z1 = zs[(i >> 2) & 1];
						double x2 = xs[j & 1], y2 = ys[(j >> 1) & 1], z2 = zs[(j >> 2) & 1];
						if (style.equals("box")) {
							piece(d, x1, y1, z1, x2, y2, z2, width, color, glow);
						} else {
							// corners: only the first and the last quarter of each edge
							double k = 0.24;
							piece(d, x1, y1, z1, x1 + (x2 - x1) * k, y1 + (y2 - y1) * k, z1 + (z2 - z1) * k, width, color, glow);
							piece(d, x2, y2, z2, x2 + (x1 - x2) * k, y2 + (y1 - y2) * k, z2 + (z1 - z2) * k, width, color, glow);
						}
					}
				}
			}
			d.pop();
		}
	}

	/**
	 * Toggle Sprint: one press of the sprint key keeps you sprinting. Uses the game's own toggle
	 * option while the module is on and puts the player's setting back when it is switched off.
	 */
	public static final class ToggleSprint extends TextHud {
		private Boolean before;

		@Override
		protected void onEnable() {
			before = mc.options.toggleSprint().get();
			mc.options.toggleSprint().set(true);
		}

		@Override
		protected void onDisable() {
			if (before == null) return;
			if (!before && mc.options.keySprint.isDown()) mc.options.keySprint.setDown(false);
			mc.options.toggleSprint().set(before);
			before = null;
		}

		@Override
		protected String placeholder() {
			return "[Sprinting (Toggled)]";
		}

		@Override
		protected void lines() {
			if (!bool("showText")) return;
			boolean toggled = mc.options.keySprint.isDown();
			if (mc.player.isSprinting()) line(toggled ? "[Sprinting (Toggled)]" : "[Sprinting]");
			else if (toggled) line("[Sprint (Toggled)]");
		}
	}
}
