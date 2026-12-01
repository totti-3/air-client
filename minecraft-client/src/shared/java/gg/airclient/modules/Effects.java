package gg.airclient.modules;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.airclient.AirClient;
import gg.airclient.core.Module;
import gg.airclient.fx.Fx;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.track.Combat;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** The PvP visual effect modules. All of them only spawn cosmetic particles, numbers, flashes or sounds. */
public final class Effects {
	private Effects() {
	}

	static Fx.Style style(Module m) {
		Fx.Style s = new Fx.Style();
		s.shape = Fx.shape(m.str("shape"));
		s.color1 = m.color("color1");
		s.color2 = m.color("color2");
		s.size = m.f("size");
		s.speed = m.f("speed");
		s.duration = m.f("duration");
		s.opacity = m.f("opacity");
		s.glow = m.f("glow");
		s.fade = m.bool("fade");
		return s;
	}

	public static final class HitParticles extends Module implements Combat.Listener {
		@Override
		public void onHit(Combat.Hit hit) {
			// critical hits are owned by the Critical Effects module when it is on
			if (hit.crit && AirClient.modules().get("crit-effects").enabled()) return;
			Fx.burst(str("style"), hit.pos, i("amount"), style(this));
			if (bool("vanillaCrit")) {
				for (int k = 0; k < i("vanillaMultiplier"); k++) mc.particleEngine.createTrackingEmitter(hit.target, ParticleTypes.CRIT);
			}
		}
	}

	public static final class CritEffects extends Module implements Combat.Listener {
		@Override
		public void onHit(Combat.Hit hit) {
			if (!hit.crit) return;
			Fx.burst(str("style"), hit.pos, i("amount"), style(this));
			if (bool("screenFlash")) Fx.flash(color("flashColor"), 0.22f, true);
		}
	}

	public static final class KillEffects extends Module implements Combat.Listener {
		@Override
		public void onKill(LivingEntity target, Vec3 pos) {
			Fx.Style s = style(this);
			String style = str("style");
			if (style.equals("rings")) {
				Fx.burst("shockwave", pos, Math.max(8, i("amount") / 2), s);
			} else {
				Fx.burst(style, pos, i("amount"), s);
			}
			int rings = i("rings");
			for (int r = 0; r < rings; r++) {
				Vec3 p = pos.add(0, -0.4 + r * 0.45, 0);
				Fx.ring(p, 0.2f + r * 0.15f, (3.2f + r * 0.9f) * s.speed, s.duration * (0.7f + r * 0.12f), Colors.lerp(s.color1, s.color2, rings <= 1 ? 0f : r / (float) (rings - 1)),
						s.opacity, false);
			}
			if (bool("screenAnimation")) Fx.flash(Colors.withAlpha(s.color1, 70), 0.45f, true);
			String sound = switch (str("sound")) {
				case "levelup" -> "entity.player.levelup";
				case "thunder" -> "entity.lightning_bolt.thunder";
				case "bell" -> "block.bell.use";
				case "firework" -> "entity.firework_rocket.large_blast";
				case "wither" -> "entity.wither.death";
				case "explosion" -> "entity.generic.explode";
				case "chime" -> "block.amethyst_block.chime";
				case "beacon" -> "block.beacon.activate";
				case "trident" -> "item.trident.thunder";
				default -> null;
			};
			if (sound != null) Game.sound(sound, f("volume"), 1f);
		}
	}

	public static final class DamageIndicators extends Module implements Combat.Listener {
		@Override
		public void onDamage(LivingEntity entity, float amount, boolean crit, boolean byMe) {
			if (!byMe && !bool("allEntities")) return;
			String text = bool("hearts") ? String.format(Locale.ROOT, "%.1f❤", amount / 2f) : String.format(Locale.ROOT, "%.1f", amount);
			int motion = switch (str("motion")) {
				case "arc" -> 1;
				case "static" -> 2;
				default -> 0;
			};
			Fx.number(entity.position().add(0, entity.getBbHeight() + 0.25, 0), text, crit ? color("critColor") : color("color"), f("scale") * (crit ? 1.25f : 1f),
					f("duration"), motion);
		}
	}

	public static final class HitSound extends Module implements Combat.Listener {
		@Override
		public void onHit(Combat.Hit hit) {
			String id = switch (str("sound")) {
				case "ding" -> "block.note_block.pling";
				case "pop" -> "entity.item.pickup";
				case "bell" -> "block.note_block.bell";
				case "click" -> "ui.button.click";
				case "crit" -> "entity.player.attack.crit";
				case "anvil" -> "block.anvil.land";
				default -> "entity.experience_orb.pickup";
			};
			float pitch = f("pitch") * (hit.crit && bool("critPitch") ? 1.35f : 1f);
			Game.sound(id, f("volume"), Math.min(2f, pitch));
		}
	}

	public static final class ProjectileTrails extends Module {
		@Override
		public void tick() {
			if (mc.level == null || mc.player == null) return;
			Fx.Style s = style(this);
			String style = str("style");
			int density = Fx.amount(i("density"));
			boolean ownOnly = bool("ownOnly");
			Vec3 me = mc.player.position();
			float time = (System.currentTimeMillis() % 100000L) / 1000f;
			for (Entity e : mc.level.entitiesForRendering()) {
				if (!(e instanceof Projectile pr)) continue;
				if (ownOnly && pr.getOwner() != mc.player) continue;
				double dx = e.getX() - e.xo, dy = e.getY() - e.yo, dz = e.getZ() - e.zo;
				double moved = dx * dx + dy * dy + dz * dz;
				if (moved < 0.0025 || e.distanceToSqr(me) > 80 * 80) continue; // resting in a block
				double len = Math.sqrt(moved);
				for (int k = 0; k < density; k++) {
					double t = (k + Fx.RNG.nextDouble()) / density;
					double x = e.xo + dx * t, y = e.yo + dy * t + e.getBbHeight() / 2, z = e.zo + dz * t;
					switch (style) {
						case "sparkle" -> Fx.spawn(x, y, z, (Fx.RNG.nextFloat() - 0.5f) * 1.2f, (Fx.RNG.nextFloat() - 0.2f) * 1.2f, (Fx.RNG.nextFloat() - 0.5f) * 1.2f, 2.5f, 1.5f,
								s.duration * (0.6f + Fx.RNG.nextFloat() * 0.6f), s.size * 2.6f, Colors.lerp(s.color1, s.color2, Fx.RNG.nextFloat()), s.color2, Fx.STAR, s.glow, s.opacity, s.fade);
						case "comet" -> {
							Fx.spawn(x, y, z, 0, 0, 0, 0, 0, s.duration * 0.9f, s.size * (4.2f - 2.2f * (float) t), s.color1, s.color2, s.shape, s.glow, s.opacity, s.fade);
							if (k == 0) Fx.spawn(x, y, z, (float) (-dx / len) * 1.5f, 0.4f, (float) (-dz / len) * 1.5f, 3f, 1f, s.duration * 0.6f, s.size * 1.8f, s.color2, s.color2, Fx.SPARK, s.glow, s.opacity,
									true);
						}
						case "helix" -> {
							// two strands rotating around the flight path
							double ax = -dz / len, az = dx / len;
							for (int strand = 0; strand < 2; strand++) {
								double a = time * 14 * s.speed + t * 2 + strand * Math.PI;
								double r = 0.22;
								Fx.spawn(x + ax * Math.cos(a) * r, y + Math.sin(a) * r, z + az * Math.cos(a) * r, 0, 0, 0, 0, 0, s.duration * 0.8f, s.size * 2.4f, strand == 0 ? s.color1 : s.color2,
										strand == 0 ? s.color2 : s.color1, s.shape, s.glow, s.opacity, s.fade);
							}
						}
						default -> Fx.spawn(x, y, z, 0, 0, 0, 0, 0, s.duration, s.size * 3f, s.color1, s.color2, s.shape, s.glow, s.opacity, s.fade);
					}
				}
			}
		}
	}

	public static final class MovementTrail extends Module {
		@Override
		public void tick() {
			LocalPlayer p = mc.player;
			if (p == null) return;
			if (bool("sprintOnly") && !p.isSprinting()) return;
			double dx = p.getX() - p.xo, dz = p.getZ() - p.zo;
			if (dx * dx + dz * dz < 0.004 || !p.onGround()) return;
			Fx.Style s = style(this);
			int n = Fx.amount(i("density"));
			for (int k = 0; k < n; k++) {
				Fx.spawn(p.getX() + (Fx.RNG.nextFloat() - 0.5) * 0.5, p.getY() + 0.08 + Fx.RNG.nextFloat() * 0.15, p.getZ() + (Fx.RNG.nextFloat() - 0.5) * 0.5, (float) -dx * 3f,
						0.5f + Fx.RNG.nextFloat() * 0.6f, (float) -dz * 3f, 0.6f, 1.6f, s.duration, s.size * 2.4f, Colors.lerp(s.color1, s.color2, Fx.RNG.nextFloat()), s.color2, s.shape, s.glow,
						s.opacity, s.fade);
			}
		}
	}

	public static final class BlockParticles extends Module {
		public void onBlockBroken(BlockPos pos) {
			Fx.burst("burst", Vec3.atCenterOf(pos), i("amount"), style(this));
		}
	}

	public static final class CameraEffects extends Module implements Combat.Listener {
		@Override
		public void onHurt() {
			if (bool("hurtVignette")) Fx.flash(Colors.alpha(color("hurtColor"), f("intensity")), 0.4f, true);
		}

		@Override
		public void onHit(Combat.Hit hit) {
			if (bool("hitVignette")) Fx.flash(Colors.alpha(color("hitColor"), f("intensity")), 0.2f, true);
		}

		@Override
		public void frame(Draw d, float dt) {
			if (mc.player == null) return;
			if (bool("lowHealthPulse") && mc.player.getHealth() <= num("lowHealthAt") * 2 && !mc.player.isCreative() && !mc.player.isSpectator()) {
				float pulse = 0.45f + 0.35f * (float) Math.sin(System.currentTimeMillis() / 220.0);
				Fx.vignette(d, Colors.alpha(0xFFFF2D4F, pulse * f("intensity") * 0.5f));
			}
			if (bool("cinematicBars")) {
				int bar = Math.round(d.height() * f("barSize"));
				d.fill(0, 0, d.width(), bar, 0xFF000000);
				d.fill(0, d.height() - bar, d.width(), d.height(), 0xFF000000);
			}
		}
	}

	public static final class ParticleCustomizer extends Module {
		private void apply(boolean on) {
			Fx.density = on ? f("density") : 1f;
			Fx.sizeScale = on ? f("sizeScale") : 1f;
			Fx.limit = on ? i("maxParticles") : 1200;
			Fx.performanceMode = on && bool("performanceMode");
			Fx.occlusion = !on || bool("occlusion");
		}

		@Override
		protected void onEnable() {
			apply(true);
		}

		@Override
		protected void onDisable() {
			apply(false);
		}

		@Override
		protected void onSettingsChanged() {
			if (enabled()) apply(true);
		}
	}

	/** The equipped particle aura from the Cosmetics page of the launcher. */
	public static final class CosmeticParticles extends Module {
		private String style;
		private int c1, c2;
		private long checked;
		private JsonObject catalog;

		/** set when the in-game editor changed the equipped aura or its colours */
		public static volatile boolean stale;

		private void resolve() {
			long now = System.currentTimeMillis();
			if (!stale && now - checked < 2000) return;
			stale = false;
			checked = now;
			style = null;
			try {
				if (catalog == null) {
					try (InputStream in = Effects.class.getResourceAsStream("/airclient/cosmetics.json")) {
						if (in == null) return;
						catalog = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
					}
				}
				JsonObject state = AirClient.config().cosmetics();
				if (!state.has("equipped") || !state.getAsJsonObject("equipped").has("particles")) return;
				String id = state.getAsJsonObject("equipped").get("particles").getAsString();
				for (JsonElement e : catalog.getAsJsonArray("cosmetics")) {
					JsonObject c = e.getAsJsonObject();
					// only cosmetics everyone may use are ever activated
					if (!c.get("id").getAsString().equals(id) || !c.get("availability").getAsString().equals("free")) continue;
					JsonObject pv = c.getAsJsonObject("preview");
					style = pv.get("style").getAsString();
					c1 = Colors.parse(pv.get("color1").getAsString(), Colors.ACCENT);
					c2 = Colors.parse(pv.get("color2").getAsString(), Colors.ACCENT2);
					JsonObject colors = state.has("colors") && state.get("colors").isJsonObject() ? state.getAsJsonObject("colors") : null;
					if (colors != null && colors.has(id) && colors.get(id).isJsonObject()) {
						JsonObject o = colors.getAsJsonObject(id);
						if (o.has("color1")) c1 = Colors.parse(o.get("color1").getAsString(), c1);
						if (o.has("color2")) c2 = Colors.parse(o.get("color2").getAsString(), c2);
					}
				}
			} catch (java.io.IOException | RuntimeException e) {
				style = null;
			}
		}

		@Override
		public void tick() {
			LocalPlayer p = mc.player;
			if (p == null) return;
			resolve();
			if (style == null) return;
			if (mc.options.getCameraType().isFirstPerson() && !bool("firstPerson")) return;
			float t = (System.currentTimeMillis() % 1000000L) / 1000f;
			double x = p.getX(), y = p.getY(), z = p.getZ();
			float d = f("density");
			switch (style) {
				case "rise" -> {
					if (Fx.RNG.nextFloat() < 0.6f * d) {
						double a = Fx.RNG.nextDouble() * 6.283, r = 0.35 + Fx.RNG.nextDouble() * 0.3;
						Fx.spawn(x + Math.cos(a) * r, y + 0.1, z + Math.sin(a) * r, 0, 1.1f + Fx.RNG.nextFloat() * 0.6f, 0, -0.3f, 0.4f, 1.3f, 2.4f, c1, c2, Fx.SPARK, 0.7f, 0.9f, true);
					}
				}
				case "halo" -> {
					int n = Math.max(1, Math.round(2 * d));
					for (int k = 0; k < n; k++) {
						double a = t * 2.4 + k * Math.PI;
						Fx.spawn(x + Math.cos(a) * 0.36, y + p.getBbHeight() + 0.28, z + Math.sin(a) * 0.36, 0, 0, 0, 0, 0, 0.5f, 2.2f, c1, c2, Fx.CIRCLE, 0.8f, 0.9f, true);
					}
				}
				case "helix" -> {
					for (int k = 0; k < 2; k++) {
						double a = t * 5.5 + k * Math.PI;
						double h = (t * 0.9 + k * 0.5) % 1.0;
						Fx.spawn(x + Math.cos(a) * 0.55, y + h * p.getBbHeight(), z + Math.sin(a) * 0.55, 0, 0, 0, 0, 0, 0.45f, 2.2f, k == 0 ? c1 : c2, c2, Fx.SPARK, 0.7f, 0.9f, true);
					}
				}
				case "hearts" -> {
					if (Fx.RNG.nextFloat() < 0.18f * d) {
						double a = Fx.RNG.nextDouble() * 6.283;
						Fx.spawn(x + Math.cos(a) * 0.5, y + 0.8 + Fx.RNG.nextDouble() * 0.8, z + Math.sin(a) * 0.5, 0, 0.5f, 0, 0, 0.2f, 1.4f, 3.4f, c1, c2, Fx.HEART, 0.4f, 0.95f, true);
					}
				}
				default -> { // orbit
					int n = Math.max(1, Math.round(2 * d));
					for (int k = 0; k < n; k++) {
						double a = t * 2.2 + k * 2.094;
						double h = 0.9 + Math.sin(t * 1.3 + k * 1.7) * 0.55;
						Fx.spawn(x + Math.cos(a) * 0.7, y + h, z + Math.sin(a) * 0.7, 0, 0.05f, 0, 0, 0, 0.7f, 2.3f, c1, c2, Fx.CIRCLE, 0.8f, 0.85f, true);
					}
				}
			}
		}
	}
}
