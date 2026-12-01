package gg.airclient.modules;

import com.google.gson.JsonObject;
import gg.airclient.AirClient;
import gg.airclient.core.Module;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Emotes: short poses and animations for your own player model. They are applied to the model
 * after vanilla has posed it, so they are purely visual and local.
 */
public final class Emotes {
	/** Every emote in wheel order: id, label. */
	public static final String[][] LIST = {{"wave", "Wave"}, {"dab", "Dab"}, {"clap", "Clap"}, {"salute", "Salute"}, {"tpose", "T-Pose"}, {"jacks", "Jumping Jacks"}, {"dance", "Dance"},
			{"shrug", "Shrug"}, {"facepalm", "Facepalm"}, {"point", "Point"}, {"bow", "Bow"}, {"cheer", "Cheer"}, {"floss", "Floss"}, {"flex", "Flex"}, {"zombie", "Zombie"},
			{"headbang", "Headbang"}, {"guitar", "Air Guitar"}, {"think", "Think"}, {"robot", "Robot"}, {"disco", "Disco"}};
	public static final Set<String> FREE = Arrays.stream(LIST).map(e -> e[0]).collect(Collectors.toUnmodifiableSet());
	private static String playing;
	private static long startedAt;
	private static float duration;
	private static float speed = 1f;

	private Emotes() {
	}

	public static boolean playing() {
		if (playing != null && (System.currentTimeMillis() - startedAt) / 1000f > duration) playing = null;
		return playing != null;
	}

	public static void play(String emote, float seconds, float animationSpeed) {
		if (!FREE.contains(emote)) return;
		playing = emote;
		startedAt = System.currentTimeMillis();
		duration = seconds;
		speed = animationSpeed;
	}

	public static void stop() {
		playing = null;
	}

	/** The emote equipped on the Cosmetics page, "wave" when none is. */
	public static String equipped() {
		JsonObject state = AirClient.config().cosmetics();
		if (state.has("equipped") && state.getAsJsonObject("equipped").has("emote")) {
			String id = state.getAsJsonObject("equipped").get("emote").getAsString();
			if (id.startsWith("emote-") && FREE.contains(id.substring(6))) return id.substring(6);
		}
		return "wave";
	}

	private static void arm(ModelPart part, float x, float y, float z) {
		part.xRot = x;
		part.yRot = y;
		part.zRot = z;
	}

	private static float sin(float v) {
		return (float) Math.sin(v);
	}

	/** Called from the player model mixin after vanilla posed the model. */
	public static void apply(PlayerModel model, AvatarRenderState state) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || state.id != mc.player.getId() || !playing()) return;
		float elapsed = (System.currentTimeMillis() - startedAt) / 1000f;
		float t = elapsed * speed;
		// ease in and out so the pose does not snap
		float k = Math.max(0f, Math.min(1f, Math.min(elapsed / 0.25f, (duration - elapsed) / 0.25f)));
		ModelPart head = model.head, body = model.body, ra = model.rightArm, la = model.leftArm, rl = model.rightLeg, ll = model.leftLeg;
		ModelPart[] parts = {head, body, ra, la, rl, ll};
		float[] before = new float[parts.length * 6];
		for (int i = 0; i < parts.length; i++) {
			ModelPart p = parts[i];
			before[i * 6] = p.xRot;
			before[i * 6 + 1] = p.yRot;
			before[i * 6 + 2] = p.zRot;
			before[i * 6 + 3] = p.x;
			before[i * 6 + 4] = p.y;
			before[i * 6 + 5] = p.z;
		}
		switch (playing) {
			case "wave" -> {
				arm(ra, 0f, 0f, 2.45f + 0.35f * sin(t * 9f));
				head.zRot = 0.08f;
			}
			case "dab" -> {
				arm(ra, -1.75f, -0.95f, 0f);
				arm(la, 0f, 0f, -1.95f);
				head.xRot = 0.55f;
				head.yRot = 0.6f;
			}
			case "clap" -> {
				float c = 0.45f + 0.22f * sin(t * 15f);
				arm(ra, -1.35f, -c, 0f);
				arm(la, -1.35f, c, 0f);
			}
			case "salute" -> {
				arm(ra, -2.35f, -0.55f, 0.15f);
				head.xRot = -0.1f;
			}
			case "tpose" -> {
				arm(ra, 0f, 0f, 1.5708f);
				arm(la, 0f, 0f, -1.5708f);
			}
			case "jacks" -> {
				float j = 0.5f + 0.5f * sin(t * 8f);
				arm(ra, 0f, 0f, 0.4f + 2.3f * j);
				arm(la, 0f, 0f, -0.4f - 2.3f * j);
				rl.zRot = 0.35f * j;
				ll.zRot = -0.35f * j;
			}
			case "shrug" -> {
				float up = 0.5f + 0.5f * sin(t * 5f);
				arm(ra, -0.35f, 0f, 0.75f);
				arm(la, -0.35f, 0f, -0.75f);
				ra.y -= 1.6f * up;
				la.y -= 1.6f * up;
				head.zRot = 0.16f;
				head.xRot = -0.08f;
			}
			case "facepalm" -> {
				arm(ra, -2.25f, -0.8f, 0f);
				head.xRot = 0.5f;
				head.yRot = 0.12f * sin(t * 4f);
			}
			case "point" -> {
				arm(ra, -1.5708f + 0.05f * sin(t * 6f), -0.12f, 0f);
				arm(la, 0f, 0f, -0.3f);
				head.xRot = -0.05f;
			}
			case "bow" -> {
				// the crouch geometry of the vanilla model, driven slowly down and up
				float b = 0.5f - 0.5f * (float) Math.cos(Math.min(t, 3.2f) / 3.2f * Math.PI * 2);
				body.xRot = 0.5f * b;
				body.y += 3.2f * b;
				head.y += 4.2f * b;
				head.xRot = 0.55f * b;
				arm(ra, -0.7f * b, -0.7f * b, 0f);
				arm(la, 0.4f * b, 0f, 0f);
				ra.y += 3.2f * b;
				la.y += 3.2f * b;
				rl.z += 4f * b;
				ll.z += 4f * b;
				rl.y += 0.2f * b;
				ll.y += 0.2f * b;
			}
			case "cheer" -> {
				float p = sin(t * 11f);
				arm(ra, -2.85f + 0.22f * p, 0f, 0.28f);
				arm(la, -2.85f - 0.22f * p, 0f, -0.28f);
				head.xRot = -0.25f;
				rl.xRot = 0.12f * p;
				ll.xRot = -0.12f * p;
			}
			case "floss" -> {
				float sw = sin(t * 9f), front = (float) Math.cos(t * 4.5f) > 0 ? 1f : -1f;
				arm(ra, 0.55f * front, 0f, 0.3f + 0.55f * sw);
				arm(la, 0.55f * front, 0f, -0.3f + 0.55f * sw);
				body.zRot = -0.1f * sw;
				rl.zRot = -0.09f * sw;
				ll.zRot = -0.09f * sw;
				head.zRot = 0.06f * sw;
			}
			case "flex" -> {
				float p = 0.5f + 0.5f * sin(t * 6f);
				arm(ra, 0f, 0f, 2.05f + 0.22f * p);
				arm(la, 0f, 0f, -2.05f - 0.22f * p);
				head.yRot = 0.5f * sin(t * 1.6f);
				head.xRot = -0.1f;
			}
			case "zombie" -> {
				arm(ra, -1.5708f + 0.09f * sin(t * 3f), 0f, 0f);
				arm(la, -1.5708f - 0.09f * sin(t * 3f + 1f), 0f, 0f);
				head.zRot = 0.32f;
				head.xRot = 0.12f * sin(t * 2f);
				rl.xRot = 0.3f * sin(t * 3f);
				ll.xRot = -0.3f * sin(t * 3f);
			}
			case "headbang" -> {
				float h = 0.5f + 0.5f * sin(t * 13f);
				head.xRot = -0.25f + 0.95f * h;
				body.xRot = 0.08f + 0.1f * h;
				arm(ra, -2.8f + 0.25f * h, 0f, 0.25f);
				arm(la, -0.25f, 0f, -0.15f);
			}
			case "guitar" -> {
				arm(la, -1.05f, 0.45f, -0.55f);
				arm(ra, -0.75f + 0.38f * sin(t * 15f), -0.65f, 0f);
				body.zRot = 0.07f * sin(t * 3.5f);
				head.xRot = 0.15f + 0.15f * sin(t * 7f);
				head.zRot = 0.1f;
				rl.zRot = 0.14f;
				ll.zRot = -0.14f;
			}
			case "think" -> {
				arm(ra, -2.0f, -0.62f, 0f);
				arm(la, -0.7f, 0.75f, 0f);
				head.xRot = 0.14f;
				head.yRot = 0.22f;
				head.zRot = 0.1f + 0.04f * sin(t * 2f);
			}
			case "robot" -> {
				// stepped poses: every part snaps between right angles
				int step = (int) (t * 2.6f);
				float snap = Math.min(1f, (t * 2.6f - step) * 5f);
				float a0 = step % 2 == 0 ? 1f : 0f, a1 = 1f - a0;
				float r = a1 + (a0 - a1) * snap, l = a0 + (a1 - a0) * snap;
				arm(ra, -1.5708f * r, 0f, 0f);
				arm(la, -1.5708f * l, 0f, 0f);
				head.yRot = (step % 4 < 2 ? 0.7f : -0.7f) * snap;
				body.yRot = step % 2 == 0 ? 0.12f : -0.12f;
			}
			case "disco" -> {
				float up = (float) Math.cos(t * 5f) > 0 ? 1f : 0f;
				float bob = sin(t * 10f);
				arm(ra, -2.55f * up - 0.65f * (1f - up), -0.85f * (1f - up), 0.6f * up);
				arm(la, 0f, 0f, -0.42f);
				body.zRot = 0.08f * bob;
				rl.zRot = 0.1f * bob;
				ll.zRot = 0.1f * bob;
				head.yRot = up > 0 ? -0.35f : 0.35f;
			}
			default -> { // dance
				float s = sin(t * 7f);
				arm(ra, -2.6f + 0.5f * s, 0f, 0.3f);
				arm(la, -2.6f - 0.5f * s, 0f, -0.3f);
				rl.xRot = 0.5f * s;
				ll.xRot = -0.5f * s;
				head.yRot = 0.4f * s;
				body.yRot = 0.2f * s;
			}
		}
		// blend from and to the vanilla pose at the start and the end
		if (k < 1f) {
			for (int i = 0; i < parts.length; i++) {
				ModelPart p = parts[i];
				p.xRot = before[i * 6] + (p.xRot - before[i * 6]) * k;
				p.yRot = before[i * 6 + 1] + (p.yRot - before[i * 6 + 1]) * k;
				p.zRot = before[i * 6 + 2] + (p.zRot - before[i * 6 + 2]) * k;
				p.x = before[i * 6 + 3] + (p.x - before[i * 6 + 3]) * k;
				p.y = before[i * 6 + 4] + (p.y - before[i * 6 + 4]) * k;
				p.z = before[i * 6 + 5] + (p.z - before[i * 6 + 5]) * k;
			}
		}
	}

	/** The keybind plays the equipped emote; pressing it again stops it. */
	public static final class EmoteModule extends Module {
		private CameraType before;

		@Override
		public boolean handlesKeyPress() {
			return true;
		}

		@Override
		public boolean onKey() {
			if (!enabled()) return true;
			if (playing()) {
				Emotes.stop();
				return true;
			}
			if (bool("wheel")) {
				gg.airclient.compat.Compat.setScreen(new gg.airclient.ui.EmoteWheelScreen(f("seconds"), f("speed"), key, this::started));
			} else {
				Emotes.play(equipped(), f("seconds"), f("speed"));
				started();
			}
			return true;
		}

		/** An emote just started: show it from the front if the player wants that. */
		private void started() {
			if (bool("thirdPerson") && mc.options.getCameraType().isFirstPerson()) {
				before = mc.options.getCameraType();
				mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
			}
		}

		@Override
		public void tick() {
			// back to the previous camera once the emote is over
			if (before != null && !playing()) {
				mc.options.setCameraType(before);
				before = null;
			}
		}

		@Override
		public void onDisable() {
			Emotes.stop();
			if (before != null) mc.options.setCameraType(before);
			before = null;
		}
	}
}
