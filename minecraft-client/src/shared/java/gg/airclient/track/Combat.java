package gg.airclient.track;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Observes combat from the client's point of view and turns it into events
 * (hit, kill, hurt, damage) plus session statistics. It only reads game state;
 * it never sends, delays or alters anything.
 */
public final class Combat {
	public static final class Hit {
		public LivingEntity target;
		public boolean crit;
		public double distance;
		public Vec3 pos;
	}

	public interface Listener {
		default void onHit(Hit hit) {
		}

		default void onKill(LivingEntity target, Vec3 pos) {
		}

		/** An entity lost health. `byMe` is true when it is the entity we just hit. */
		default void onDamage(LivingEntity entity, float amount, boolean crit, boolean byMe) {
		}

		default void onHurt() {
		}
	}

	private static final List<Listener> listeners = new ArrayList<>();
	private static final Minecraft mc = Minecraft.getInstance();

	// pending attack waiting for the server to confirm it with a hurt animation
	private static int pendingId = -1;
	private static int pendingTicks;
	private static boolean pendingCrit;
	private static double pendingDistance;

	private static final Map<Integer, Float> health = new HashMap<>();
	private static int lastHurtTime;

	public static LivingEntity target;
	public static long targetAt;
	private static int lastHitId = -1;
	private static long lastHitAt;
	private static boolean lastHitCrit;
	private static boolean lastTargetCounted;

	public static int combo;
	public static long comboAt;
	public static double lastReach;
	public static long lastReachAt;
	public static long lastHitFlash;

	// session
	public static int kills;
	public static int playerKills;
	public static int hits;
	public static int bestCombo;
	public static double reachSum;
	public static final long sessionStart = System.currentTimeMillis();

	private Combat() {
	}

	public static void listen(Listener l) {
		listeners.add(l);
	}

	/** Same conditions vanilla uses to decide a critical hit, evaluated at swing time. */
	private static boolean wouldCrit(LocalPlayer p, Entity target) {
		return target instanceof LivingEntity && p.fallDistance > 0 && !p.onGround() && !p.onClimbable() && !p.isInWater() && !p.isPassenger()
				&& !p.hasEffect(MobEffects.BLINDNESS) && !p.isSprinting() && p.getAttackStrengthScale(0.5f) > 0.9f;
	}

	/** Called from Fabric's attack callback when the local player swings at an entity. */
	public static void onAttack(Player player, Entity entity) {
		if (!(player instanceof LocalPlayer p) || p != mc.player) return;
		Vec3 eye = p.getEyePosition();
		AABB box = entity.getBoundingBox();
		Vec3 closest = new Vec3(clamp(eye.x, box.minX, box.maxX), clamp(eye.y, box.minY, box.maxY), clamp(eye.z, box.minZ, box.maxZ));
		pendingId = entity.getId();
		pendingTicks = 12;
		pendingCrit = wouldCrit(p, entity);
		pendingDistance = eye.distanceTo(closest);
	}

	private static double clamp(double v, double lo, double hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	public static void reset() {
		health.clear();
		pendingId = -1;
		target = null;
		combo = 0;
		lastHurtTime = 0;
	}

	public static void tick() {
		LocalPlayer p = mc.player;
		if (p == null || mc.level == null) {
			reset();
			return;
		}
		long now = System.currentTimeMillis();

		// got hit: combo breaks
		if (p.hurtTime > lastHurtTime && p.hurtTime > 0) {
			combo = 0;
			for (Listener l : listeners) l.onHurt();
		}
		lastHurtTime = p.hurtTime;

		// confirm the pending attack once the target shows the hurt animation
		if (pendingId != -1) {
			Entity e = mc.level.getEntity(pendingId);
			if (e instanceof LivingEntity le && le.hurtTime > 0 && le.hurtTime >= le.hurtDuration - 2) {
				Hit hit = new Hit();
				hit.target = le;
				hit.crit = pendingCrit;
				hit.distance = pendingDistance;
				hit.pos = le.position().add(0, le.getBbHeight() * 0.6, 0);
				hits++;
				combo++;
				comboAt = now;
				bestCombo = Math.max(bestCombo, combo);
				lastReach = pendingDistance;
				lastReachAt = now;
				reachSum += pendingDistance;
				lastHitFlash = now;
				target = le;
				targetAt = now;
				lastHitId = le.getId();
				lastHitAt = now;
				lastHitCrit = pendingCrit;
				lastTargetCounted = false;
				pendingId = -1;
				for (Listener l : listeners) l.onHit(hit);
			} else if (--pendingTicks <= 0 || e == null) {
				pendingId = -1;
			}
		}

		// health deltas -> damage events; deaths shortly after our hit -> kills
		Vec3 me = p.position();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof LivingEntity le) || le == p) continue;
			if (le.distanceToSqr(me) > 48 * 48) continue;
			float h = le.getHealth();
			Float prev = health.put(le.getId(), h);
			boolean mine = le.getId() == lastHitId && now - lastHitAt < 1500;
			if (prev != null && h < prev - 0.01f) {
				for (Listener l : listeners) l.onDamage(le, prev - h, mine && lastHitCrit, mine);
			}
			if (mine && !lastTargetCounted && (le.isDeadOrDying() || h <= 0f)) {
				lastTargetCounted = true;
				kills++;
				if (le instanceof Player) playerKills++;
				Vec3 pos = le.position().add(0, le.getBbHeight() * 0.5, 0);
				for (Listener l : listeners) l.onKill(le, pos);
			}
		}
		if (health.size() > 512) {
			for (Iterator<Integer> it = health.keySet().iterator(); it.hasNext();) {
				if (mc.level.getEntity(it.next()) == null) it.remove();
			}
		}
		if (target != null && (target.isRemoved() || now - targetAt > 20_000)) target = null;
	}
}
