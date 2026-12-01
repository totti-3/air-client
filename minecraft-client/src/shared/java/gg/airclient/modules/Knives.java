package gg.airclient.modules;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import gg.airclient.core.Module;
import gg.airclient.track.Combat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Knife models for swords plus first-person knife tricks. Models come from bundled resource
 * packs (one per shape and finish). In first person the knife is drawn from separate parts:
 * the butterfly knife has a blade and two handles that turn around their own pins, so tricks
 * can open, close and fan it. Tricks only move the item you see in your own hand.
 */
public final class Knives {
	public static final String[] MODELS = {"butterfly", "karambit", "bayonet"};
	public static final String[] FINISHES = {"material", "marble", "fade", "doppler", "tiger", "crimson", "damascus", "chrome", "carbon", "night"};
	private static final String[] BUTTERFLY_TRICKS = {"flick", "fan", "twirl", "flip", "spin", "inspect"};
	private static final String[] SOLID_TRICKS = {"spin", "flip", "twirl", "inspect"};
	private static final Set<String> MATERIALS = Set.of("wooden", "stone", "copper", "iron", "golden", "diamond", "netherite");
	/** part names as used by the generated models; "a" is the handle that stays in the hand */
	private static final String[] PARTS = {"a", "blade", "b"};
	// pins of the butterfly knife in model units (side view, y up)
	private static final float PIN_AX = 5.85f, PIN_BX = 8.15f, PIN_Y = 7.0f;

	private static Knife module;
	private static String trick;
	private static long trickStart;
	private static int nextTrick;
	/** self-test only: holds a trick at a fixed point */
	private static float frozenAt = -1f;
	private static long lastDrawn;
	private static Item lastItem;

	// ── hit animations: replace the vanilla swing of the knife in first person ──
	private static final String[] ATTACKS = {"slash", "stab", "chop", "double", "backstab"};
	private static String attack;
	private static long attackStart;
	private static float lastSwing;
	private static int nextAttack;
	private static float frozenAttack = -1f;
	/** when the last hit landed on a target's back */
	private static long behindHitAt;

	private static float attackDuration(String name) {
		return switch (name) {
			case "stab" -> 0.32f;
			case "chop" -> 0.42f;
			case "double" -> 0.5f;
			case "backstab" -> 0.55f;
			default -> 0.34f;
		};
	}

	/** True when Air Client animates the swing of this item itself (the vanilla swing is skipped). */
	public static boolean ownsSwing(InteractionHand hand, ItemStack stack) {
		Knife m = module;
		Minecraft mc = Minecraft.getInstance();
		return m != null && m.enabled() && hand == InteractionHand.MAIN_HAND && mc.player != null && stack.is(ItemTags.SWORDS) && !m.str("hitAnimation").equals("vanilla")
				&& mc.getResourcePackRepository().getSelectedIds().contains(m.desired());
	}

	/** Fed with the vanilla swing progress every frame; a new swing starts a hit animation. */
	public static void swing(float progress) {
		if (progress > 0f && (lastSwing <= 0f || progress < lastSwing - 0.05f) && frozenAttack < 0f) {
			Knife m = module;
			String style = m.str("hitAnimation");
			long now = System.currentTimeMillis();
			if (m.bool("backstabBehind") && now - behindHitAt < 300) attack = "backstab";
			else attack = style.equals("cycle") ? ATTACKS[nextAttack++ % 4] : style;
			attackStart = now;
		}
		lastSwing = progress;
	}

	/** Name of the hit animation that is playing, or null. */
	public static String attacking() {
		return attack;
	}

	/** Self-test: shows a hit animation frozen at t (0..1). */
	public static void freezeAttack(String name, float t) {
		attack = name;
		frozenAttack = t;
	}

	public static void unfreezeAttack() {
		attack = null;
		frozenAttack = -1f;
	}

	/** Hand offset and angles of a hit animation at t: x, y, z, pitch, yaw, roll. */
	private static float[] attackFrame(String name, float t) {
		float x = 0, y = 0, z = 0, pitch = 0, yaw = 0, roll = 0;
		switch (name) {
			case "stab" -> {
				// pull back a little, then thrust straight forward with the tip leading
				float back = ease(seg(t, 0f, 0.2f)), thrust = ease(seg(t, 0.2f, 0.45f)), hold = 1f - back(seg(t, 0.6f, 1f));
				z = (0.15f * back * (1f - thrust) - 0.55f * thrust) * hold;
				x = -0.22f * thrust * hold;
				y = 0.1f * thrust * hold;
				pitch = -85f * Math.max(back * 0.6f, thrust) * hold;
			}
			case "chop" -> {
				// raise over the shoulder, bring it down hard
				float raise = ease(seg(t, 0f, 0.3f)), down = ease(seg(t, 0.3f, 0.55f)), hold = 1f - back(seg(t, 0.7f, 1f));
				y = (0.3f * raise * (1f - down) - 0.3f * down) * hold;
				z = -0.25f * down * hold;
				x = -0.15f * raise * hold;
				pitch = (35f * raise * (1f - down) - 110f * down) * hold;
			}
			case "double" -> {
				// two fast cuts, left and back right
				float env = sin(t * Math.PI), cut = sin(t * Math.PI * 3);
				x = -0.25f * env - 0.3f * cut * env;
				y = 0.05f * env - 0.12f * cut * env;
				z = -0.2f * env;
				roll = 70f * cut * env;
				yaw = 40f * cut * env;
				pitch = -30f * env;
			}
			case "backstab" -> {
				// flip into a reverse grip (blade down), lift, plunge, and flip back
				float flip = ease(seg(t, 0f, 0.25f)), plunge = ease(seg(t, 0.3f, 0.5f)), hold = 1f - ease(seg(t, 0.72f, 1f));
				roll = 180f * flip * hold;
				y = (0.55f * flip - 0.3f * plunge) * hold;
				z = (-0.1f * flip - 0.3f * plunge) * hold;
				x = -0.25f * flip * hold;
				pitch = -40f * plunge * hold;
			}
			default -> { // slash: wind up to the outside, cut across the view
				float wind = ease(seg(t, 0f, 0.2f)), cut = ease(seg(t, 0.15f, 0.6f)), hold = 1f - back(seg(t, 0.65f, 1f));
				float k = wind * hold;
				x = (0.12f * (1f - cut) - 0.5f * cut) * k;
				y = (0.16f * (1f - cut) - 0.22f * cut) * k;
				z = -0.2f * k;
				roll = (-25f * (1f - cut) + 80f * cut) * k;
				yaw = 50f * cut * k;
				pitch = -35f * cut * k;
			}
		}
		return new float[]{x, y, z, pitch, yaw, roll};
	}

	private static final ItemStackRenderState[] states = {new ItemStackRenderState(), new ItemStackRenderState(), new ItemStackRenderState()};
	private static final ItemStack[] stacks = new ItemStack[3];
	private static String stacksFor = "";

	private Knives() {
	}

	public static List<String> packIds() {
		List<String> out = new ArrayList<>();
		for (String m : MODELS) for (String f : FINISHES) out.add("knife_" + m + "_" + f);
		return out;
	}

	private static float duration(String t) {
		return switch (t) {
			case "inspect" -> 2.4f;
			case "fan" -> 1.1f;
			case "open" -> butterfly() ? 0.5f : 0.6f;
			case "spin" -> 0.75f;
			case "flick" -> 0.8f;
			default -> 0.9f;
		};
	}

	private static boolean butterfly() {
		return module != null && module.str("model").equals("butterfly");
	}

	public static void play(String name) {
		String[] list = butterfly() ? BUTTERFLY_TRICKS : SOLID_TRICKS;
		trick = name.equals("cycle") ? list[nextTrick++ % list.length] : name;
		trickStart = System.currentTimeMillis();
		frozenAt = -1f;
	}

	/** Self-test: shows the given trick frozen at t (0..1) until another trick is played. */
	public static void freeze(String name, float t) {
		trick = name;
		frozenAt = t;
	}

	public static void unfreeze() {
		frozenAt = -1f;
		trick = null;
	}

	private static float ease(float t) {
		return t * t * (3f - 2f * t);
	}

	/** 0 before a, 1 after b, linear in between. */
	private static float seg(float t, float a, float b) {
		return Math.max(0f, Math.min(1f, (t - a) / (b - a)));
	}

	/** Overshoots slightly before settling, like a handle hitting its stop. */
	private static float back(float t) {
		float c = 1.9f, u = t - 1f;
		return 1f + (c + 1f) * u * u * u + c * u * u;
	}

	private static float sin(double v) {
		return (float) Math.sin(v);
	}

	/** Where every part is at one moment of a trick. Angles in degrees, hand offsets in blocks. */
	private static final class Frame {
		/** blade around handle A, handle B around the blade (0 = open, 180 = folded) */
		float bladeAngle, handleAngle;
		/** whole knife: turn in the blade plane around a pivot, roll around the long axis, tumble end over end */
		float spin, spinX = 7f, spinY = 3.5f, roll, tumble;
		float handX, handY, handZ, handPitch, handYaw, handRoll;
	}

	private static Frame frame(String name, float t, boolean butterfly) {
		Frame f = new Frame();
		boolean karambit = module != null && module.str("model").equals("karambit");
		float e = ease(t), arc = sin(t * Math.PI);
		switch (name) {
			case "open" -> {
				if (butterfly) {
					// drawn closed, both halves swing out one after the other
					f.bladeAngle = 180f * (1f - back(seg(t, 0f, 0.8f)));
					f.handleAngle = 180f * (1f - back(seg(t, 0.2f, 1f)));
					f.handRoll = -10f * arc;
				} else if (karambit) {
					// comes up from below spinning twice around the finger ring and snaps into the grip
					f.spin = -720f * (1f - back(seg(t, 0f, 0.9f)));
					f.handY = -0.25f * (1f - ease(seg(t, 0f, 0.5f)));
				} else {
					// tossed up from the hip, one turn end over end, caught by the grip
					f.tumble = -360f * ease(seg(t, 0.1f, 0.85f));
					f.handY = -0.3f * (1f - ease(seg(t, 0f, 0.35f))) + 0.12f * sin(seg(t, 0.25f, 0.9f) * Math.PI);
					f.handRoll = 8f * sin(seg(t, 0.8f, 1f) * Math.PI);
				}
			}
			case "flick" -> {
				if (butterfly) {
					// the blade goes once around the held handle, the free handle trails behind it
					f.bladeAngle = 360f * ease(seg(t, 0f, 0.85f));
					f.handleAngle = -150f * sin(seg(t, 0f, 0.9f) * Math.PI) + 16f * sin(seg(t, 0.85f, 1f) * Math.PI);
					f.handRoll = 12f * sin(t * Math.PI * 2);
				} else {
					f.spin = -360f * e;
					f.handY = 0.04f * arc;
				}
			}
			case "fan" -> {
				if (butterfly) {
					// fold the free handle onto the blade, spin both twice around the held handle, unfold
					f.handleAngle = 180f * ease(seg(t, 0f, 0.15f)) * (1f - ease(seg(t, 0.85f, 1f)));
					f.bladeAngle = 720f * ease(seg(t, 0.05f, 0.95f));
					f.handY = 0.05f * arc;
					f.handRoll = -8f * arc;
				} else {
					f.spin = 1080f * e;
					f.handY = 0.06f * arc;
				}
			}
			case "twirl" -> {
				// roll around the long axis; the butterfly knife closes halfway and opens again
				f.roll = (butterfly ? 360f : 1080f) * e;
				if (butterfly) {
					float close = arc * arc;
					f.bladeAngle = 180f * close;
					f.handleAngle = 180f * close;
				}
				f.handY = 0.08f * arc;
				f.handRoll = 14f * sin(t * Math.PI * 4) * (1f - t);
			}
			case "flip" -> {
				// toss: up in an arc while tumbling end over end, closed in the air
				f.handY = 0.42f * arc;
				f.handZ = -0.12f * arc;
				f.tumble = -720f * e;
				if (butterfly) {
					float closed = ease(seg(t, 0f, 0.15f)) * (1f - ease(seg(t, 0.8f, 1f)));
					f.bladeAngle = 180f * closed;
					f.handleAngle = 180f * closed;
				}
			}
			case "inspect" -> {
				// bring it up and turn it slowly so the finish catches the light
				float k = ease(Math.min(Math.min(1f, t / 0.18f), Math.min(1f, (1f - t) / 0.18f)));
				f.handX = -0.22f * k;
				f.handY = 0.16f * k;
				f.handZ = 0.1f * k;
				f.handYaw = 55f * k + 40f * sin(t * Math.PI * 2) * k;
				f.handRoll = 28f * k;
				f.handPitch = 18f * sin(t * Math.PI * 3) * k;
				if (butterfly) {
					f.bladeAngle = 180f * ease(seg(t, 0.25f, 0.42f)) * (1f - back(seg(t, 0.6f, 0.8f)));
					f.handleAngle = 180f * ease(seg(t, 0.3f, 0.47f)) * (1f - back(seg(t, 0.55f, 0.75f)));
				} else if (karambit) {
					// a fast double spin around the finger in the middle of the look
					f.spin = 720f * ease(seg(t, 0.42f, 0.62f));
				} else {
					// a flip in the air and catch, then the slow turn goes on
					f.tumble = -360f * ease(seg(t, 0.45f, 0.65f));
					f.handY += 0.18f * sin(seg(t, 0.45f, 0.65f) * Math.PI);
				}
			}
			default -> { // spin: turn in the blade plane (karambit: around the finger ring)
				if (butterfly) {
					f.roll = 720f * e;
					f.handleAngle = 30f * arc;
					f.bladeAngle = -30f * arc;
				} else {
					f.spin = 720f * e;
				}
				f.handY = 0.05f * arc;
			}
		}
		return f;
	}

	private static void turn(PoseStack pose, Axis axis, float degrees, float x, float y, float z) {
		if (degrees == 0f) return;
		pose.translate((x - 8f) / 16f, (y - 8f) / 16f, (z - 8f) / 16f);
		gg.airclient.compat.Compat.rotate(pose, axis, degrees);
		pose.translate(-(x - 8f) / 16f, -(y - 8f) / 16f, -(z - 8f) / 16f);
	}

	/** Resolves the part models for the sword in the hand (cheap; done per frame so resource reloads are picked up). */
	private static void resolve(Minecraft mc, ItemStack sword, int parts) {
		String material = BuiltInRegistries.ITEM.getKey(sword.getItem()).getPath().replace("_sword", "");
		if (!MATERIALS.contains(material)) material = "iron";
		if (!material.equals(stacksFor)) {
			for (int i = 0; i < PARTS.length; i++) {
				stacks[i] = new ItemStack(Items.STICK);
				stacks[i].set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("airclient", "knife_" + PARTS[i] + "_" + material));
			}
			stacksFor = material;
		}
		for (int i = 0; i < PARTS.length; i++) {
			if (parts == 1 && i != 1) continue;
			mc.getItemModelResolver().updateForLiving(states[i], stacks[i], ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, mc.player);
		}
	}

	/** True when the stack is a knife this module draws itself for the local player. */
	public static boolean active(ItemStack stack) {
		Knife m = module;
		Minecraft mc = Minecraft.getInstance();
		// the part models only exist once the selected knife pack is loaded
		return m != null && m.enabled() && mc.player != null && stack.is(ItemTags.SWORDS) && mc.getResourcePackRepository().getSelectedIds().contains(m.desired());
	}

	/** Progress 0..1 of the playing hit animation, or -1. */
	private static float attackT(long now) {
		if (attack == null) return -1f;
		float t = frozenAttack >= 0f ? frozenAttack : (now - attackStart) / 1000f / attackDuration(attack) * Math.max(0.5f, module.f("hitSpeed"));
		if (t >= 1f) {
			attack = null;
			return -1f;
		}
		return t;
	}

	/** Progress 0..1 of the playing trick, or -1. */
	private static float trickT(long now) {
		if (trick == null) return -1f;
		float t = frozenAt >= 0f ? frozenAt : (now - trickStart) / 1000f / duration(trick);
		if (t >= 1f) {
			trick = null;
			return -1f;
		}
		return t;
	}

	/** Once per frame, in any camera: a new swing of the knife starts a hit animation. */
	public static void frameTick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		if (!ownsSwing(InteractionHand.MAIN_HAND, mc.player.getMainHandItem())) {
			lastSwing = 0f;
			return;
		}
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		swing(gg.airclient.compat.Compat.swinging(mc.player) ? Math.max(0.01f, gg.airclient.compat.Compat.swingProgress(mc.player, partial)) : 0f);
	}

	/** Where the parts are this frame; also starts the flick-open when the knife is drawn. */
	private static Frame prepare(Minecraft mc, Knife m, ItemStack stack, long now, boolean firstPerson) {
		boolean butterfly = butterfly();
		// drawn again after a pause or with another sword: the butterfly knife flicks open
		if (frozenAt < 0f && m.bool("openOnEquip") && (now - lastDrawn > 250 || stack.getItem() != lastItem)) {
			trick = "open";
			trickStart = now;
		}
		lastDrawn = now;
		lastItem = stack.getItem();

		float t = trickT(now);
		Frame f = t >= 0f ? frame(trick, t, butterfly) : new Frame();
		if (t < 0f && firstPerson && m.bool("idleSway")) {
			double s = now / 1000.0;
			f.handY += 0.008f * (float) Math.sin(s * 1.7);
			f.handX += 0.005f * (float) Math.sin(s * 0.9);
			f.handRoll += 1.6f * (float) Math.sin(s * 1.1);
		}
		if (butterfly) {
			// the parts swing towards the middle of the screen
			f.bladeAngle = -f.bladeAngle;
			f.handleAngle = -f.handleAngle;
			if (firstPerson && t >= 0f && !trick.equals("inspect")) {
				// the knife comes up so the handles are in view
				float lift = ease(Math.min(1f, Math.min(t / 0.15f, (1f - t) / 0.15f)));
				f.handX -= 0.3f * lift;
				f.handY += 0.24f * lift;
				f.handZ -= 0.08f * lift;
			}
		} else if (firstPerson && t >= 0f && !trick.equals("inspect") && !trick.equals("open")) {
			// the solid knives come up into view for their tricks as well
			float lift = ease(Math.min(1f, Math.min(t / 0.15f, (1f - t) / 0.15f)));
			// further out and turned towards you, so a spin in the blade plane passes in front of the camera, not through it
			f.handX -= 0.3f * lift;
			f.handY += 0.16f * lift;
			f.handZ -= 0.3f * lift;
			f.handYaw += 50f * lift;
			// the karambit turns around its ring at the bottom, so it has to come up higher to stay in view
			if (m.str("model").equals("karambit")) {
				f.handY += 0.42f * lift;
				f.handX -= 0.16f * lift;
			} else {
				// the bayonet turns around its grip; a little higher keeps the blade on screen
				f.handY += 0.3f * lift;
				f.handX -= 0.12f * lift;
			}
		}
		if (!butterfly && m.str("model").equals("karambit")) {
			// the karambit spins around its finger ring
			f.spinX = 6.25f;
			f.spinY = 2.25f;
		}
		resolve(mc, stack, butterfly ? 3 : 1);
		return f;
	}

	/** One part, moved sideways (model units) and made thinner (the generated parts are one unit thick). */
	private static void part(PoseStack pose, ItemStackRenderState state, float z, float thickness, SubmitNodeCollector collector, int light, int overlay, int outline) {
		pose.pushPose();
		pose.translate(0f, 0f, z / 16f);
		pose.scale(1f, 1f, thickness);
		state.submit(pose, collector, light, overlay, outline);
		pose.popPose();
	}

	/** Draws the parts in model space; the part models carry no transform of their own. */
	private static void parts(PoseStack pose, Frame f, SubmitNodeCollector collector, int light, int overlay, int outline) {
		turn(pose, Axis.ZP, f.spin, f.spinX, f.spinY, 8f);
		turn(pose, Axis.YP, f.roll, 7f, 8f, 8f);
		turn(pose, Axis.XP, f.tumble, 7f, 7.5f, 8f);
		if (butterfly()) {
			// the two handles lie on either side of the blade, so folding never makes them overlap
			part(pose, states[0], -0.55f, 0.85f, collector, light, overlay, outline);
			turn(pose, Axis.ZP, f.bladeAngle, PIN_AX, PIN_Y, 8f);
			part(pose, states[1], 0f, 0.5f, collector, light, overlay, outline);
			turn(pose, Axis.ZP, f.handleAngle, PIN_BX, PIN_Y, 8f);
			part(pose, states[2], 0.55f, 0.85f, collector, light, overlay, outline);
		} else {
			part(pose, states[1], 0f, 0.7f, collector, light, overlay, outline);
		}
	}

	/**
	 * Draws the main-hand sword in first person from its parts. Called instead of the normal item
	 * submit; returns false when the item is not a knife and the game should draw it as usual.
	 */
	public static boolean submit(PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline, InteractionHand hand, ItemStack stack) {
		Minecraft mc = Minecraft.getInstance();
		if (hand != InteractionHand.MAIN_HAND || !active(stack)) return false;
		long now = System.currentTimeMillis();
		Frame f = prepare(mc, module, stack, now, true);
		float side = mc.player.getMainArm() == HumanoidArm.RIGHT ? 1f : -1f;
		pose.pushPose();
		float hit = attackT(now);
		if (hit >= 0f) {
			float[] a = attackFrame(attack, hit);
			pose.translate(side * a[0], a[1], a[2]);
			gg.airclient.compat.Compat.rotate(pose, Axis.YP, side * a[4]);
			gg.airclient.compat.Compat.rotate(pose, Axis.ZP, side * a[5]);
			// positive values tip the blade away from the camera
			gg.airclient.compat.Compat.rotate(pose, Axis.XP, -a[3]);
		}
		pose.translate(side * f.handX, f.handY, f.handZ);
		gg.airclient.compat.Compat.rotate(pose, Axis.YP, side * f.handYaw);
		gg.airclient.compat.Compat.rotate(pose, Axis.ZP, side * f.handRoll);
		gg.airclient.compat.Compat.rotate(pose, Axis.XP, f.handPitch);
		// the first-person display transform of the knife model
		pose.translate(side * 1.13f / 16f, 2.4f / 16f, 1.13f / 16f);
		gg.airclient.compat.Compat.rotate(pose, Axis.YP, -90f);
		gg.airclient.compat.Compat.rotate(pose, Axis.ZP, 25f);
		pose.scale(1.25f, 1.25f, 1.25f);
		parts(pose, f, collector, light, overlay, outline);
		pose.popPose();
		return true;
	}

	// ── third person ──
	/** how far the blade leans forward from the fist when the knife is simply held */
	private static final float HOLD_TILT = -10f;
	/** self-test only: overrides the hold angle to check the grip from the side */
	public static float debugTilt = Float.NaN;

	/** The spot of the model the fist closes around, in model units. */
	private static float[] grip() {
		return switch (module.str("model")) {
			case "karambit" -> new float[]{6.25f, 6.4f, 8f};
			case "bayonet" -> new float[]{7f, 3.4f, 8f};
			default -> new float[]{7f, 3.9f, 8f};
		};
	}

	/**
	 * Main arm in third person during a hit animation: arm angles in radians (x, y, z; y and z for a
	 * right arm), extra lean of the knife in degrees, and how strongly the pose replaces the vanilla one.
	 */
	private static float[] thirdFrame(String name, float t) {
		float x = 0, y = 0, z = 0, lean = 0;
		switch (name) {
			case "stab" -> {
				float back = ease(seg(t, 0f, 0.2f)), thrust = ease(seg(t, 0.2f, 0.45f));
				x = 0.6f * back * (1f - thrust) - 1.5f * thrust;
				y = -0.15f * thrust;
				lean = STAB_LEAN * Math.max(back * 0.5f, thrust);
			}
			case "chop" -> {
				float raise = ease(seg(t, 0f, 0.3f)), down = ease(seg(t, 0.3f, 0.55f));
				x = -2.9f * raise * (1f - down) - 0.9f * down;
			}
			case "double" -> {
				float cut = sin(t * Math.PI * 3);
				x = -1.4f;
				y = -0.2f - 0.7f * cut;
			}
			case "backstab" -> {
				// reverse grip: the knife turns over in the fist, the arm goes up and comes down
				float flip = ease(seg(t, 0f, 0.25f)), plunge = ease(seg(t, 0.3f, 0.5f));
				x = -2.7f * flip * (1f - plunge) - 1.1f * plunge;
				y = -0.2f * flip;
				lean = 180f * flip;
			}
			default -> { // slash: from high outside across the body
				float cut = ease(seg(t, 0.15f, 0.6f));
				x = -2.0f + 1.2f * cut;
				y = 0.5f - 1.4f * cut;
			}
		}
		float weight = ease(Math.min(seg(t, 0f, 0.12f), 1f - seg(t, 0.75f, 1f)));
		return new float[]{x, y, z, lean * weight, weight};
	}

	/** lean that puts the blade in line with the arm for a thrust */
	private static final float STAB_LEAN = 95f;

	/**
	 * Draws your own knife in third person: gripped around the handle instead of at its end, in parts,
	 * with tricks and hit animations. Returns false for anything else (other players, other items).
	 */
	public static boolean submitThird(PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline, HumanoidArm arm, int entityId, ItemStack stack) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || entityId != mc.player.getId() || arm != mc.player.getMainArm() || !active(stack)) return false;
		long now = System.currentTimeMillis();
		Frame f = prepare(mc, module, stack, now, false);
		float hit = attackT(now);
		float lean = hit >= 0f ? thirdFrame(attack, hit)[3] : 0f;
		float[] g = grip();
		pose.pushPose();
		gg.airclient.compat.Compat.rotate(pose, Axis.YP, -90f);
		gg.airclient.compat.Compat.rotate(pose, Axis.ZP, (Float.isNaN(debugTilt) ? HOLD_TILT : debugTilt) + lean);
		pose.scale(0.95f, 0.95f, 0.95f);
		// the grip point of the model sits in the fist
		pose.translate(-(g[0] - 8f) / 16f, -(g[1] - 8f) / 16f, -(g[2] - 8f) / 16f);
		parts(pose, f, collector, light, overlay, outline);
		pose.popPose();
		return true;
	}

	/** Poses the main arm of your own player model for hit animations and tricks (third person). */
	public static void applyArm(net.minecraft.client.model.player.PlayerModel model, net.minecraft.client.renderer.entity.state.AvatarRenderState state) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || state.id != mc.player.getId() || !active(mc.player.getMainHandItem())) return;
		boolean right = mc.player.getMainArm() == HumanoidArm.RIGHT;
		net.minecraft.client.model.geom.ModelPart part = right ? model.rightArm : model.leftArm;
		float side = right ? 1f : -1f;
		long now = System.currentTimeMillis();
		if (attack != null) {
			float t = frozenAttack >= 0f ? frozenAttack : (now - attackStart) / 1000f / attackDuration(attack) * Math.max(0.5f, module.f("hitSpeed"));
			if (t < 1f) {
				float[] a = thirdFrame(attack, t);
				float k = a[4];
				part.xRot += (a[0] - part.xRot) * k;
				part.yRot += (side * a[1] - part.yRot) * k;
				part.zRot += (side * a[2] - part.zRot) * k;
				return;
			}
		}
		if (trick != null && !trick.equals("open")) {
			float t = frozenAt >= 0f ? frozenAt : (now - trickStart) / 1000f / duration(trick);
			if (t < 1f) {
				// forearm up in front of the body, so the trick can be seen
				float lift = ease(Math.min(1f, Math.min(t / 0.15f, (1f - t) / 0.15f)));
				part.xRot += (-1.15f - part.xRot) * lift;
				part.yRot += (side * -0.35f - part.yRot) * lift;
			}
		}
	}

	public static final class Knife extends Module implements Combat.Listener {
		public Knife() {
			module = this;
		}

		String desired() {
			return "airclient:knife_" + str("model") + "_" + str("finish");
		}

		/** Selects the pack for the chosen model and finish and drops every other knife pack. */
		private void select(String want) {
			var repo = mc.getResourcePackRepository();
			repo.reload();
			boolean changed = false;
			for (String id : packIds()) {
				String full = "airclient:" + id;
				if (!full.equals(want) && repo.getSelectedIds().contains(full)) changed |= repo.removePack(full);
			}
			if (want != null) {
				if (!repo.getAvailableIds().contains(want)) System.err.println("[AirClient] knife pack " + want + " is not available");
				else changed |= repo.addPack(want);
			}
			// resources are only reloaded when the selection really changed
			// no reload while the game is closing: it races with the shutdown of the font engine
			if (changed && !gg.airclient.AirClient.stopping()) mc.options.updateResourcePacks(repo);
		}

		@Override
		protected void onEnable() {
			select(desired());
		}

		@Override
		protected void onSettingsChanged() {
			if (enabled()) select(desired());
		}

		@Override
		protected void onDisable() {
			select(null);
		}

		@Override
		public boolean handlesKeyPress() {
			return true;
		}

		/** The module key plays a trick instead of toggling the module. */
		@Override
		public boolean onKey() {
			if (enabled()) play(str("trick"));
			return true;
		}

		/** Remembers a hit that landed on the back of the target, for the backstab animation. */
		@Override
		public void onHit(Combat.Hit hit) {
			if (hit.target == null || mc.player == null) return;
			double yaw = Math.toRadians(hit.target.yBodyRot);
			double faceX = -Math.sin(yaw), faceZ = Math.cos(yaw);
			double dx = mc.player.getX() - hit.target.getX(), dz = mc.player.getZ() - hit.target.getZ();
			double len = Math.sqrt(dx * dx + dz * dz);
			// the target looks away from us
			if (len > 0.01 && (faceX * dx + faceZ * dz) / len < -0.35) behindHitAt = System.currentTimeMillis();
		}

		@Override
		public void onKill(LivingEntity target, Vec3 pos) {
			if (bool("trickOnKill")) play("flip");
		}
	}
}
