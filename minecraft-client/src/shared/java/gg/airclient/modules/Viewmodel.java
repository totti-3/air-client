package gg.airclient.modules;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import gg.airclient.AirClient;
import gg.airclient.core.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * First-person hand and item appearance: Viewmodel, Low Shield, Low Axe, Small Sword, Totem Size,
 * Swing Speed and Camera Motion. All of it is drawing only - reach, cooldown and hits are untouched.
 */
public final class Viewmodel {
	private Viewmodel() {
	}

	public static final class Hands extends Module {
	}

	public static final class LowShield extends Module {
	}

	public static final class LowAxe extends Module {
	}

	public static final class SmallSword extends Module {
	}

	public static final class TotemSize extends Module {
	}

	public static final class SwingSpeed extends Module {
	}

	public static final class HandAnimations extends Module {
	}

	public static final class LowFire extends Module {
	}

	private static Module hands, lowShield, lowAxe, smallSword, totemSize, swingSpeed, handAnimations, lowFire;
	private static SwordInspect swordInspect;
	private static CameraMotion cameraMotion;

	private static boolean resolve() {
		if (hands != null) return true;
		if (AirClient.modules() == null) return false;
		hands = AirClient.modules().get("viewmodel");
		lowShield = AirClient.modules().get("low-shield");
		lowAxe = AirClient.modules().get("low-axe");
		smallSword = AirClient.modules().get("small-sword");
		totemSize = AirClient.modules().get("totem-size");
		swingSpeed = AirClient.modules().get("swing-speed");
		cameraMotion = AirClient.modules().get(CameraMotion.class);
		handAnimations = AirClient.modules().get("hand-animations");
		lowFire = AirClient.modules().get("low-fire");
		swordInspect = AirClient.modules().get(SwordInspect.class);
		return true;
	}

	private static int sign(InteractionHand hand) {
		Minecraft mc = Minecraft.getInstance();
		boolean right = mc.player == null || mc.player.getMainArm() == HumanoidArm.RIGHT;
		if (hand == InteractionHand.OFF_HAND) right = !right;
		return right ? 1 : -1;
	}

	/** Moves the whole arm and item; called right after the renderer pushed its pose for one hand. */
	public static void hands(PoseStack pose, InteractionHand hand, ItemStack stack) {
		if (!resolve()) return;
		int sign = sign(hand);
		if (hands.enabled()) {
			String p = hand == InteractionHand.MAIN_HAND || hands.bool("linked") ? "main" : "off";
			pose.translate(sign * hands.f(p + "X"), hands.f(p + "Y"), -hands.f(p + "Z"));
			float pitch = hands.f(p + "Pitch"), yaw = hands.f(p + "Yaw"), roll = hands.f(p + "Roll");
			if (pitch != 0f) gg.airclient.compat.Compat.rotate(pose, Axis.XP, pitch);
			if (yaw != 0f) gg.airclient.compat.Compat.rotate(pose, Axis.YP, sign * yaw);
			if (roll != 0f) gg.airclient.compat.Compat.rotate(pose, Axis.ZP, sign * roll);
		}
		if (handAnimations.enabled() && handAnimations.bool("idleSway")) {
			double t = System.nanoTime() / 1e9;
			float a = 0.006f * handAnimations.f("swayAmount");
			pose.translate(sign * (float) Math.sin(t * 0.9) * a, (float) Math.sin(t * 1.8) * a * 0.8f, 0f);
		}
		if (lowShield.enabled() && stack.is(Items.SHIELD)) pose.translate(0f, -lowShield.f("amount"), 0f);
		if (lowAxe.enabled() && stack.is(ItemTags.AXES)) pose.translate(0f, -lowAxe.f("amount"), 0f);
	}

	/** Scales the item around its own middle; called right before the held item is drawn. */
	public static void item(PoseStack pose, InteractionHand hand, ItemStack stack) {
		if (!resolve()) return;
		float s = 1f;
		if (hands.enabled()) s *= hands.f((hand == InteractionHand.MAIN_HAND || hands.bool("linked") ? "main" : "off") + "Scale");
		if (smallSword.enabled() && stack.is(ItemTags.SWORDS)) s *= smallSword.f("scale");
		if (totemSize.enabled() && stack.is(Items.TOTEM_OF_UNDYING)) s *= totemSize.f("scale");
		if (s != 1f && s > 0.01f) pose.scale(s, s, s);
		if (hand == InteractionHand.MAIN_HAND && swordInspect.playing()) swordInspect.apply(pose);
	}

	/** Hand Animations: how far the hand dips when switching items or after an attack (1 = vanilla). */
	public static float equip(float vanilla) {
		if (!resolve() || !handAnimations.enabled()) return vanilla;
		return Math.min(1f, vanilla * handAnimations.f("equipDip"));
	}

	/** Low Fire: how far the burning overlay is moved down, in screen units. */
	public static float fireOffset() {
		return resolve() && lowFire.enabled() ? lowFire.f("amount") : 0f;
	}

	/** Sword Inspect: turns the held sword for a moment. Drawing only. */
	public static final class SwordInspect extends Module {
		private long started;
		private int slot;
		private boolean playing;
		/** set by the self-test: a fixed point of the animation */
		public float debugT = -1f;

		@Override
		public boolean handlesKeyPress() {
			return true;
		}

		@Override
		public boolean onKey() {
			if (!enabled() || mc.player == null) return true;
			ItemStack held = mc.player.getMainHandItem();
			if (!held.is(ItemTags.SWORDS) || Knives.active(held)) return true;
			start();
			return true;
		}

		public void start() {
			started = System.nanoTime();
			slot = mc.player.getInventory().getSelectedSlot();
			playing = true;
		}

		private float t() {
			if (debugT >= 0f) return debugT;
			return (System.nanoTime() - started) / 1e9f / Math.max(0.2f, f("seconds"));
		}

		boolean playing() {
			if (debugT >= 0f) return enabled();
			if (!playing || !enabled() || mc.player == null) return false;
			ItemStack held = mc.player.getMainHandItem();
			if (t() >= 1f || gg.airclient.compat.Compat.swinging(mc.player) || mc.player.isUsingItem() || mc.player.getInventory().getSelectedSlot() != slot || !held.is(ItemTags.SWORDS) || Knives.active(held)) {
				playing = false;
				return false;
			}
			return true;
		}

		private static float smooth(float a, float b, float x) {
			float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
			return t * t * (3f - 2f * t);
		}

		void apply(PoseStack pose) {
			float t = t();
			float k = smooth(0f, 0.18f, t) * (1f - smooth(0.82f, 1f, t));
			// bring the blade a little towards the middle of the screen while it is shown
			pose.translate(-0.12f * k, 0.06f * k, 0.05f * k);
			switch (str("style")) {
				case "flip" -> {
					gg.airclient.compat.Compat.rotate(pose, Axis.ZP, 25f * k);
					gg.airclient.compat.Compat.rotate(pose, Axis.YP, 360f * smooth(0.15f, 0.85f, t));
				}
				case "spin" -> {
					gg.airclient.compat.Compat.rotate(pose, Axis.YP, -60f * k);
					gg.airclient.compat.Compat.rotate(pose, Axis.ZP, 360f * smooth(0.12f, 0.88f, t));
				}
				default -> {
					// turn the flat of the blade towards you, look at both sides
					gg.airclient.compat.Compat.rotate(pose, Axis.YP, -75f * k + 150f * k * smooth(0.35f, 0.65f, t));
					gg.airclient.compat.Compat.rotate(pose, Axis.ZP, 18f * k + (float) Math.sin(t * Math.PI * 4) * 4f * k);
				}
			}
		}
	}

	private static final float[] lastSwing = new float[2];
	private static final long[] swingStart = new long[2];
	private static final boolean[] swinging = new boolean[2];
	/** length of the vanilla swing animation in seconds (6 ticks) */
	private static final float SWING_SECONDS = 0.3f;

	/**
	 * Swing Speed: replays the first-person swing on an own clock. `vanilla` is the game's swing progress
	 * (0..1), which only tells us when a swing starts.
	 */
	public static float swing(InteractionHand hand, ItemStack stack, float vanilla) {
		if (!resolve() || !swingSpeed.enabled() || Knives.ownsSwing(hand, stack)) return vanilla;
		int i = hand.ordinal();
		long now = System.nanoTime();
		if (vanilla > 0f && (lastSwing[i] <= 0f || vanilla < lastSwing[i] - 0.15f)) {
			swingStart[i] = now;
			swinging[i] = true;
		}
		lastSwing[i] = vanilla;
		if (!swinging[i]) return 0f;
		float speed = Math.max(0.1f, swingSpeed.f("speed"));
		float own = (now - swingStart[i]) / 1e9f / (SWING_SECONDS / speed);
		if (own >= 1f) {
			swinging[i] = false;
			return 0f;
		}
		return own;
	}

	/** Camera Motion: a damped spring that dips the first-person camera on landing and lifts it on take-off. */
	public static final class CameraMotion extends Module {
		private float offset, velocity;
		private long lastNanos;
		private boolean wasOnGround = true;
		private double lastFallSpeed;

		@Override
		public void tick() {
			if (mc.player == null) return;
			boolean ground = mc.player.onGround();
			double vy = mc.player.getY() - mc.player.yo;
			if (ground && !wasOnGround) {
				// harder landings push the camera down further
				velocity -= (float) Math.min(1.2, Math.max(0.12, -lastFallSpeed)) * 2.6f * f("landBounce");
			} else if (!ground && wasOnGround && vy > 0.05) {
				velocity += 0.55f * f("jumpDip");
			}
			if (!ground) lastFallSpeed = vy;
			wasOnGround = ground;
		}

		@Override
		protected void onDisable() {
			offset = 0f;
			velocity = 0f;
		}

		private float advance() {
			long now = System.nanoTime();
			float dt = lastNanos == 0 ? 0f : Math.min(0.05f, (now - lastNanos) / 1e9f);
			lastNanos = now;
			if (mc.isPaused()) return offset;
			float k = 170f * f("stiffness"), c = 2f * (float) Math.sqrt(k) * 0.55f;
			// small fixed steps keep the spring stable at low frame rates
			for (float left = dt; left > 0f; left -= 0.004f) {
				float h = Math.min(0.004f, left);
				velocity += (-k * offset - c * velocity) * h;
				offset += velocity * h;
			}
			offset = Math.max(-0.6f, Math.min(0.3f, offset));
			return offset;
		}
	}

	/** Vertical camera offset in blocks for this frame; 0 when Camera Motion is off or not in first person. */
	public static float cameraOffset() {
		if (!resolve() || !cameraMotion.enabled()) return 0f;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !mc.options.getCameraType().isFirstPerson()) return 0f;
		return cameraMotion.advance();
	}
}
