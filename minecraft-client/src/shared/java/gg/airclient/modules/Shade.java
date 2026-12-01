package gg.airclient.modules;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.airclient.compat.Compat;
import gg.airclient.core.Module;
import gg.airclient.fx.Fx;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.gfx.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Model and screen looks ported to Minecraft 26.3 from "Versefall" (MIT licence,
 * (c) VerseFall-Development; see META-INF/licenses/versefall-MIT.txt): Shader ESP, Shader Hands,
 * Afterimages, Swing Trail, Aspect Ratio and Glass HUD. Versefall captures models into extra
 * framebuffers; here the models are drawn with an own shader instead (fills, bright edge), the
 * afterimages are real copies of the player model, and the swing trail is drawn on the screen.
 */
public final class Shade {
	private Shade() {
	}

	private static final Minecraft mc = Minecraft.getInstance();
	public static final String[] FILLS = {"normal", "gradient", "glass", "dark", "aura"};
	private static ShaderEsp esp;
	private static ShaderHands hands;
	private static AspectRatio aspect;
	private static GlassHud glassHud;
	/** Set while an afterimage is submitted: the model gets the ghost look in this ARGB colour. */
	private static int ghostColor;
	/** Self-test: how often the hand asked for its render type. */
	public static int handCalls;

	private static int fillMode(Module m) {
		String s = m.str("fill");
		for (int i = 0; i < FILLS.length; i++) if (FILLS[i].equals(s)) return i;
		return 1;
	}

	private static int[] colors(Module m) {
		return switch (m.str("colors")) {
			case "custom" -> new int[] {m.color("color1"), m.color("color2")};
			case "song" -> {
				int c = VerseVisuals.songColor(true);
				yield new int[] {c, Colors.lerp(c, 0xFFFFFFFF, 0.5f)};
			}
			default -> new int[] {Colors.ACCENT, Colors.lerp(Colors.ACCENT, 0xFFFF6FD8, 0.6f)};
		};
	}

	private static RenderType shaded(Module m, Identifier texture) {
		int[] c = colors(m);
		float edge = m.bool("edge") ? m.f("edgeStrength") : 0f;
		return gg.airclient.compat.Pipes.shade(fillMode(m), m.f("strength"), edge, c[0], c[1], texture);
	}

	// ───────── hooks for the 26.3 mixins ─────────

	/** The render type for a living model, or null to keep vanilla. */
	public static RenderType entityType(LivingEntityRenderState state, Identifier texture) {
		if (ghostColor != 0) return gg.airclient.compat.Pipes.shade(5, 1f, 1f, 0xFFFFFFFF, 0xFFFFFFFF, texture);
		ShaderEsp m = esp;
		if (m == null || !m.enabled() || !m.applies(state)) return null;
		return shaded(m, texture);
	}

	/** The model tint while an afterimage is drawn, or 0 to keep vanilla. */
	public static int ghostTint() {
		return ghostColor;
	}

	public static boolean ghosting() {
		return ghostColor != 0;
	}

	/** The render type for the first-person hand, or null to keep vanilla. */
	public static RenderType handType(Identifier skin) {
		handCalls++;
		ShaderHands m = hands;
		if (m == null || !m.enabled()) return null;
		return shaded(m, skin);
	}

	/** Aspect Ratio: the aspect the world (or the hand) is drawn with. */
	public static float aspect(float window, boolean hand) {
		AspectRatio m = aspect;
		if (m == null || !m.enabled() || (hand && !m.bool("hand"))) return window;
		return m.target();
	}

	// ───────── Shader ESP ─────────
	/** Fills the players and mobs you can see with a shader look and a bright edge. Not through walls. */
	public static final class ShaderEsp extends Module {
		public int shadedThisFrame;

		public ShaderEsp() {
			esp = this;
		}

		boolean applies(LivingEntityRenderState state) {
			if (state.isInvisible || state.entityType == net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("armor_stand"))) return false;
			boolean player = state instanceof AvatarRenderState;
			if (player && mc.player != null && ((AvatarRenderState) state).id == mc.player.getId() && !bool("self")) return false;
			String t = str("targets");
			boolean ok = t.equals("both") || (player ? t.equals("players") : t.equals("mobs"));
			if (ok) shadedThisFrame++;
			return ok;
		}
	}

	// ───────── Shader Hands ─────────
	/** Your first-person hand drawn with a shader look. Held items keep their normal look. */
	public static final class ShaderHands extends Module {
		public ShaderHands() {
			hands = this;
		}
	}

	// ───────── Aspect Ratio ─────────
	/** Stretched resolution: the world is drawn in another aspect ratio and stretched to the window. */
	public static final class AspectRatio extends Module {
		public AspectRatio() {
			aspect = this;
		}

		public float target() {
			return switch (str("ratio")) {
				case "5:4" -> 1.25f;
				case "16:10" -> 1.6f;
				case "3:2" -> 1.5f;
				case "1:1" -> 1f;
				case "21:9" -> 21f / 9f;
				case "custom" -> Math.max(0.2f, f("width")) / Math.max(0.2f, f("height"));
				default -> 4f / 3f;
			};
		}

		@Override
		public void frame(Draw d, float dt) {
			// keep Air Client's own world drawing (particles, effects) lined up with the stretched world
			if (d == null) return;
			float window = mc.getWindow().getWidth() / (float) Math.max(1, mc.getWindow().getHeight());
			Fx.stretchX = enabled() ? window / target() : 1f;
		}

		@Override
		protected void onDisable() {
			Fx.stretchX = 1f;
		}
	}

	// ───────── Afterimages ─────────
	/** Glowing copies of the player model left behind while moving, fading out. */
	public static final class Afterimages extends Module {
		private record Ghost(UUID owner, double x, double y, double z, long born, EntityRenderState state) {
		}
		private final List<Ghost> ghosts = new ArrayList<>();
		private final Map<UUID, Long> lastSpawn = new HashMap<>();
		public int drawn;

		public int count() {
			return ghosts.size();
		}

		/** Called from the world render (collect submits). */
		public void render(PoseStack pose, SubmitNodeCollector collector, Object camera, float partial) {
			if (!enabled() || mc.level == null || mc.player == null || camera == null) {
				ghosts.clear();
				return;
			}
			long now = System.currentTimeMillis();
			spawn(now, partial);
			long life = Math.max(50L, (long) (f("life") * 1000f));
			ghosts.removeIf(g -> now - g.born > life);
			if (ghosts.isEmpty()) return;
			Vec3 cam = Compat.cameraPos();
			int[] c = colors(this);
			EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
			int n = 0;
			try {
				for (int i = 0; i < ghosts.size(); i++) {
					Ghost g = ghosts.get(i);
					float t = Math.min(1f, (now - g.born) / (float) life);
					float s = Math.max(0f, Math.min(1f, (t - 0.3f) / 0.7f));
					float fade = 1f - s * s * (3f - 2f * s);
					Player owner = mc.level.getPlayerByUUID(g.owner);
					if (owner != null) {
						double gap = owner.getPosition(partial).distanceTo(new Vec3(g.x, g.y, g.z));
						fade *= (float) Math.max(0, Math.min(1, (gap - 0.3) / 0.7));
					}
					double near = new Vec3(g.x, g.y + 1.2, g.z).distanceTo(cam);
					fade *= (float) Math.max(0, Math.min(1, (near - 0.9) / 1.1));
					fade *= f("opacity");
					if (fade <= 0.01f) continue;
					int col = Colors.lerp(c[0], c[1], ghosts.size() <= 1 ? 0f : i / (float) (ghosts.size() - 1));
					ghostColor = (Math.max(1, Math.round(fade * 255f)) << 24) | (col & 0xFFFFFF);
					gg.airclient.compat.Compat.submitEntity(g.state, camera, g.x - cam.x, g.y - cam.y, g.z - cam.z, pose, collector);
					n++;
				}
			} finally {
				ghostColor = 0;
			}
			drawn = n;
		}

		private void spawn(long now, float partial) {
			long every = Math.max(50L, (long) (f("interval") * 1000f));
			boolean everyone = str("targets").equals("everyone");
			Vec3 cam = Compat.cameraPos();
			for (Player p : mc.level.players()) {
				if (p != mc.player && !everyone) continue;
				if (!p.isAlive() || p.isInvisible() || p.isSpectator() || p.distanceToSqr(cam) > 4096 || !moving(p)) continue;
				Long last = lastSpawn.get(p.getUUID());
				if (last != null && now - last < every) continue;
				lastSpawn.put(p.getUUID(), now);
				EntityRenderState state = snapshot(p, partial);
				if (state == null) continue;
				Vec3 at = p.getPosition(partial);
				if (ghosts.size() >= 48) ghosts.remove(0);
				ghosts.add(new Ghost(p.getUUID(), at.x, at.y, at.z, now, state));
			}
			if (lastSpawn.size() > 64) lastSpawn.keySet().removeIf(id -> mc.level.getPlayerByUUID(id) == null);
		}

		/** Self-test: drops a ghost of the local player at its position now. */
		public void debugGhost(double dx, double dz) {
			if (mc.player == null) return;
			EntityRenderState s = snapshot(mc.player, 1f);
			if (s != null) ghosts.add(new Ghost(new UUID(0, 0), mc.player.getX() + dx, mc.player.getY(), mc.player.getZ() + dz, System.currentTimeMillis(), s));
		}

		private static boolean moving(Player p) {
			double dx = p.getX() - p.xo, dy = p.getY() - p.yo, dz = p.getZ() - p.zo;
			return dx * dx + dz * dz > 9.0E-4 || Math.abs(dy) > 0.08;
		}

		/** A frozen copy of how the player looks now: just the body, no name, shadow, armor or items. */
		@SuppressWarnings({"unchecked", "rawtypes"})
		private static EntityRenderState snapshot(Entity e, float partial) {
			try {
				EntityRenderer r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
				EntityRenderState s = r.createRenderState(e, partial);
				s.nameTag = null;
				gg.airclient.compat.Compat.clearScoreText(s);
				s.shadowRadius = 0f;
				s.shadowPieces.clear();
				s.leashStates = null;
				s.displayFireAnimation = false;
				s.outlineColor = EntityRenderState.NO_OUTLINE;
				if (s instanceof HumanoidRenderState h) {
					h.headEquipment = ItemStack.EMPTY;
					h.chestEquipment = ItemStack.EMPTY;
					h.legsEquipment = ItemStack.EMPTY;
					h.feetEquipment = ItemStack.EMPTY;
				}
				if (s instanceof ArmedEntityRenderState a) {
					a.rightHandItemState.clear();
					a.leftHandItemState.clear();
				}
				if (s instanceof AvatarRenderState a) {
					a.showCape = false;
					// not the id of a real player, so cosmetics drawn for the local player (wings) stay off the copy
					a.id = Integer.MIN_VALUE;
					a.parrotOnLeftShoulder = null;
					a.parrotOnRightShoulder = null;
					a.heldOnHead.clear();
					a.arrowCount = 0;
					a.stingerCount = 0;
				}
				return s;
			} catch (RuntimeException ex) {
				return null;
			}
		}
	}

	// ───────── Swing Trail ─────────
	/** A glowing streak follows the tip of your sword or fist through each swing. */
	public static final class SwingTrail extends Module {
		private static final int MAX = 64;
		private final float[] tx = new float[MAX], ty = new float[MAX], bx = new float[MAX], by = new float[MAX];
		private final long[] at = new long[MAX];
		private int head, size;
		private final Matrix4f m = new Matrix4f();
		private final Vector3f v = new Vector3f();
		public int drawnFrames;
		/** Self-test: swing over and over without clicking. */
		public boolean debugSweep;

		@Override
		public void frame(Draw d, float dt) {
			if (d == null || mc.player == null || !mc.options.getCameraType().isFirstPerson() || Compat.hudHidden()) {
				size = 0;
				return;
			}
			float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			float attack = debugSweep ? (System.currentTimeMillis() % 450L) / 300f : gg.airclient.compat.Compat.swingProgress(mc.player, partial);
			long now = System.currentTimeMillis();
			long keep = Math.max(30L, (long) (f("length") * 1000f));
			float gui = (float) mc.getWindow().getGuiScale();
			int pw = Math.round(d.width() * gui), ph = Math.round(d.height() * gui);
			boolean right = mc.player.getMainArm() == HumanoidArm.RIGHT;
			if (attack > 0.001f && attack < 0.999f) {
				float[] tip = point(attack, right, 0.92f, 0.92f, pw, ph), base = point(attack, right, 0.45f, 0.45f, pw, ph);
				if (tip != null && base != null) {
					head = (head + 1) % MAX;
					tx[head] = tip[0];
					ty[head] = tip[1];
					bx[head] = base[0];
					by[head] = base[1];
					at[head] = now;
					size = Math.min(MAX, size + 1);
				}
			}
			while (size > 0 && now - at[(head - size + 1 + MAX) % MAX] > keep) size--;
			if (size < 2) return;
			int[] c = colors(this);
			float strength = f("strength"), whiten = f("whiten");
			boolean glow = bool("glow");
			d.push();
			d.scale(1f / gui, 1f / gui);
			for (int k = size - 1; k >= 1; k--) {
				int i = (head - k + MAX) % MAX, j = (i + 1) % MAX;
				float age = (now - at[j]) / (float) keep;
				float a = Math.max(0f, 1f - age) * strength;
				if (a <= 0.01f) continue;
				int col = Colors.lerp(c[1], c[0], 1f - age);
				// the swept blade area: lines from the blade middle to the tip
				for (int s = 0; s <= 3; s++) {
					float q = s / 3f;
					float x1 = bx[i] + (tx[i] - bx[i]) * q, y1 = by[i] + (ty[i] - by[i]) * q;
					float x2 = bx[j] + (tx[j] - bx[j]) * q, y2 = by[j] + (ty[j] - by[j]) * q;
					Fx.line(d, x1, y1, x2, y2, 3f + 7f * q, Colors.alpha(col, a * (0.10f + 0.16f * q)));
				}
				if (glow) Fx.line(d, tx[i], ty[i], tx[j], ty[j], 16f * (1f - age * 0.5f), Colors.alpha(col, a * 0.18f));
				Fx.line(d, tx[i], ty[i], tx[j], ty[j], 6f * (1f - age * 0.6f), Colors.alpha(col, a * 0.85f));
				Fx.line(d, tx[i], ty[i], tx[j], ty[j], 2.5f * (1f - age * 0.6f), Colors.alpha(Colors.lerp(col, 0xFFFFFFFF, whiten), a));
			}
			d.pop();
			drawnFrames++;
		}

		/** Where a point of the held item (item pixel coordinates 0..1) is on screen during a swing. */
		private float[] point(float attack, boolean right, float ix, float iy, int pw, int ph) {
			float i = right ? 1f : -1f;
			float sq = (float) Math.sqrt(attack);
			m.identity();
			m.translate(i * -0.4f * (float) Math.sin(sq * Math.PI), 0.2f * (float) Math.sin(sq * Math.PI * 2), -0.2f * (float) Math.sin(attack * Math.PI));
			m.translate(i * 0.56f, -0.52f, -0.72f);
			float f = (float) Math.sin(attack * attack * Math.PI), g = (float) Math.sin(sq * Math.PI);
			m.rotateY((float) Math.toRadians(i * (45f + f * -20f)));
			m.rotateZ((float) Math.toRadians(i * g * -20f));
			m.rotateX((float) Math.toRadians(g * -80f));
			m.rotateY((float) Math.toRadians(i * -45f));
			// the first-person display of a handheld item
			m.translate(i * 1.13f / 16f, 3.2f / 16f, 1.13f / 16f);
			m.rotateY((float) Math.toRadians(i * -90f));
			m.rotateZ((float) Math.toRadians(i * 25f));
			m.scale(0.68f);
			m.translate(-0.5f, -0.5f, -0.5f);
			m.transformPosition(right ? ix : 1f - ix, iy, 0.5f, v);
			if (v.z > -0.05f) return null;
			float focal = (float) (ph / 2.0 / Math.tan(Math.toRadians(35)));
			float stretch = Fx.stretchX;
			return new float[] {pw / 2f + v.x / -v.z * focal * stretch, ph / 2f - v.y / -v.z * focal};
		}
	}

	// ───────── Glass HUD ─────────
	/** HUD elements sit on frosted glass cards: a light sheen, bright top edge and a soft shadow. */
	public static final class GlassHud extends Module {
		public GlassHud() {
			glassHud = this;
		}
	}

	public static boolean glassHud() {
		return glassHud != null && glassHud.enabled();
	}

	/** One glass card; bg is the element's background colour, its alpha is ignored. */
	public static void glassCard(Draw d, int x, int y, int w, int h, int r, int bg, float opacity) {
		GlassHud m = glassHud;
		float tint = m.f("tint"), frost = m.f("frost");
		if (m.bool("shadow")) Ui.round(d, x - 1, y + 1, w + 2, h + 2, r + 1, Colors.alpha(0xFF000000, 0.22f * opacity));
		Ui.round(d, x, y, w, h, r, Colors.alpha(Colors.lerp(0xFF1A1E28, bg | 0xFF000000, tint), (0.35f + 0.4f * frost) * opacity));
		// a frosted sheen on the upper half, a faint lighter rim and a bright top edge
		int inset = Math.max(1, r / 2);
		if (h > 4) d.gradient(x + inset, y + 1, x + w - inset, y + h / 2, Colors.alpha(0xFFFFFFFF, 0.13f * frost * opacity), 0x00FFFFFF);
		Ui.roundOutline(d, x, y, w, h, r, Colors.alpha(0xFFFFFFFF, 0.18f * opacity));
		d.fill(x + Math.max(2, r), y, x + w - Math.max(2, r), y + 1, Colors.alpha(0xFFFFFFFF, 0.42f * opacity));
	}
}
