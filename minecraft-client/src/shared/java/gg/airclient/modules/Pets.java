package gg.airclient.modules;

import gg.airclient.AirClient;
import gg.airclient.core.Module;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.phys.Vec3;

/**
 * Pets: a companion that exists only in this client's copy of the world. It is never sent to the
 * server, cannot be targeted (see the pick mixin) and is removed when the module or the world changes.
 */
public final class Pets {
	private Pets() {
	}

	/** Entity ids far below anything the server hands out. */
	private static final int ID = -1_700_000;

	private static Pet module() {
		return AirClient.modules() == null ? null : AirClient.modules().get(Pet.class);
	}

	/** True for the local pet entity: it must not be hit, picked or counted. */
	public static boolean isPet(Entity e) {
		return e != null && e.getId() == ID;
	}

	public static final class Pet extends Module {
		private LivingEntity pet;
		private ClientLevel level;
		private String type = "";
		private int stillTicks;
		private double lastX, lastZ;

		public LivingEntity entity() {
			return pet;
		}

		@SuppressWarnings("unchecked")
		private static EntityType<? extends LivingEntity> typeOf(String name) {
			String id = switch (name) {
				case "wolf", "fox", "parrot", "axolotl", "frog", "allay", "bee", "rabbit", "chicken" -> name;
				default -> "cat";
			};
			// looked up by id: the entity type constants moved between Minecraft versions
			return (EntityType<? extends LivingEntity>) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id));
		}

		private boolean flies() {
			return type.equals("parrot") || type.equals("allay") || type.equals("bee");
		}

		private void remove() {
			if (pet != null && level != null && level.getEntity(ID) == pet) level.removeEntity(ID, Entity.RemovalReason.DISCARDED);
			pet = null;
			level = null;
		}

		@Override
		protected void onDisable() {
			remove();
		}

		@Override
		protected void onSettingsChanged() {
			// type or name changed: build the pet again on the next tick
			remove();
		}

		private void create() {
			LocalPlayer p = mc.player;
			type = str("type");
			LivingEntity e = typeOf(type).create(mc.level, EntitySpawnReason.COMMAND);
			if (e == null) return;
			e.setId(ID);
			e.setNoGravity(true);
			e.setSilent(true);
			if (e instanceof Mob mob) mob.setNoAi(true);
			String name = str("name").trim();
			if (!name.isEmpty()) {
				e.setCustomName(Component.literal(name));
				e.setCustomNameVisible(true);
			}
			Vec3 spot = target(p);
			e.snapTo(spot.x, spot.y, spot.z, p.getYRot(), 0f);
			e.setYHeadRot(p.getYRot());
			e.setYBodyRot(p.getYRot());
			mc.level.addEntity(e);
			pet = e;
			level = mc.level;
		}

		/** Where the pet wants to be: a little behind you, on the chosen side; flying pets at shoulder height. */
		private Vec3 target(LocalPlayer p) {
			double yaw = Math.toRadians(p.getYRot());
			double side = str("side").equals("right") ? -1 : 1;
			double fx = -Math.sin(yaw), fz = Math.cos(yaw);
			double x = p.getX() - fx * 1.4 + fz * side * 1.1, z = p.getZ() - fz * 1.4 - fx * side * 1.1;
			double y = p.getY();
			if (flies()) y += 1.5 + Math.sin(p.tickCount * 0.12) * 0.12;
			else {
				// stand on the ground next to you, not inside a block
				int top = mc.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
				if (Math.abs(top - p.getY()) <= 2.5) y = top;
			}
			return new Vec3(x, y, z);
		}

		@Override
		public void tick() {
			LocalPlayer p = mc.player;
			if (p == null || mc.level == null) return;
			if (pet != null && (level != mc.level || pet.isRemoved() || mc.level.getEntity(ID) != pet)) remove();
			if (pet == null || !type.equals(str("type"))) {
				remove();
				create();
				if (pet == null) return;
			}
			Vec3 want = target(p);
			Vec3 now = pet.position();
			double dist = now.distanceTo(want);
			Vec3 next;
			if (dist > 12) next = want; // teleport like a real tamed pet when left far behind
			else {
				double speed = Math.min(dist, Math.max(0.12, dist * 0.22));
				next = dist < 1e-3 ? now : now.add(want.subtract(now).normalize().scale(speed));
			}
			pet.setDeltaMovement(Vec3.ZERO);
			pet.setPos(next.x, next.y, next.z);
			double mx = next.x - now.x, mz = next.z - now.z;
			if (mx * mx + mz * mz > 1e-4) {
				float yaw = (float) Math.toDegrees(Math.atan2(-mx, mz));
				pet.setYRot(yaw);
				pet.setYBodyRot(yaw);
				pet.setYHeadRot(yaw);
			} else {
				// standing: look where you look
				pet.setYHeadRot(p.getYHeadRot());
			}
			pet.setOnGround(!flies());
			pet.calculateEntityAnimation(flies());

			boolean playerStill = Math.abs(p.getX() - lastX) < 0.01 && Math.abs(p.getZ() - lastZ) < 0.01;
			lastX = p.getX();
			lastZ = p.getZ();
			stillTicks = playerStill ? stillTicks + 1 : 0;
			if (pet instanceof TamableAnimal tame) tame.setInSittingPose(bool("sit") && stillTicks > 60 && dist < 0.3);
		}
	}

	/** Called when a world is left, so a pet never outlives its level. */
	public static void clear() {
		Pet m = module();
		if (m != null) m.remove();
	}
}
