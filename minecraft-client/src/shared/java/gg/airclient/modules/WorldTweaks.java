package gg.airclient.modules;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import gg.airclient.AirClient;
import gg.airclient.core.Module;
import gg.airclient.fx.Fx;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;

/** Local weather, clouds, water fog, particles and dropped-item physics. Nothing here is sent to the server. */
public final class WorldTweaks {
	private WorldTweaks() {
	}

	/** A thunderstorm that exists only on this client. The level's real weather is put back when it ends. */
	public static final class Storm extends Module {
		private float nextFlash = 3f;
		public int flashes;

		@Override
		public void tick() {
			if (mc.level == null || mc.isPaused()) return;
			float target = f("intensity");
			float rain = mc.level.getRainLevel(1f);
			mc.level.setRainLevel(rain + Math.signum(target - rain) * Math.min(0.02f, Math.abs(target - rain)));
			float thunderTarget = bool("thunder") ? 1f : 0f, thunder = mc.level.getThunderLevel(1f);
			mc.level.setThunderLevel(thunder + Math.signum(thunderTarget - thunder) * Math.min(0.02f, Math.abs(thunderTarget - thunder)));
			if (!bool("lightning")) return;
			nextFlash -= 0.05f;
			if (nextFlash > 0) return;
			nextFlash = 60f / Math.max(1f, f("lightningRate")) * (0.4f + Fx.RNG.nextFloat() * 1.2f);
			flash();
		}

		public void flash() {
			flashes++;
			mc.level.setSkyFlashTime(2 + Fx.RNG.nextInt(3));
			if (bool("sound") && mc.player != null) {
				// the thunder arrives a moment after the light, quieter the further "away" the strike is
				float volume = 0.5f + Fx.RNG.nextFloat() * 1.5f;
				Fx.later(0.3f + Fx.RNG.nextFloat() * 1.6f, () -> {
					if (mc.level != null && mc.player != null)
						mc.level.playLocalSound(mc.player.getX(), mc.player.getY() + 30, mc.player.getZ(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, volume,
								0.8f + Fx.RNG.nextFloat() * 0.3f, false);
				});
			}
		}

		private float rainBefore, thunderBefore;

		@Override
		protected void onEnable() {
			if (mc.level == null) return;
			rainBefore = mc.level.getRainLevel(1f);
			thunderBefore = mc.level.getThunderLevel(1f);
		}

		/** The client is not told the weather again on its own, so the levels from before the storm are put back. */
		@Override
		protected void onDisable() {
			if (mc.level == null) return;
			mc.level.setRainLevel(rainBefore);
			mc.level.setThunderLevel(thunderBefore);
		}
	}

	public static final class NoClouds extends Module {
		private CloudStatus before;

		@Override
		protected void onEnable() {
			before = mc.options.cloudStatus().get();
			mc.options.cloudStatus().set(CloudStatus.OFF);
		}

		@Override
		protected void onDisable() {
			if (before != null) mc.options.cloudStatus().set(before);
			before = null;
		}
	}

	public static final class ClearWater extends Module {
	}

	public static final class FogControl extends Module {
	}

	private static Module fogControl;

	/** Fog Control: start and end of the open-air distance fog as shares of the render distance. */
	public static void fog(net.minecraft.client.renderer.fog.FogData fog, float renderDistance) {
		if (fogControl == null) {
			if (AirClient.modules() == null) return;
			fogControl = AirClient.modules().get(FogControl.class);
		}
		if (!fogControl.enabled()) return;
		float end = renderDistance * fogControl.f("end");
		float start = Math.min(end - 1f, renderDistance * fogControl.f("start"));
		fog.renderDistanceStart = start;
		fog.renderDistanceEnd = end;
		fog.environmentalStart = Math.min(fog.environmentalStart, start);
		fog.environmentalEnd = Math.min(fog.environmentalEnd, end);
	}

	public static final class NoParticles extends Module {
		@Override
		public void tick() {
			if (bool("air")) Fx.clear();
		}
	}

	public static final class ItemPhysics extends Module {
		/** How many dropped items were drawn lying flat (self-test). */
		public int flat, seen;
	}

	private static Module clearWater, noParticles;
	private static ItemPhysics itemPhysics;

	private static boolean resolve() {
		if (clearWater != null) return true;
		if (AirClient.modules() == null) return false;
		clearWater = AirClient.modules().get("clear-water");
		noParticles = AirClient.modules().get("no-particles");
		itemPhysics = AirClient.modules().get(ItemPhysics.class);
		return true;
	}

	public static boolean clearWater() {
		return resolve() && clearWater.enabled();
	}

	public static boolean noParticles() {
		return resolve() && noParticles.enabled();
	}

	/**
	 * Item Physics, part one: an item on the ground gets a fixed animation time, so the renderer's bobbing
	 * stops at its lowest point and the spin freezes at an angle that differs per item.
	 */
	public static void itemState(ItemEntity entity, ItemEntityRenderState state) {
		if (!resolve() || !itemPhysics.enabled()) return;
		// negative ages never occur in the game, which marks the state for the drawing step below
		itemPhysics.seen++;
		state.ageInTicks = resting(entity) ? -state.bobOffset * 10f : -1000f - state.ageInTicks;
	}

	/** The on-ground flag of item entities is not reliable on the client, so a still item with a block under it counts too. */
	private static boolean resting(ItemEntity e) {
		if (e.onGround()) return true;
		if (Math.abs(e.getY() - e.yo) > 1e-4 || Math.abs(e.getX() - e.xo) > 1e-4 || Math.abs(e.getZ() - e.zo) > 1e-4) return false;
		return !e.level().getBlockState(net.minecraft.core.BlockPos.containing(e.getX(), e.getY() - 0.06, e.getZ())).isAir();
	}

	/** Item Physics, part two: called right before the item models are drawn. */
	public static void itemPose(ItemEntityRenderState state, PoseStack pose) {
		if (!resolve() || !itemPhysics.enabled() || state.ageInTicks >= 0f) return;
		if (state.ageInTicks > -999f) {
			// resting: undo the remaining hover and lay the model on its side
			itemPhysics.flat++;
			net.minecraft.world.phys.AABB box = state.item.getModelBoundingBox();
			if (box.getZsize() < 0.1) {
				// a flat sprite item: drop it to the floor and turn it onto its face
				pose.translate(0f, (float) box.minY - 0.1f - 0.0625f + 0.035f, 0f);
				gg.airclient.compat.Compat.rotate(pose, Axis.XP, 90f);
			} else {
				// a block-shaped item just stops hovering
				pose.translate(0f, -0.1f - 0.0625f, 0f);
			}
		} else if (itemPhysics.bool("tumble")) {
			float age = -state.ageInTicks - 1000f;
			pose.translate(0f, 0.15f, 0f);
			gg.airclient.compat.Compat.rotate(pose, Axis.XP, age * 18f * itemPhysics.f("tumbleSpeed") + state.bobOffset * 57f);
			pose.translate(0f, -0.15f, 0f);
		}
	}
}
