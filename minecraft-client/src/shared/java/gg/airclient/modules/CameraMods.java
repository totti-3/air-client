package gg.airclient.modules;

import gg.airclient.compat.Compat;
import gg.airclient.core.Module;
import gg.airclient.gfx.Draw;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

/** Camera modules. They change only what the local player sees, never where the character looks or moves. */
public final class CameraMods {
	private CameraMods() {
	}

	public static final class Zoom extends Module {
		private static Zoom instance;
		private float current = 1f;
		private float level;
		private boolean held;
		private Boolean smoothBefore;

		public Zoom() {
			instance = this;
		}

		/** self-test only: behaves as if the key were held */
		public static boolean forced;

		private boolean wanted() {
			if (forced && enabled() && mc.player != null) return true;
			return enabled() && key > 0 && mc.player != null && Compat.screen() == null && Compat.keyDown(key);
		}

		@Override
		public void frame(Draw d, float dt) {
			boolean now = wanted();
			if (now && !held) {
				level = f("factor");
				if (bool("cinematic")) {
					smoothBefore = mc.options.smoothCamera;
					mc.options.smoothCamera = true;
				}
			}
			if (!now && held) restoreCamera();
			held = now;
			float target = now ? 1f / Math.max(1f, level) : 1f;
			current = bool("smooth") ? current + (target - current) * Math.min(1f, dt * 16f) : target;
			if (Math.abs(current - target) < 0.001f) current = target;
		}

		private void restoreCamera() {
			if (smoothBefore != null) mc.options.smoothCamera = smoothBefore;
			smoothBefore = null;
		}

		@Override
		protected void onDisable() {
			restoreCamera();
			held = false;
			current = 1f;
		}

		/** Multiplier applied to the field of view by the FOV mixin. */
		public static float multiplier() {
			Zoom z = instance;
			return z == null || !z.enabled() ? 1f : z.current;
		}

		/** Called by the mouse mixin: true = the scroll was used to change the zoom level. */
		public static boolean onScroll(double amount) {
			Zoom z = instance;
			if (z == null || !z.held || !z.bool("scroll") || amount == 0) return false;
			z.level = Math.max(1.5f, Math.min(24f, z.level * (amount > 0 ? 1.15f : 1f / 1.15f)));
			return true;
		}
	}

	public static final class Freelook extends Module {
		private static Freelook instance;
		private boolean active;
		private float yaw, pitch;
		private CameraType before;
		/** self-test only: behaves as if the key were held */
		public static boolean forced;

		public Freelook() {
			instance = this;
		}

		@Override
		public void frame(Draw d, float dt) {
			boolean now = enabled() && mc.player != null && (forced || (key > 0 && Compat.screen() == null && Compat.keyDown(key)));
			if (now && !active) {
				yaw = mc.player.getYRot();
				pitch = mc.player.getXRot();
				before = mc.options.getCameraType();
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			} else if (!now && active) {
				stop();
			}
			active = now;
		}

		private void stop() {
			if (before != null) Minecraft.getInstance().options.setCameraType(before);
			before = null;
			active = false;
		}

		@Override
		protected void onDisable() {
			if (active) stop();
		}

		public static boolean active() {
			Freelook f = instance;
			return f != null && f.active && f.enabled();
		}

		/** Mouse movement goes to the free camera instead of the player while active. */
		public static void turn(double dYaw, double dPitch) {
			Freelook f = instance;
			if (f == null) return;
			f.yaw += (float) dYaw * 0.15f;
			f.pitch += (float) dPitch * 0.15f * (f.bool("invertPitch") ? -1f : 1f);
			f.pitch = Math.max(-90f, Math.min(90f, f.pitch));
		}

		public static float yaw() {
			return instance.yaw;
		}

		public static float pitch() {
			return instance.pitch;
		}

		public static float distance() {
			return instance.f("distance");
		}
	}
}
