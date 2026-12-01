package gg.airclient.modules;

import com.mojang.blaze3d.platform.NativeImage;
import gg.airclient.compat.Compat;
import gg.airclient.core.Module;
import gg.airclient.fx.Fx;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.mixin.OptionInstanceAccessor;
import gg.airclient.mixin.OverlayTextureAccessor;
import gg.airclient.track.Combat;
import gg.airclient.track.Frames;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

/** Modules that change how vanilla things look or perform. None of them affects gameplay. */
public final class Tweaks {
	private Tweaks() {
	}

	public static final class HitColor extends Module {
		private static final int VANILLA = 0xB2FF0000;

		/** Rows 0-7 of the 16x16 overlay texture hold the hurt tint. Alpha is the share of the original color kept. */
		private void write(int argb) {
			DynamicTexture tex = ((OverlayTextureAccessor) mc.gameRenderer.overlayTexture()).air$texture();
			NativeImage img = tex.getPixels();
			if (img == null) return;
			for (int v = 0; v < 8; v++) for (int u = 0; u < 16; u++) img.setPixel(u, v, argb);
			tex.upload();
		}

		private void apply() {
			int keep = Math.round((1f - f("opacity")) * 255f);
			write(Colors.withAlpha(color("color"), keep));
		}

		@Override
		protected void onEnable() {
			apply();
		}

		@Override
		protected void onSettingsChanged() {
			if (enabled()) apply();
		}

		@Override
		protected void onDisable() {
			write(VANILLA);
		}
	}

	public static final class Crosshair extends Module {
		private float spread;

		public boolean replacesVanilla() {
			return enabled();
		}

		private static void box(Draw d, int x1, int y1, int x2, int y2, int color, int outline) {
			if (outline != 0) d.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1, outline);
			d.fill(x1, y1, x2, y2, color);
		}

		@Override
		public void frame(Draw d, float dt) {
			if (mc.player == null || Compat.hudHidden()) return;
			if (bool("hideInThirdPerson") && !mc.options.getCameraType().isFirstPerson()) return;
			if (mc.player.isSpectator() && mc.crosshairPickEntity == null) return;

			int color = color("color");
			if (bool("highlightEntity") && mc.crosshairPickEntity != null) color = color("entityColor");
			long sinceHit = System.currentTimeMillis() - Combat.lastHitFlash;
			if (bool("hitFlash") && sinceHit < 180) color = Colors.lerp(0xFFFFFFFF, color, sinceHit / 180f);
			int outline = bool("outline") ? color("outlineColor") : 0;

			float target = 0f;
			if (bool("dynamic")) {
				double dx = mc.player.getX() - mc.player.xo, dz = mc.player.getZ() - mc.player.zo;
				target = (float) Math.min(6.0, Math.sqrt(dx * dx + dz * dz) * 18.0) + (mc.player.onGround() ? 0f : 2f);
			}
			spread += (target - spread) * Math.min(1f, dt * 14f);

			int size = i("size"), th = i("thickness"), gap = i("gap") + Math.round(spread);
			int half = th / 2, rest = th - half;
			// draw in real pixels so thin crosshairs stay crisp at any GUI scale
			float gui = (float) mc.getWindow().getGuiScale();
			d.push();
			d.scale(1f / gui, 1f / gui);
			int px = 2;
			int cx = Math.round(d.width() * gui / 2f), cy = Math.round(d.height() * gui / 2f);
			size *= px;
			gap *= px;
			int t1 = half * px, t2 = Math.max(1, rest * px);
			String shape = str("shape");
			switch (shape) {
				case "custom" -> {
					String[] rows = str("pattern").split("/");
					int cell = Math.max(1, i("pixelSize"));
					int n = rows.length;
					int ox = cx - n * cell / 2, oy = cy - n * cell / 2;
					for (int pass = outline != 0 ? 0 : 1; pass < 2; pass++) {
						int grow = pass == 0 ? 1 : 0;
						for (int r = 0; r < n; r++) {
							String row = rows[r];
							for (int c = 0; c < row.length(); c++) {
								if (row.charAt(c) != '1') continue;
								d.fill(ox + c * cell - grow, oy + r * cell - grow, ox + (c + 1) * cell + grow, oy + (r + 1) * cell + grow, pass == 0 ? outline : color);
							}
						}
					}
				}
				case "dot" -> box(d, cx - size / 2, cy - size / 2, cx + (size + 1) / 2, cy + (size + 1) / 2, color, outline);
				case "square" -> {
					int r = size + gap;
					box(d, cx - r, cy - r, cx + r, cy - r + t1 + t2, color, outline);
					box(d, cx - r, cy + r - t1 - t2, cx + r, cy + r, color, outline);
					box(d, cx - r, cy - r, cx - r + t1 + t2, cy + r, color, outline);
					box(d, cx + r - t1 - t2, cy - r, cx + r, cy + r, color, outline);
				}
				case "circle" -> {
					int r = size + gap;
					int steps = Math.max(24, r * 3);
					int w = t1 + t2;
					if (outline != 0) {
						for (int k = 0; k < steps; k++) {
							double a = k * Math.PI * 2 / steps;
							int x = cx + (int) Math.round(Math.cos(a) * r), y = cy + (int) Math.round(Math.sin(a) * r);
							d.fill(x - w / 2 - 1, y - w / 2 - 1, x + (w + 1) / 2 + 1, y + (w + 1) / 2 + 1, outline);
						}
					}
					for (int k = 0; k < steps; k++) {
						double a = k * Math.PI * 2 / steps;
						int x = cx + (int) Math.round(Math.cos(a) * r), y = cy + (int) Math.round(Math.sin(a) * r);
						d.fill(x - w / 2, y - w / 2, x + (w + 1) / 2, y + (w + 1) / 2, color);
					}
				}
				case "chevron" -> {
					int w = t1 + t2;
					for (int pass = 0; pass < 2; pass++) {
						int c = pass == 0 ? outline : color;
						if (c == 0) continue;
						int grow = pass == 0 ? 1 : 0;
						for (int k = 0; k <= size; k++) {
							int y = cy + gap / 2 + k;
							d.fill(cx - k - w / 2 - grow, y - grow, cx - k + (w + 1) / 2 + grow, y + w + grow, c);
							d.fill(cx + k - w / 2 - grow, y - grow, cx + k + (w + 1) / 2 + grow, y + w + grow, c);
						}
					}
				}
				default -> { // cross, plus-dot, t-shape
					box(d, cx - gap - size, cy - t1, cx - gap, cy + t2, color, outline);
					box(d, cx + gap, cy - t1, cx + gap + size, cy + t2, color, outline);
					box(d, cx - t1, cy + gap, cx + t2, cy + gap + size, color, outline);
					if (!shape.equals("t-shape")) box(d, cx - t1, cy - gap - size, cx + t2, cy - gap, color, outline);
				}
			}
			if (!shape.equals("custom") && (bool("dot") || shape.equals("plus-dot"))) box(d, cx - t1, cy - t1, cx + t2, cy + t2, color, outline);
			d.pop();
		}
	}

	/** Sets an option value directly, bypassing the slider range check. */
	@SuppressWarnings("unchecked")
	private static <T> void force(OptionInstance<T> option, T value) {
		((OptionInstanceAccessor) (Object) option).air$setValue(value);
	}

	public static final class Fullbright extends Module {
		private Double before;

		@Override
		protected void onEnable() {
			before = mc.options.gamma().get();
			force(mc.options.gamma(), num("brightness"));
		}

		@Override
		protected void onSettingsChanged() {
			if (enabled()) force(mc.options.gamma(), num("brightness"));
		}

		@Override
		public void tick() {
			// the video settings screen can write the slider back; keep our value while enabled
			if (Math.abs(mc.options.gamma().get() - num("brightness")) > 0.001) force(mc.options.gamma(), num("brightness"));
		}

		@Override
		protected void onDisable() {
			force(mc.options.gamma(), before != null && before <= 1.0 ? before : 0.5);
			before = null;
		}
	}

	public static final class DynamicFov extends Module {
		private Double before;

		@Override
		protected void onEnable() {
			before = mc.options.fovEffectScale().get();
			mc.options.fovEffectScale().set(num("strength"));
		}

		@Override
		protected void onSettingsChanged() {
			if (enabled()) mc.options.fovEffectScale().set(num("strength"));
		}

		@Override
		protected void onDisable() {
			if (before != null) mc.options.fovEffectScale().set(before);
			before = null;
		}
	}

	/** Marker modules: their settings are read by the vanilla HUD wrappers registered at start-up. */
	public static final class Scoreboard extends Module {
	}

	public static final class BossBar extends Module {
	}

	public static final class FpsOptimizer extends Module {
		private ParticleStatus particles;
		private CloudStatus clouds;
		private Boolean shadows;
		private Integer blend;
		private Double entityDistance;
		private Integer fpsLimit;
		private boolean limited;

		private void applyPreset() {
			var o = mc.options;
			switch (str("preset")) {
				case "potato" -> {
					o.particles().set(ParticleStatus.MINIMAL);
					o.cloudStatus().set(CloudStatus.OFF);
					o.entityShadows().set(false);
					o.biomeBlendRadius().set(0);
					o.entityDistanceScaling().set(0.5);
				}
				case "competitive" -> {
					o.particles().set(ParticleStatus.DECREASED);
					o.cloudStatus().set(CloudStatus.OFF);
					o.entityShadows().set(false);
					o.biomeBlendRadius().set(0);
					o.entityDistanceScaling().set(Math.max(1.0, entityDistance == null ? 1.0 : entityDistance));
				}
				default -> {
					o.particles().set(ParticleStatus.DECREASED);
					o.cloudStatus().set(CloudStatus.FAST);
					o.entityShadows().set(false);
					o.biomeBlendRadius().set(Math.min(1, blend == null ? 1 : blend));
				}
			}
		}

		@Override
		protected void onEnable() {
			var o = mc.options;
			particles = o.particles().get();
			clouds = o.cloudStatus().get();
			shadows = o.entityShadows().get();
			blend = o.biomeBlendRadius().get();
			entityDistance = o.entityDistanceScaling().get();
			applyPreset();
		}

		@Override
		protected void onSettingsChanged() {
			if (enabled() && particles != null) applyPreset();
		}

		@Override
		public void tick() {
			if (!bool("unfocusedLimit")) {
				unlimit();
				return;
			}
			boolean active = mc.isWindowActive();
			if (!active && !limited) {
				fpsLimit = mc.options.framerateLimit().get();
				mc.options.framerateLimit().set(Math.max(10, i("unfocusedFps") / 10 * 10));
				limited = true;
			} else if (active) {
				unlimit();
			}
		}

		private void unlimit() {
			if (limited && fpsLimit != null) mc.options.framerateLimit().set(fpsLimit);
			limited = false;
		}

		@Override
		protected void onDisable() {
			unlimit();
			var o = mc.options;
			if (particles != null) o.particles().set(particles);
			if (clouds != null) o.cloudStatus().set(clouds);
			if (shadows != null) o.entityShadows().set(shadows);
			if (blend != null) o.biomeBlendRadius().set(blend);
			if (entityDistance != null) o.entityDistanceScaling().set(entityDistance);
			particles = null;
		}
	}

	public static final class EntityCulling extends Module {
		private static EntityCulling instance;
		private double maxSq, itemSq;
		private boolean keepPlayers, cullItems;

		public EntityCulling() {
			instance = this;
		}

		@Override
		protected void onSettingsChanged() {
			maxSq = num("distance") * num("distance");
			itemSq = num("itemDistance") * num("itemDistance");
			keepPlayers = bool("keepPlayers");
			cullItems = bool("cullItems");
		}

		/** Called from the entity render mixin: true = skip rendering this entity. */
		public static boolean shouldCull(Entity e, double camX, double camY, double camZ) {
			EntityCulling m = instance;
			if (m == null || !m.enabled()) return false;
			if (e instanceof Player && m.keepPlayers) return false;
			if (e == m.mc.player || e.isCurrentlyGlowing()) return false;
			double dx = e.getX() - camX, dy = e.getY() - camY, dz = e.getZ() - camZ;
			double sq = dx * dx + dy * dy + dz * dz;
			if (m.cullItems && e instanceof ItemEntity) return sq > m.itemSq;
			return sq > m.maxSq;
		}
	}

	public static final class ParticleOptimizer extends Module {
		private ParticleStatus original;
		private int counter;

		@Override
		protected void onEnable() {
			original = mc.options.particles().get();
		}

		@Override
		public void tick() {
			if (++counter % 30 != 0 || original == null) return;
			float fps = Frames.avgFps(1.5f);
			if (fps <= 0) return;
			double target = num("targetFps");
			ParticleStatus cur = mc.options.particles().get();
			ParticleStatus floor = switch (str("floor")) {
				case "all" -> ParticleStatus.ALL;
				case "minimal" -> ParticleStatus.MINIMAL;
				default -> ParticleStatus.DECREASED;
			};
			if (fps < target * 0.85) {
				if (cur.ordinal() < floor.ordinal()) mc.options.particles().set(ParticleStatus.values()[cur.ordinal() + 1]);
				Fx.density = Math.max(0.3f, Fx.density * 0.8f);
			} else if (fps > target * 1.08) {
				if (cur.ordinal() > original.ordinal()) mc.options.particles().set(ParticleStatus.values()[cur.ordinal() - 1]);
				Fx.density = Math.min(1f, Fx.density * 1.15f);
			}
		}

		@Override
		protected void onDisable() {
			if (original != null) mc.options.particles().set(original);
			original = null;
			Fx.density = 1f;
		}
	}

	public static final class DynamicRenderDistance extends Module {
		private Integer original;
		private int counter;

		@Override
		protected void onEnable() {
			original = mc.options.renderDistance().get();
		}

		@Override
		public void tick() {
			if (++counter % 40 != 0) return;
			float fps = Frames.avgFps(2f);
			if (fps <= 0) return;
			int min = i("min"), max = Math.max(min, i("max"));
			int cur = mc.options.renderDistance().get();
			double target = num("targetFps");
			int next = cur;
			if (fps < target * 0.9) next = cur - 1;
			else if (fps > target * 1.2) next = cur + 1;
			next = Math.max(min, Math.min(max, next));
			if (next != cur) mc.options.renderDistance().set(next);
		}

		@Override
		protected void onDisable() {
			if (original != null) mc.options.renderDistance().set(original);
			original = null;
		}
	}
}
