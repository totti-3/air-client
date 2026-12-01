package gg.airclient;

import gg.airclient.compat.Compat;
import gg.airclient.core.Module;
import gg.airclient.fx.Fx;
import gg.airclient.modules.CameraMods;
import gg.airclient.track.Clicks;
import gg.airclient.track.Combat;
import gg.airclient.ui.HudEditorScreen;
import gg.airclient.ui.ModuleMenuScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Automated in-game check, only active with -Dair.selftest=true (development
 * runs). It creates a throw-away creative world, enables every module, fights
 * a real mob through the normal attack path, opens the menu and the HUD editor
 * and takes screenshots. It then reports PASS/FAIL in the log and quits.
 */
final class SelfTest {
	private static final boolean ON = Boolean.getBoolean("air.selftest");
	private static final Minecraft mc = Minecraft.getInstance();
	private static int phase = -1;
	private static int wait;
	private static int attacks;
	private static int peakParticles;
	private static double fovBefore;
	/** each step changes one thing and the next one prints the frame rate it produced */
	private static final String[] PERF = Boolean.getBoolean("air.perf") ? new String[]{"full", "frozen-time", "no-reflections", "no-sky", "no-bloom", "shaders-off", "restore", "end"} : new String[0];
	private static int perfStep;
	private static volatile String coverError;
	private static Vec3 benchPos;
	private static boolean f1Checked;
	private static final String[] ATTACKS = {"slash", "stab", "chop", "double", "backstab"};
	private static int attackStep;
	private static final String[] THIRD = {"hold", "tilt0", "tilt100", "slash", "stab", "chop", "backstab", "fan"};
	private static int thirdStep;
	private static final String[] STYLES = {"lightning", "vortex", "blackhole", "firework", "shatter", "galaxy", "pillar", "soul"};
	private static int styleStep;
	private static final List<Module> hiddenHud = new ArrayList<>();
	private static final boolean REAL_KEYS = Boolean.getBoolean("air.realkeys");
	private static long keysStarted;
	private static float keyMinZoom = 1f;
	private static boolean keyFreelook;
	private static volatile int keyExit = -1;
	private static final List<String> problems = new ArrayList<>();
	/** the modules added with the visual pack; tested in their own phases so the older screenshots stay comparable */
	private static final String[] PACK = {"viewmodel", "low-shield", "low-axe", "small-sword", "totem-size", "swing-speed", "camera-motion", "jump-circles", "landing-fx", "footsteps",
			"player-trails", "totem-particles", "explosion-fx", "world-effects", "shooting-stars", "halo", "china-hat", "storm", "no-clouds", "clear-water", "no-particles", "item-physics",
			"attack-indicator", "xp-bar", "shulker-preview", "waypoints", "auto-reconnect", "key-sounds"};
	private static final String[] PACK_QUIET = {"shaders", "glass-player", "hitboxes", "atmosphere", "cosmetic-particles", "movement-trail", "motion-blur", "camera-effects"};
	private static final String[] WAVE2 = {"hand-animations", "sword-inspect", "low-fire", "fog-control", "biome-ambience", "constellations", "money-rain", "menu-sounds", "name-changer",
			"skin-changer", "enchant-glint", "depth-of-field", "sun-rays", "pets"};
	private static volatile gg.airclient.modules.Media.Found lyricsLookup;
	private static volatile String lyricsError = "", discordResult, discordReal;
	private static int readerWait, discordWait, repeatAt, linesBefore, skyStep, deathStep, killStep = -1, vfStep;
	private static String profileBefore = "custom";
	private static gg.airclient.ui.ModuleMenuScreen testMenu;
	private static float menuBaseFps, menuFps;
	private static int menuKeyBefore = 344;
	private static int menuFramesAt, menuHead;
	private static final String JUMP = System.getProperty("air.jump", "");
	private static float packCam;
	private static int packWalk;

	private SelfTest() {
	}

	static void maybeStart() {
		if (!ON) return;
		System.out.println("[AirClient] self-test starting");
		phase = 0;
		wait = 60;
	}

	private static void cmd(String c) {
		if (mc.getConnection() != null) mc.getConnection().sendCommand(c);
	}

	private static Husk target() {
		if (mc.level == null) return null;
		for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Husk h && h.isAlive()) return h;
		return null;
	}

	private static void expect(boolean ok, String what) {
		if (!ok) problems.add(what);
	}

	static void tick() {
		if (phase < 0) return;
		peakParticles = Math.max(peakParticles, Fx.count());
		if (phase == 101) packCam = Math.min(packCam, gg.airclient.modules.Viewmodel.cameraOffset());
		if (wait-- > 0) return;
		try {
			step();
		} catch (RuntimeException e) {
			e.printStackTrace();
			problems.add("exception in phase " + phase + ": " + e);
			finish();
		}
	}

	private static void step() {
		switch (phase) {
			case 0 -> {
				Compat.testWorld("air-selftest-" + System.currentTimeMillis());
				phase = 1;
				wait = 20;
			}
			case 1 -> {
				if (mc.player == null || mc.level == null) {
					wait = 10;
					return;
				}
				cmd("time set noon");
				cmd("weather clear");
				cmd("tp @s ~ ~ ~ 0 5");
				cmd("give @s diamond_sword");
				cmd("give @s cobblestone 64");
				cmd("give @s arrow 32");
				cmd("give @s totem_of_undying");
				cmd("give @s firework_rocket 16");
				cmd("item replace entity @s armor.head with diamond_helmet");
				cmd("item replace entity @s armor.chest with iron_chestplate");
				cmd("effect give @s speed 300 1");
				cmd("effect give @s strength 300 1");
				cmd("fill ~-3 ~-1 ~-1 ~3 ~-1 ~6 stone");
				cmd("fill ~-3 ~ ~-1 ~3 ~3 ~6 air");
				cmd("summon husk ~ ~ ~3 {NoAI:1b,PersistenceRequired:1b}");
				// the knife pack alone first, for a clean look at the model with the default HUD
				AirClient.config().setEnabled(AirClient.modules().get("knife"), true);
				AirClient.config().set(AirClient.modules().get("knife"), "model", System.getProperty("air.knife", "butterfly"));
				AirClient.config().set(AirClient.modules().get("knife"), "finish", System.getProperty("air.finish", "marble"));
				phase = 2;
				wait = 200;
				if (!JUMP.isBlank()) {
					phase = Integer.parseInt(JUMP.trim());
					wait = 400;
				}
			}
			case 2 -> {
				Compat.screenshot("air-knife");
				// the shader pipeline on its own, with the default HUD
				Module shaders = AirClient.modules().get("shaders");
				AirClient.config().setEnabled(shaders, true);
				AirClient.config().set(shaders, "look", System.getProperty("air.look", "ember"));
				gg.airclient.modules.Pipeline.debugView = 1;
				cmd("tp @s ~ ~ ~ 0 12");
				phase = 40;
				wait = 25;
				return;
			}
			case 40 -> {
				Compat.screenshot("air-debug-depth");
				gg.airclient.modules.Pipeline.debugView = 3;
				phase = 41;
				wait = 8;
			}
			case 41 -> {
				Compat.screenshot("air-debug-up");
				gg.airclient.modules.Pipeline.debugView = 0;
				phase = 42;
				wait = 12;
			}
			case 42 -> {
				Compat.screenshot("air-look-day");
				cmd("time set midnight");
				cmd("weather rain");
				phase = 43;
				wait = 90;
			}
			case 43 -> {
				Compat.screenshot("air-look-night-rain");
				cmd("time set noon");
				cmd("weather clear");
				phase = 44;
				wait = 30;
			}
			case 44 -> {
				if (perfStep < PERF.length) {
					Module sh = AirClient.modules().get("shaders");
					if (perfStep > 0) System.out.println("[AirClient] perf " + PERF[perfStep - 1] + ": " + Math.round(gg.airclient.track.Frames.avgFps(2.5f)) + " fps");
					switch (PERF[perfStep]) {
						case "frozen-time" -> gg.airclient.modules.Pipeline.freezeTime = true;
						case "no-reflections" -> AirClient.config().set(sh, "reflections", "off");
						case "no-sky" -> { AirClient.config().set(sh, "look", "custom"); AirClient.config().set(sh, "sky", "none"); }
						case "no-bloom" -> AirClient.config().set(sh, "bloom", false);
						case "shaders-off" -> AirClient.config().setEnabled(sh, false);
						case "restore" -> { gg.airclient.modules.Pipeline.freezeTime = false; AirClient.config().setEnabled(sh, true); AirClient.config().set(sh, "bloom", true); AirClient.config().set(sh, "look", System.getProperty("air.look", "ember")); AirClient.config().set(sh, "reflections", "always"); }
						default -> { }
					}
					perfStep++;
					wait = 70;
					return;
				}
				gg.airclient.modules.Knives.play("inspect");
				phase = 45;
				wait = 14;
				return;
			}
			case 45 -> {
				Compat.screenshot("air-knife-trick");
				// the knife parts, frozen in the middle of three tricks, without HUD elements in the way
				for (gg.airclient.core.HudModule h : AirClient.modules().hud()) {
					if (h.enabled()) {
						hiddenHud.add(h);
						AirClient.config().setEnabled(h, false);
					}
				}
				// the knife in the hand, whatever the mouse wheel did to the hotbar meanwhile
				mc.player.getInventory().setSelectedSlot(0);
				gg.airclient.modules.Knives.freeze("flick", 0.3f);
				phase = 60;
				wait = 6;
			}
			case 60 -> {
				Compat.screenshot("air-knife-flick");
				gg.airclient.modules.Knives.freeze("fan", 0.5f);
				phase = 61;
				wait = 6;
			}
			case 61 -> {
				Compat.screenshot("air-knife-fan");
				gg.airclient.modules.Knives.freeze("twirl", 0.5f);
				phase = 62;
				wait = 6;
			}
			case 62 -> {
				Compat.screenshot("air-knife-closed");
				gg.airclient.modules.Knives.freeze("open", 0.45f);
				phase = 64;
				wait = 6;
			}
			case 64 -> {
				Compat.screenshot("air-knife-open");
				gg.airclient.modules.Knives.unfreeze();
				phase = 90;
				wait = 4;
			}
			case 90 -> {
				// hit animations, one screenshot each around the moment of impact
				if (attackStep > 0) Compat.screenshot("air-hit-anim-" + ATTACKS[attackStep - 1]);
				if (attackStep < ATTACKS.length) {
					gg.airclient.modules.Knives.freezeAttack(ATTACKS[attackStep], ATTACKS[attackStep].equals("double") ? 0.2f : 0.5f);
					attackStep++;
					wait = 5;
					return;
				}
				gg.airclient.modules.Knives.unfreezeAttack();
				// a real swing has to start the chosen animation
				mc.player.getInventory().setSelectedSlot(0);
				gg.airclient.compat.Compat.swingMainHand(mc.player);
				phase = 91;
				wait = 2;
			}
			case 91 -> {
				expect("slash".equals(gg.airclient.modules.Knives.attacking()), "swinging the knife did not start the hit animation (playing: " + gg.airclient.modules.Knives.attacking() + ")");
				phase = 92;
				wait = 14;
			}
			case 92 -> {
				expect(gg.airclient.modules.Knives.attacking() == null, "the hit animation did not end");
				// third person, seen from the side: grip angle, then hit animations and a trick
				mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
				CameraMods.Freelook.forced = true;
				phase = 93;
				wait = 6;
			}
			case 93 -> {
				if (thirdStep == 0) CameraMods.Freelook.turn(-560, 30);
				if (thirdStep > 0) Compat.screenshot("air-third-" + THIRD[thirdStep - 1]);
				gg.airclient.modules.Knives.unfreezeAttack();
				gg.airclient.modules.Knives.unfreeze();
				gg.airclient.modules.Knives.debugTilt = Float.NaN;
				if (thirdStep < THIRD.length) {
					String shot = THIRD[thirdStep++];
					if (shot.startsWith("tilt")) gg.airclient.modules.Knives.debugTilt = Float.parseFloat(shot.substring(4));
					else if (shot.equals("fan")) gg.airclient.modules.Knives.freeze("fan", 0.5f);
					else if (!shot.equals("hold")) gg.airclient.modules.Knives.freezeAttack(shot, shot.equals("backstab") ? 0.28f : 0.48f);
					wait = 6;
					return;
				}
				CameraMods.Freelook.forced = false;
				phase = 94;
				wait = 6;
			}
			case 94 -> {
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				for (Module h : hiddenHud) AirClient.config().setEnabled(h, true);
				hiddenHud.clear();
				gg.airclient.modules.Knives.unfreeze();
				Compat.setScreen(new gg.airclient.ui.EmoteWheelScreen(4f, 1f, 0, () -> { }));
				phase = 46;
				wait = 10;
			}
			case 46 -> {
				expect(Compat.screen() instanceof gg.airclient.ui.EmoteWheelScreen, "emote wheel did not open");
				Compat.screenshot("air-emote-wheel");
				if (Compat.screen() instanceof gg.airclient.ui.EmoteWheelScreen wheel) wheel.turn(1);
				phase = 63;
				wait = 6;
			}
			case 63 -> {
				Compat.screenshot("air-emote-wheel-2");
				expect(gg.airclient.ui.EmoteWheelScreen.pages() >= 3, "emote wheel has too few pages");
				if (Compat.screen() instanceof gg.airclient.ui.EmoteWheelScreen wheel) wheel.turn(-1);
				Compat.setScreen(null);
				phase = 47;
				wait = 6;
			}
			case 47 -> {
				System.out.println("[AirClient] fps with the default profile: " + Math.round(gg.airclient.track.Frames.avgFps(2f)));
				for (Module m : AirClient.modules().all()) AirClient.config().setEnabled(m, true);
				AirClient.config().set(AirClient.modules().get("hitboxes"), "targets", "all");
				long on = AirClient.modules().all().stream().filter(Module::enabled).count();
				expect(on == AirClient.modules().all().size(), "not every module could be enabled");
				for (String id : PACK) AirClient.config().setEnabled(AirClient.modules().get(id), false);
				for (String id : WAVE2) AirClient.config().setEnabled(AirClient.modules().get(id), false);
				Clicks.onButton(0, true);
				Clicks.onButton(0, false);
				phase = 3;
				wait = 200; // enabling the sky pack reloads resources; fight only once that is done
			}
			case 3 -> {
				Husk h = target();
				if (h == null) {
					if (attacks == 0) problems.add("no test mob found");
					phase = 5;
					wait = 8;
					return;
				}
				mc.gameMode.attack(mc.player, h);
				attacks++;
				phase = 4;
				wait = 5;
			}
			case 4 -> {
				Compat.screenshot("air-hit-" + attacks);
				phase = attacks >= 6 ? 5 : 3;
				wait = 12;
			}
			case 5 -> {
				Compat.screenshot("air-kill");
				phase = 70;
				wait = 40;
			}
			case 70 -> {
				// cost of one kill effect: play it in front of the camera and time the effect renderer
				Fx.clear();
				Vec3 cam = Compat.cameraPos();
				double yaw = Math.toRadians(Compat.cameraYaw());
				benchPos = cam.add(-Math.sin(yaw) * 3.5, -0.3, Math.cos(yaw) * 3.5);
				((Combat.Listener) AirClient.modules().get("kill-effects")).onKill(null, benchPos);
				Fx.resetStats();
				phase = 71;
				wait = 14;
			}
			case 71 -> {
				int frames = Math.max(1, Fx.statFrames);
				System.out.println(String.format(java.util.Locale.ROOT, "[AirClient] kill effect cost: %.3f ms and %d rectangles per frame (%d frames, style %s)", Fx.statNanos / 1e6 / frames,
						Fx.statFills / frames, frames, AirClient.modules().get("kill-effects").str("style")));
				Compat.screenshot("air-kill-bench");
				phase = 72;
				wait = 2;
			}
			case 72 -> {
				// the new kill effect styles, one screenshot each in the middle of the effect
				if (styleStep > 0) Compat.screenshot("air-kill-" + STYLES[styleStep - 1]);
				if (styleStep < STYLES.length) {
					Fx.clear();
					Module kill = AirClient.modules().get("kill-effects");
					AirClient.config().set(kill, "style", STYLES[styleStep]);
					AirClient.config().set(kill, "sound", "none");
					((Combat.Listener) kill).onKill(null, benchPos);
					styleStep++;
					wait = STYLES[styleStep - 1].equals("firework") || STYLES[styleStep - 1].equals("blackhole") ? 14 : 7;
					return;
				}
				AirClient.config().set(AirClient.modules().get("kill-effects"), "style", "nova");
				// the in-game cosmetic editor: equip through it and look at the result
				gg.airclient.ui.CosmeticsScreen editor = new gg.airclient.ui.CosmeticsScreen();
				Compat.setScreen(editor);
				editor.selectTab(1);
				for (gg.airclient.modules.Cosmetics.Entry e : gg.airclient.modules.Cosmetics.in("kill")) {
					if (e.id().equals("kill-galaxy") && !e.id().equals(gg.airclient.modules.Cosmetics.equipped("kill"))) gg.airclient.modules.Cosmetics.toggle(e);
				}
				editor.testKill();
				phase = 73;
				wait = 12;
			}
			case 73 -> {
				expect(Compat.screen() instanceof gg.airclient.ui.CosmeticsScreen, "cosmetic editor did not open");
				expect("kill-galaxy".equals(gg.airclient.modules.Cosmetics.equipped("kill")), "kill effect was not equipped through the editor");
				expect("galaxy".equals(AirClient.modules().get("kill-effects").str("style")), "equipping a kill effect did not set the module style");
				expect(mc.options.getCameraType() == net.minecraft.client.CameraType.THIRD_PERSON_FRONT, "cosmetic editor did not switch to third person");
				Compat.screenshot("air-cosmetics-kill");
				if (Compat.screen() instanceof gg.airclient.ui.CosmeticsScreen editor) editor.selectTab(0);
				for (gg.airclient.modules.Cosmetics.Entry e : gg.airclient.modules.Cosmetics.in("particles")) {
					if (e.id().equals("aura-storm") && !e.id().equals(gg.airclient.modules.Cosmetics.equipped("particles"))) gg.airclient.modules.Cosmetics.toggle(e);
				}
				phase = 74;
				wait = 30;
			}
			case 74 -> {
				Compat.screenshot("air-cosmetics-aura");
				try {
					String saved = java.nio.file.Files.readString(AirClient.config().dir().resolve("cosmetics.json"));
					expect(saved.contains("aura-storm") && saved.contains("kill-galaxy"), "cosmetic editor did not save to cosmetics.json");
				} catch (java.io.IOException e) {
					problems.add("cosmetics.json unreadable: " + e);
				}
				Compat.setScreen(null);
				phase = 75;
				wait = 6;
			}
			case 75 -> {
				expect(mc.options.getCameraType().isFirstPerson(), "cosmetic editor did not restore the camera");
				expect(Combat.hits >= 1, "no hit was confirmed (hits=" + Combat.hits + ")");
				expect(Combat.kills >= 1, "kill was not detected (kills=" + Combat.kills + ")");
				expect(peakParticles > 0, "no particles were spawned");
				LivingEntity t = Combat.target;
				System.out.println("[AirClient] combat: attacks=" + attacks + " hits=" + Combat.hits + " kills=" + Combat.kills + " bestCombo=" + Combat.bestCombo + " reach="
						+ String.format(java.util.Locale.ROOT, "%.2f", Combat.lastReach) + " peakParticles=" + peakParticles + " target=" + (t == null ? "none" : t.getName().getString()));
				System.out.println("[AirClient] fps with all modules on: " + Math.round(gg.airclient.track.Frames.avgFps(2f)) + " (particles " + Fx.count() + ", window focused: " + mc.isWindowActive() + ")");
				String brand = net.minecraft.client.ClientBrandRetriever.getClientModName();
				expect("AIR".equals(brand), "client brand is " + brand);
				System.out.println("[AirClient] brand=" + brand);
				// equip a free cape the way the launcher does, then look at it at night in third person
				try {
					java.nio.file.Files.writeString(AirClient.config().dir().resolve("cosmetics.json"), "{\"equipped\":{\"cape\":\"cape-aurora\",\"wings\":\"wings-angel\",\"emote\":\"emote-dab\",\"particles\":\"aura-breeze\"}}");
				} catch (java.io.IOException e) {
					problems.add("could not write cosmetics.json: " + e);
				}
				cmd("time set midnight");
				cmd("tp @s ~ ~ ~ 0 -20");
				mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
				phase = 20;
				wait = 70;
			}
			case 20 -> {
				expect(mc.player.getSkin().cape() != null && String.valueOf(mc.player.getSkin().cape()).contains("airclient"), "equipped cape is not applied to the player skin");
				Compat.screenshot("air-night-cape");
				expect(gg.airclient.modules.Capes.wingsEquipped(), "wings are not equipped");
				expect(mc.getResourcePackRepository().getSelectedIds().stream().anyMatch(id -> id.startsWith("airclient:knife_")), "knife pack is not active");
				expect(mc.getResourcePackRepository().getSelectedIds().contains("airclient:air_sky"), "sky pack is not active");
				// daylight, seen from the front, playing the equipped emote
				cmd("time set noon");
				mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
				gg.airclient.modules.Emotes.play(gg.airclient.modules.Emotes.equipped(), 6f, 1f);
				phase = 30;
				wait = 30;
			}
			case 30 -> {
				expect(gg.airclient.modules.Emotes.playing(), "emote is not playing");
				Compat.screenshot("air-emote-front");
				// close-up of the glass player, without armor in the way
				cmd("item replace entity @s armor.head with air");
				cmd("item replace entity @s armor.chest with air");
				AirClient.config().set(AirClient.modules().get("zoom"), "factor", 2.5);
				CameraMods.Zoom.forced = true;
				phase = 65;
				wait = 20;
			}
			case 65 -> {
				Compat.screenshot("air-glass-close");
				AirClient.config().set(AirClient.modules().get("zoom"), "factor", 4.0);
				CameraMods.Zoom.forced = false;
				mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
				phase = 31;
				wait = 16;
			}
			case 31 -> {
				Compat.screenshot("air-wings-back");
				gg.airclient.modules.Emotes.stop();
				new Thread(() -> {
					try {
						gg.airclient.modules.Extras.Spotify.simulate("Daft Punk - Get Lucky");
					} catch (Exception e) {
						coverError = String.valueOf(e);
					}
				}, "Air Client self-test cover lookup").start();
				cmd("time set midnight");
				CameraMods.Freelook.forced = true;
				phase = 21;
				wait = 70;
			}
			case 21 -> {
				expect(CameraMods.Freelook.active(), "freelook did not activate");
				float bodyYaw = mc.player.getYRot();
				CameraMods.Freelook.turn(1100, 60);
				mc.player.turn(400, 0); // mouse movement must not reach the player while freelooking
				expect(Math.abs(mc.player.getYRot() - bodyYaw) < 0.01f, "player turned during freelook");
				phase = 22;
				wait = 8;
			}
			case 22 -> {
				expect(Math.abs(Compat.cameraYaw() - CameraMods.Freelook.yaw()) < 0.5f, "camera does not follow the freelook angle (camera " + Compat.cameraYaw() + ", freelook " + CameraMods.Freelook.yaw() + ")");
				Compat.screenshot("air-freelook");
				CameraMods.Freelook.forced = false;
				phase = 23;
				wait = 6;
			}
			case 23 -> {
				expect(mc.options.getCameraType() == net.minecraft.client.CameraType.THIRD_PERSON_BACK, "freelook did not restore the camera type");
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				cmd("tp @s ~ ~ ~ 0 -90"); // straight up: the moon stands at the zenith at midnight
				fovBefore = Compat.fov();
				CameraMods.Zoom.forced = true;
				phase = 24;
				wait = 25;
			}
			case 24 -> {
				double zoomed = Compat.fov();
				expect(CameraMods.Zoom.multiplier() < 0.5f, "zoom multiplier is " + CameraMods.Zoom.multiplier());
				boolean cover = AirClient.modules().get(gg.airclient.modules.Extras.Spotify.class).coverLoaded();
				System.out.println("[AirClient] album cover loaded: " + cover + (coverError != null ? " (" + coverError + ")" : ""));
				expect(cover, "album cover was not loaded" + (coverError != null ? ": " + coverError : ""));
				System.out.println("[AirClient] fov " + Math.round(fovBefore) + " -> " + Math.round(zoomed) + " while zooming, multiplier " + CameraMods.Zoom.multiplier());
				Compat.screenshot("air-zoom");
				CameraMods.Zoom.forced = false;
				phase = 25;
				wait = 10;
			}
			case 25 -> {
				if (!f1Checked) {
					// F1: the HUD is hidden, the shaders and Zoom have to keep working
					f1Checked = true;
					gg.airclient.compat.Compat.setHudHidden(true);
					CameraMods.Zoom.forced = true;
					phase = 80;
					wait = 25;
					return;
				}
				if (REAL_KEYS && keysStarted == 0) {
					// real key presses: C (Zoom) and Left Alt (Freelook) through the operating system
					expect(AirClient.modules().get("zoom").key == 67 && AirClient.modules().get("freelook").key == 342, "zoom / freelook are not on their default keys");
					keysStarted = System.currentTimeMillis();
					new Thread(() -> {
						try {
							keyExit = new ProcessBuilder("powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", System.getProperty("air.keyscript")).inheritIO().start().waitFor();
						} catch (Exception e) {
							keyExit = 99;
						}
					}, "Air Client self-test key presses").start();
					phase = 50;
					wait = 0;
					return;
				}
				phase = 100;
				wait = 12;
			}
			case 82 -> {
				// Spotify buttons: only with the chat open; clicking one sends the matching media key (recorded, not sent)
				gg.airclient.modules.Extras.Spotify sp = AirClient.modules().get(gg.airclient.modules.Extras.Spotify.class);
				expect(sp.buttonCentre(2) == null, "Spotify buttons are shown without the chat");
				gg.airclient.modules.Extras.Spotify.dryRun = true;
				Compat.setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false));
				phase = 83;
				wait = 8;
			}
			case 83 -> {
				gg.airclient.modules.Extras.Spotify sp = AirClient.modules().get(gg.airclient.modules.Extras.Spotify.class);
				double[] next = sp.buttonCentre(2), prev = sp.buttonCentre(0);
				expect(next != null, "Spotify buttons are not shown with the chat open");
				if (next != null) {
					expect(sp.click(next[0], next[1]) && gg.airclient.modules.Extras.Spotify.lastMediaKey == 0xB0, "the next button did not send the next-track key");
					expect(sp.click(prev[0], prev[1]) && gg.airclient.modules.Extras.Spotify.lastMediaKey == 0xB1, "the previous button did not send the previous-track key");
					expect(!sp.click(next[0], next[1] + 40), "a click beside the Spotify buttons was taken");
				}
				Compat.screenshot("air-spotify-buttons");
				Compat.setScreen(null);
				// toggle sprint: the module switches the game option on
				expect(mc.options.toggleSprint().get(), "Toggle Sprint did not switch the sprint toggle on");
				phase = 25;
				wait = 6;
			}
			case 80 -> {
				expect(gg.airclient.compat.Compat.appliedPostEffects() > 0, "the shader pipeline is not applied while the HUD is hidden");
				expect(CameraMods.Zoom.multiplier() < 0.5f, "zoom does not work while the HUD is hidden (multiplier " + CameraMods.Zoom.multiplier() + ")");
				System.out.println("[AirClient] HUD hidden: post effects applied " + gg.airclient.compat.Compat.appliedPostEffects() + ", zoom multiplier " + CameraMods.Zoom.multiplier());
				Compat.screenshot("air-f1");
				CameraMods.Zoom.forced = false;
				phase = 81;
				wait = 10;
			}
			case 81 -> {
				Compat.screenshot("air-f1-shaders");
				gg.airclient.compat.Compat.setHudHidden(false);
				phase = 82;
				wait = 6;
			}
			case 50 -> {
				keyMinZoom = Math.min(keyMinZoom, CameraMods.Zoom.multiplier());
				keyFreelook |= CameraMods.Freelook.active();
				if (keyExit < 0 && System.currentTimeMillis() - keysStarted < 20_000) return;
				System.out.println("[AirClient] real keys: script exit " + keyExit + ", zoom multiplier went down to " + keyMinZoom + ", freelook seen " + keyFreelook + ", window focused " + mc.isWindowActive());
				expect(keyExit == 0, "real key test did not run (exit " + keyExit + ", game window not in the foreground?)");
				if (keyExit == 0) {
					expect(keyMinZoom < 0.5f, "holding C did not zoom (multiplier stayed at " + keyMinZoom + ")");
					expect(keyFreelook, "holding Left Alt did not start freelook");
				}
				phase = 25;
				wait = 10;
			}
			case 6 -> {
				expect(Compat.screen() instanceof ModuleMenuScreen, "module menu did not open");
				Compat.screenshot("air-menu");
				phase = 7;
				wait = 6;
			}
			case 7 -> {
				Compat.setScreen(new ModuleMenuScreen(AirClient.modules().get("target-hud")));
				phase = 8;
				wait = 12;
			}
			case 8 -> {
				Compat.screenshot("air-settings");
				phase = 9;
				wait = 6;
			}
			case 9 -> {
				Compat.setScreen(new HudEditorScreen());
				phase = 10;
				wait = 12;
			}
			case 10 -> {
				expect(Compat.screen() instanceof HudEditorScreen, "HUD editor did not open");
				Compat.screenshot("air-editor");
				phase = 11;
				wait = 10;
			}
			case 11 -> {
				// switching profiles must apply and persist
				String before = AirClient.config().activeId();
				AirClient.config().switchProfile("minimal");
				long on = AirClient.modules().all().stream().filter(Module::enabled).count();
				expect(on > 0 && on < 14, "profile switch did not apply (enabled=" + on + ")");
				AirClient.config().switchProfile(before);
				Compat.setScreen(null);
				phase = 12;
				wait = 10;
			}
			case 100 -> {
				// visual pack: everything on, in survival so the experience bar and a real totem pop exist
				for (String id : PACK) AirClient.config().setEnabled(AirClient.modules().get(id), true);
				Module we = AirClient.modules().get("world-effects");
				for (String k : new String[]{"leaves", "bubbles", "souls", "shards", "moths", "runes", "pillars", "rifts"}) AirClient.config().set(we, k, true);
				AirClient.config().set(we, "density", 3.0);
				AirClient.config().set(AirClient.modules().get("shooting-stars"), "nightOnly", false);
				AirClient.config().set(AirClient.modules().get("viewmodel"), "mainX", 0.12);
				AirClient.config().set(AirClient.modules().get("viewmodel"), "mainY", -0.08);
				AirClient.config().set(AirClient.modules().get("attack-indicator"), "hideWhenReady", false);
				AirClient.modules().get(gg.airclient.modules.HudExtras.AttackIndicator.class).debugProgress = 0.6f;
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				// a clean screen for the pack: no other HUD elements, no shader sky, no command feedback in chat
				for (gg.airclient.core.HudModule h : AirClient.modules().hud()) {
					if (h.enabled() && !h.id().equals("xp-bar")) {
						hiddenHud.add(h);
						AirClient.config().setEnabled(h, false);
					}
				}
				for (String id : PACK_QUIET) {
					Module m = AirClient.modules().get(id);
					if (m.enabled()) {
						hiddenHud.add(m);
						AirClient.config().setEnabled(m, false);
					}
				}
				cmd("gamerule send_command_feedback false");
				gg.airclient.compat.Compat.chat().clearMessages(false);
				cmd("gamemode survival");
				cmd("xp set @s 17 levels");
				cmd("xp set @s 4 points");
				cmd("item replace entity @s weapon.offhand with totem_of_undying");
				cmd("summon item ~1.5 ~1 ~3 {Item:{id:\"minecraft:diamond_sword\",count:1}}");
				cmd("summon item ~-1.5 ~1 ~3 {Item:{id:\"minecraft:stone\",count:1}}");
				cmd("time set noon");
				cmd("tp @s ~ ~3 ~ 0 8");
				gg.airclient.modules.HudExtras.Waypoints wp = AirClient.modules().get(gg.airclient.modules.HudExtras.Waypoints.class);
				wp.add("Base", mc.player.position().add(0, 0, 9), false);
				wp.onKey();
				packCam = 0f;
				phase = 101;
				wait = 45;
			}
			case 101 -> {
				gg.airclient.modules.HudExtras.Waypoints wp = AirClient.modules().get(gg.airclient.modules.HudExtras.Waypoints.class);
				expect(wp.here().size() == 2, "waypoints: expected 2 marks, found " + wp.here().size());
				expect(AirClient.modules().get(gg.airclient.modules.HudExtras.XpBar.class).hidesVanilla(), "xp bar does not hide the vanilla bar");
				expect(mc.player.experienceLevel == 17, "xp level not applied (" + mc.player.experienceLevel + ")");
				expect(mc.options.attackIndicator().get() == net.minecraft.client.AttackIndicatorStatus.OFF, "vanilla attack indicator still on");
				expect(mc.options.cloudStatus().get() == net.minecraft.client.CloudStatus.OFF, "clouds still on");
				expect(AirClient.modules().get(gg.airclient.modules.WorldTweaks.ItemPhysics.class).flat > 0, "item physics: no dropped item was drawn lying flat (item states seen: " + AirClient.modules().get(gg.airclient.modules.WorldTweaks.ItemPhysics.class).seen + ")");
				expect(AirClient.modules().get(gg.airclient.modules.WorldFx.JumpCircles.class).fired > 0, "jump circles did not react to the landing");
				expect(AirClient.modules().get(gg.airclient.modules.WorldFx.LandingFx.class).fired > 0, "landing fx did not react to the landing");
				expect(packCam < -0.01f, "camera motion: no dip after landing (lowest offset " + packCam + ")");
				expect(mc.level.getRainLevel(1f) > 0.3f, "storm: no local rain (" + mc.level.getRainLevel(1f) + ")");
				System.out.println("[AirClient] pack: vanilla particles with No Particles on: " + mc.particleEngine.countParticles() + ", camera dip " + packCam + ", rain " + mc.level.getRainLevel(1f));
				expect(!mc.particleEngine.countParticles().matches(".*[1-9].*"), "no particles: the engine still holds " + mc.particleEngine.countParticles());
				Compat.screenshot("air-pack-first");
				mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
				cmd("damage @s 1000");
				phase = 102;
				wait = 9;
			}
			case 102 -> {
				expect(AirClient.modules().get(gg.airclient.modules.WorldFx.TotemParticles.class).fired > 0, "totem particles did not react to a real totem pop");
				expect(mc.player.isAlive(), "the totem did not save the test player");
				Compat.screenshot("air-pack-totem");
				cmd("gamemode creative");
				cmd("summon tnt ~ ~ ~7 {fuse:8}");
				phase = 103;
				wait = 13;
			}
			case 103 -> {
				expect(AirClient.modules().get(gg.airclient.modules.WorldFx.ExplosionFx.class).fired > 0, "explosion fx did not react to a real explosion");
				Compat.screenshot("air-pack-explosion");
				AirClient.modules().get(gg.airclient.modules.WorldTweaks.Storm.class).flash();
				gg.airclient.modules.WorldFx.ShootingStars stars = AirClient.modules().get(gg.airclient.modules.WorldFx.ShootingStars.class);
				for (int i = 0; i < 10; i++) stars.spawn();
				packWalk = 14;
				phase = 104;
				wait = 0;
			}
			case 104 -> {
				// walk forward a little so the trail and the footprints have something to draw
				if (packWalk-- > 0) {
					cmd("tp @s ~ ~ ~0.35");
					if (packWalk % 3 == 0) AirClient.modules().get(gg.airclient.modules.WorldFx.Footsteps.class).add(mc.player.getX(), mc.player.getY(), mc.player.getZ(), 0f);
					if (packWalk == 4) AirClient.modules().get(gg.airclient.modules.WorldFx.JumpCircles.class).emit(mc.player.position());
					return;
				}
				expect(AirClient.modules().get(gg.airclient.modules.WorldFx.PlayerTrails.class).count() > 3, "player trail has no points after walking");
				expect(AirClient.modules().get(gg.airclient.modules.WorldFx.Footsteps.class).count() > 0, "no footprints after walking");
				expect(AirClient.modules().get(gg.airclient.modules.WorldTweaks.Storm.class).flashes > 0, "storm: no lightning flash");
				System.out.println("[AirClient] pack: shooting stars alive " + AirClient.modules().get(gg.airclient.modules.WorldFx.ShootingStars.class).count() + ", air particles " + Fx.count());
				Compat.screenshot("air-pack-third");
				for (int i = 0; i < 40; i++) gg.airclient.modules.WorldFx.ShootingStars.class.cast(AirClient.modules().get("shooting-stars")).spawn();
				cmd("tp @s ~ ~ ~ 0 -35");
				phase = 105;
				wait = 6;
			}
			case 105 -> {
				Compat.screenshot("air-pack-sky");
				cmd("tp @s ~ ~ ~ 0 5");
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				net.minecraft.world.item.ItemStack box = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("red_shulker_box")));
				box.set(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(
						new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 12), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_APPLE, 3),
						new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ENDER_PEARL, 16), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD))));
				expect(gg.airclient.modules.HudExtras.ShulkerPreview.contents(box) != null, "shulker preview cannot read a filled shulker box");
				expect(gg.airclient.modules.HudExtras.ShulkerPreview.contents(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHEST)) == null, "shulker preview reacts to a chest");
				AirClient.modules().get(gg.airclient.modules.HudExtras.ShulkerPreview.class).debugStack = box;
				Compat.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
				phase = 106;
				wait = 8;
			}
			case 106 -> {
				gg.airclient.modules.HudExtras.ShulkerPreview sp = AirClient.modules().get(gg.airclient.modules.HudExtras.ShulkerPreview.class);
				expect(sp.drawn > 0, "shulker preview was not drawn");
				Compat.screenshot("air-pack-shulker");
				sp.debugStack = null;
				Compat.setScreen(null);
				// weather and ambience off for a clean look through the water
				for (String id : new String[]{"storm", "world-effects", "no-particles"}) AirClient.config().setEnabled(AirClient.modules().get(id), false);
				cmd("fill ~-4 ~ ~-4 ~4 ~4 ~12 water");
				phase = 107;
				wait = 30;
			}
			case 107 -> {
				Compat.screenshot("air-pack-water-clear");
				AirClient.config().setEnabled(AirClient.modules().get("clear-water"), false);
				phase = 108;
				wait = 12;
			}
			case 108 -> {
				Compat.screenshot("air-pack-water-vanilla");
				AirClient.config().setEnabled(AirClient.modules().get("clear-water"), true);
				cmd("fill ~-4 ~ ~-4 ~4 ~4 ~12 air");
				AirClient.modules().get(gg.airclient.modules.HudExtras.AttackIndicator.class).debugProgress = -1f;
				gg.airclient.modules.HudExtras.KeySounds keys = AirClient.modules().get(gg.airclient.modules.HudExtras.KeySounds.class);
				keys.click();
				for (Module h : hiddenHud) AirClient.config().setEnabled(h, true);
				hiddenHud.clear();
				expect(keys.played > 0, "key sound was not played");
				phase = 130;
				wait = 2;
			}
			case 130 -> {
				// second wave: everything on, clean screen, an enchanted sword, a test skin and a pet
				for (gg.airclient.core.HudModule h : AirClient.modules().hud()) {
					if (h.enabled()) {
						hiddenHud.add(h);
						AirClient.config().setEnabled(h, false);
					}
				}
				for (String id : PACK_QUIET) {
					Module m = AirClient.modules().get(id);
					if (m.enabled()) {
						hiddenHud.add(m);
						AirClient.config().setEnabled(m, false);
					}
				}
				for (String id : new String[]{"world-effects", "storm", "player-trails", "halo", "china-hat", "shooting-stars", "footsteps", "waypoints"}) AirClient.config().setEnabled(AirClient.modules().get(id), false);
				// the knife has its own inspect trick; the plain sword is needed for Sword Inspect
				for (String id : new String[]{"knife", "hitboxes", "block-outline", "custom-sky"}) {
					Module m = AirClient.modules().get(id);
					if (m.enabled()) {
						hiddenHud.add(m);
						AirClient.config().setEnabled(m, false);
					}
				}
				// a fresh, open spot: a stone floor with pillars at several distances (depth of field, sun rays, fog)
				cmd("tp @s ~80 ~12 ~");
				try {
					java.nio.file.Path dir = AirClient.config().dir().resolve("skins");
					java.nio.file.Files.createDirectories(dir);
					com.mojang.blaze3d.platform.NativeImage img = new com.mojang.blaze3d.platform.NativeImage(64, 64, true);
					for (int y = 0; y < 64; y++)
						for (int x = 0; x < 64; x++) img.setPixel(x, y, 0xFF000000 | (y < 16 ? 0xF2C9A0 : y < 32 ? (x / 4 % 2 == 0 ? 0x2FA8FF : 0x1C6FD0) : 0xFF5C7A));
					img.writeToFile(dir.resolve("selftest.png"));
					img.close();
				} catch (Exception e) {
					problems.add("could not write the test skin: " + e);
				}
				for (String id : WAVE2) AirClient.config().setEnabled(AirClient.modules().get(id), true);
				AirClient.config().set(AirClient.modules().get("name-changer"), "name", "AirTester");
				AirClient.config().set(AirClient.modules().get("skin-changer"), "source", "file");
				AirClient.config().set(AirClient.modules().get("skin-changer"), "file", "selftest.png");
				AirClient.config().set(AirClient.modules().get("enchant-glint"), "color", "red");
				AirClient.config().set(AirClient.modules().get("depth-of-field"), "focus", "distance");
				AirClient.config().set(AirClient.modules().get("depth-of-field"), "distance", 2.0);
				AirClient.config().set(AirClient.modules().get("depth-of-field"), "range", 1.0);
				AirClient.config().set(AirClient.modules().get("sun-rays"), "strength", 1.5);
				AirClient.config().set(AirClient.modules().get("pets"), "name", "Mochi");
				AirClient.modules().get(gg.airclient.modules.Ambience.BiomeAmbience.class).forced = "meadow";
				AirClient.modules().get(gg.airclient.modules.Viewmodel.SwordInspect.class).debugT = 0.3f;
				cmd("item replace entity @s weapon.mainhand with diamond_sword[enchantments={sharpness:5}]");
				cmd("time set 1200");
				phase = 129;
				wait = 40;
			}
			case 129 -> {
				cmd("fill ~-12 ~-1 ~-12 ~24 ~-1 ~12 stone");
				cmd("fill ~-12 ~ ~-12 ~24 ~14 ~12 air");
				cmd("fill ~3 ~ ~-3 ~3 ~2 ~-3 oak_log");
				cmd("fill ~8 ~ ~2 ~8 ~5 ~2 oak_log");
				cmd("fill ~14 ~ ~-4 ~14 ~8 ~-4 stone_bricks");
				cmd("fill ~20 ~ ~1 ~20 ~9 ~2 stone_bricks");
				cmd("fill ~22 ~6 ~-6 ~22 ~7 ~6 stone_bricks");
				cmd("fill ~-6 ~ ~6 ~-6 ~3 ~6 oak_log");
				cmd("tp @s ~ ~ ~ -90 -14");
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				phase = 131;
				wait = 220; // the glint pack reloads resources
			}
			case 131 -> {
				expect(AirClient.modules().get(gg.airclient.modules.Personal.EnchantGlint.class).packActive(), "enchant glint pack is not active");
				gg.airclient.modules.Personal.SkinChanger skin = AirClient.modules().get(gg.airclient.modules.Personal.SkinChanger.class);
				expect(skin.loaded(), "skin changer did not load the PNG (" + skin.status() + ")");
				expect(AirClient.modules().get(gg.airclient.modules.Pets.Pet.class).entity() != null && mc.level.getEntity(AirClient.modules().get(gg.airclient.modules.Pets.Pet.class).entity().getId()) != null, "pet was not created");
				expect(mc.crosshairPickEntity == null || !gg.airclient.modules.Pets.isPet(mc.crosshairPickEntity), "the pet can be targeted");
				String own = mc.player.getGameProfile().name();
				String renamed = gg.airclient.modules.Personal.rename(net.minecraft.network.chat.Component.literal("<" + own + "> hello"), "chat").getString();
				expect(renamed.equals("<AirTester> hello"), "name changer: chat line became " + renamed);
				gg.airclient.compat.Compat.chatMessage(net.minecraft.network.chat.Component.literal("Air Client: hello " + own));
				expect(gg.airclient.compat.Compat.tabList() != null, "tab list missing");
				expect(AirClient.modules().get(gg.airclient.modules.Ambience.BiomeAmbience.class).spawned > 0, "biome ambience spawned nothing");
				expect(AirClient.modules().get(gg.airclient.modules.Ambience.MoneyRain.class).enabled(), "money rain off");
				System.out.println("[AirClient] wave2: skin " + skin.status() + ", pet " + AirClient.modules().get(gg.airclient.modules.Pets.Pet.class).entity() + ", ambience particles " + AirClient.modules().get(gg.airclient.modules.Ambience.BiomeAmbience.class).spawned);
				Compat.screenshot("air-wave2-first");
				AirClient.modules().get(gg.airclient.modules.Viewmodel.SwordInspect.class).debugT = -1f;
				AirClient.config().setEnabled(AirClient.modules().get("depth-of-field"), false);
				AirClient.config().setEnabled(AirClient.modules().get("sun-rays"), false);
				AirClient.config().setEnabled(AirClient.modules().get("money-rain"), false);
				AirClient.config().setEnabled(AirClient.modules().get("biome-ambience"), false);
				cmd("time set 6000");
				cmd("tp @s ~ ~ ~ -60 15");
				mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
				phase = 132;
				wait = 90; // standing still long enough for the pet to sit
			}
			case 132 -> {
				Compat.screenshot("air-wave2-pet");
				System.out.println("[AirClient] wave2: skin in use " + mc.player.getSkin().body() + ", default " + net.minecraft.client.resources.DefaultPlayerSkin.get(mc.player.getUUID()).body());
				// a real username lookup through Mojang's public profile API
				AirClient.config().set(AirClient.modules().get("skin-changer"), "source", "username");
				AirClient.config().set(AirClient.modules().get("skin-changer"), "username", "jeb_");
				phase = 133;
				wait = 140;
			}
			case 133 -> {
				gg.airclient.modules.Personal.SkinChanger skin = AirClient.modules().get(gg.airclient.modules.Personal.SkinChanger.class);
				System.out.println("[AirClient] wave2: username skin lookup: " + skin.status());
				expect(skin.loaded(), "skin changer: username lookup did not load (" + skin.status() + ")");
				Compat.screenshot("air-wave2-username");
				AirClient.config().setEnabled(AirClient.modules().get("skin-changer"), false);
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				AirClient.config().set(AirClient.modules().get("fog-control"), "start", 0.0);
				AirClient.config().set(AirClient.modules().get("fog-control"), "end", 0.1);
				cmd("tp @s ~ ~ ~ -90 2");
				phase = 134;
				wait = 10;
			}
			case 134 -> {
				Compat.screenshot("air-wave2-fog");
				System.out.println("[AirClient] wave2: particles near the camera: " + Fx.nearCamera(4));
				AirClient.config().setEnabled(AirClient.modules().get("fog-control"), false);
				AirClient.modules().get(gg.airclient.modules.Ambience.Constellations.class).debugAlways = false;
				cmd("time set 18000");
				cmd("tp @s ~ ~ ~ 0 -89");
				phase = 135;
				wait = 12;
			}
			case 135 -> {
				expect(AirClient.modules().get(gg.airclient.modules.Ambience.Constellations.class).drawnStars > 0, "constellations: no stars on screen at midnight");
				Compat.screenshot("air-wave2-night");
				cmd("time set 6000");
				cmd("tp @s ~ ~ ~ -90 5");
				cmd("gamemode survival");
				cmd("effect give @s fire_resistance 60 0");
				cmd("setblock ~ ~ ~ fire");
				AirClient.config().set(AirClient.modules().get("low-fire"), "amount", 0.45);
				System.out.println("[AirClient] wave2: air particles before the fire test " + Fx.count());
				Fx.clear();
				phase = 136;
				wait = 30;
			}
			case 136 -> {
				expect(mc.player.isOnFire(), "fire test: the player is not burning");
				System.out.println("[AirClient] wave2: air particles during the fire test " + Fx.count());
				Compat.screenshot("air-wave2-fire-low");
				AirClient.config().setEnabled(AirClient.modules().get("low-fire"), false);
				phase = 137;
				wait = 6;
			}
			case 137 -> {
				Compat.screenshot("air-wave2-fire-vanilla");
				AirClient.config().setEnabled(AirClient.modules().get("low-fire"), true);
				cmd("setblock ~ ~ ~ air");
				cmd("gamemode creative");
				cmd("effect clear @s fire_resistance");
				for (Module h : hiddenHud) AirClient.config().setEnabled(h, true);
				hiddenHud.clear();
				AirClient.modules().get(gg.airclient.modules.Ambience.BiomeAmbience.class).forced = null;
				Compat.setScreen(new ModuleMenuScreen());
				expect(AirClient.modules().get(gg.airclient.modules.Personal.MenuSounds.class).played > 0, "menu sound did not play when the menu opened");
				Compat.setScreen(null);
				phase = 140;
				wait = 5;
			}
			case 140 -> {
				// lyrics: the LRC parser, then the real Windows media reader
				java.util.List<gg.airclient.modules.Media.Line> parsed = gg.airclient.modules.Media.parseLrc("[00:01.00]one\n[00:02.50][00:04.00]two\nno stamp\n[00:03.2]three");
				expect(parsed.size() == 4 && parsed.get(0).atMs() == 1000 && parsed.get(1).atMs() == 2500 && parsed.get(2).atMs() == 3200 && parsed.get(3).atMs() == 4000,
						"lyrics: LRC parsing is wrong: " + parsed);
				java.util.List<gg.airclient.modules.Media.Line> words = gg.airclient.modules.Media.parseLrc("[00:10.00] <00:10.00> Never <00:10.50> gonna <00:11.00> give");
				expect(words.size() == 1 && words.get(0).text().equals("Never gonna give") && words.get(0).sungChars(10600) == "Never gonna ".length() && words.get(0).sungChars(9000) == 0,
						"lyrics: word timing is wrong: " + (words.isEmpty() ? "none" : words.get(0).text() + " " + words.get(0).sungChars(10600)));
				boolean[] rep = gg.airclient.modules.Media.repeatFlags(gg.airclient.modules.Media.parseLrc("[00:01.00]Never gonna give you up\n[00:02.00]\n[00:03.00]Other line\n[00:04.00]never  gonna give you up!\n[00:05.00]\n[00:06.00]Other line"));
				expect(java.util.Arrays.equals(rep, new boolean[]{false, false, false, true, false, true}), "lyrics: repeated lines detected wrongly: " + java.util.Arrays.toString(rep));
				expect(gg.airclient.modules.Media.cleanTitle("Never Gonna Give You Up - 2022 Remaster").equals("Never Gonna Give You Up") && gg.airclient.modules.Media.cleanTitle("Song (feat. Someone)").equals("Song")
						&& gg.airclient.modules.Media.cleanTitle("Song (Live)").equals("Song") && gg.airclient.modules.Media.cleanTitle("Remix (Club Mix)").equals("Remix (Club Mix)"), "lyrics: title cleanup is wrong: " + gg.airclient.modules.Media.cleanTitle("Never Gonna Give You Up - 2022 Remaster"));
				expect(gg.airclient.modules.Media.mainArtist("Rick Astley, Someone & Other").equals("Rick Astley") && gg.airclient.modules.Media.mainArtist("A feat. B").equals("A"), "lyrics: artist cleanup is wrong");
				expect(gg.airclient.modules.Media.lineAt(parsed, 3000) == 1 && gg.airclient.modules.Media.lineAt(parsed, 500) == -1, "lyrics: line lookup by time is wrong");
				for (Module h : AirClient.modules().hud()) {
					if (h.enabled()) {
						hiddenHud.add(h);
						AirClient.config().setEnabled(h, false);
					}
				}
				AirClient.config().setEnabled(AirClient.modules().get("lyrics"), true);
				AirClient.config().set(AirClient.modules().get("lyrics"), "player", "any");
				AirClient.config().set(AirClient.modules().get("lyrics"), "title", true);
				AirClient.config().set(AirClient.modules().get("lyrics"), "mode", "hud");
				AirClient.config().set(AirClient.modules().get("lyrics"), "preset", "custom");
				AirClient.config().set(AirClient.modules().get("lyrics"), "font", "minecraft");
				gg.airclient.modules.Media.debugTrack = null;
				gg.airclient.modules.Media.track();
				lyricsLookup = null;
				new Thread(() -> {
					try {
						lyricsLookup = gg.airclient.modules.Media.lookup("Rick Astley", "Never Gonna Give You Up", "Whenever You Need Somebody", 213000);
					} catch (Exception e) {
						lyricsError = String.valueOf(e);
					}
				}, "self-test lyrics").start();
				phase = 141;
				wait = 100;
			}
			case 141 -> {
				// PowerShell needs a few seconds to start; wait up to 20 s for the first line
				if (!gg.airclient.modules.Media.readerStatus().equals("running") && readerWait++ < 20) {
					wait = 20;
					return;
				}
				// only whether the reader runs is logged, never what is playing on this PC
				System.out.println("[AirClient] lyrics: media reader " + gg.airclient.modules.Media.readerStatus() + ", last line " + (System.currentTimeMillis() - gg.airclient.modules.Media.lastLineAt()) + " ms ago, lrclib " + (lyricsLookup == null ? "no answer " + lyricsError : lyricsLookup.synced().size() + " synced lines"));
				expect(gg.airclient.modules.Media.readerStatus().equals("running") && System.currentTimeMillis() - gg.airclient.modules.Media.lastLineAt() < 3000, "lyrics: the Windows media reader is not running (" + gg.airclient.modules.Media.readerStatus() + ")");
				expect(lyricsLookup != null && lyricsLookup.synced().size() > 20, "lyrics: lrclib.net lookup failed (" + lyricsError + ")");
				// a song for the HUD: 43 s into the track, playing
				gg.airclient.modules.Media.debugTrack = new gg.airclient.modules.Media.Track("Spotify.exe", "Never Gonna Give You Up", "Rick Astley", "Whenever You Need Somebody", true, 43000, 213000, System.currentTimeMillis());
				phase = 142;
				wait = 120;
			}
			case 142 -> {
				gg.airclient.modules.Media.Lyrics ly = AirClient.modules().get(gg.airclient.modules.Media.Lyrics.class);
				expect(ly.status().equals("synced"), "lyrics HUD did not load synced lyrics (" + ly.status() + ")");
				Compat.screenshot("air-lyrics");
				// the world mode: each line appears ahead and stays put
				AirClient.config().set(AirClient.modules().get("lyrics"), "mode", "world");
				AirClient.config().set(AirClient.modules().get("lyrics"), "preset", "edit");
				AirClient.config().set(AirClient.modules().get("lyrics"), "font", "inter");
				AirClient.config().set(AirClient.modules().get("lyrics"), "effect", "outline");
				AirClient.config().set(AirClient.modules().get("lyrics"), "spread", 0.0);
				cmd("tp @s ~ ~ ~ -90 0");
				gg.airclient.modules.Media.debugTrack = new gg.airclient.modules.Media.Track("Spotify.exe", "Never Gonna Give You Up", "Rick Astley", "Whenever You Need Somebody", true, 18500, 213000, System.currentTimeMillis());
				phase = 144;
				wait = 30;
			}
			case 144 -> {
				gg.airclient.modules.Media.Lyrics ly = AirClient.modules().get(gg.airclient.modules.Media.Lyrics.class);
				expect(ly.worldDrawn > 0, "lyrics in the world: nothing drawn");
				expect(ly.sparksFired > 0, "lyrics: no sparks with the edit preset");
				Compat.screenshot("air-lyrics-world");
				AirClient.config().set(AirClient.modules().get("lyrics"), "preset", "neon");
				// turn and jump to the next line: it must appear in the new direction while the old one fades
				cmd("tp @s ~ ~ ~ -40 0");
				gg.airclient.modules.Media.debugTrack = new gg.airclient.modules.Media.Track("Spotify.exe", "Never Gonna Give You Up", "Rick Astley", "Whenever You Need Somebody", true, 43000, 213000, System.currentTimeMillis());
				AirClient.config().set(AirClient.modules().get("lyrics"), "font", "audiowide");
				AirClient.config().set(AirClient.modules().get("lyrics"), "effect", "glow");
				phase = 145;
				wait = 6;
			}
			case 145 -> {
				Compat.screenshot("air-lyrics-world-turn");
				AirClient.config().set(AirClient.modules().get("lyrics"), "preset", "custom");
				phase = 147;
				wait = 40;
			}
			case 147 -> {
				gg.airclient.modules.Media.Lyrics ly = AirClient.modules().get(gg.airclient.modules.Media.Lyrics.class);
				Compat.screenshot("air-lyrics-world-font");
				expect(ly.worldDrawn > 0, "lyrics in the world: nothing drawn after turning");
				// hide repeats: jump to the first line that repeats an earlier one; no new line may appear for it
				AirClient.config().set(AirClient.modules().get("lyrics"), "hideRepeats", true);
				java.util.List<gg.airclient.modules.Media.Line> song = ly.found().synced();
				boolean[] again = gg.airclient.modules.Media.repeatFlags(song);
				repeatAt = -1;
				for (int i = 0; i < again.length && repeatAt < 0; i++) if (again[i]) repeatAt = i;
				expect(repeatAt > 0, "lyrics: the test song has no repeated line");
				linesBefore = ly.linesAdded;
				if (repeatAt > 0) {
					long at = song.get(repeatAt).atMs() + 100;
					gg.airclient.modules.Media.debugTrack = new gg.airclient.modules.Media.Track("Spotify.exe", "Never Gonna Give You Up", "Rick Astley", "Whenever You Need Somebody", false, at, 213000,
							System.currentTimeMillis());
				}
				phase = 148;
				wait = 10;
			}
			case 148 -> {
				gg.airclient.modules.Media.Lyrics ly = AirClient.modules().get(gg.airclient.modules.Media.Lyrics.class);
				if (repeatAt > 0) {
					String repeated = ly.found().synced().get(repeatAt).text();
					System.out.println("[AirClient] lyrics: repeated line " + repeatAt + " \"" + repeated + "\" -> newest world line \"" + ly.newestWorldLine() + "\"");
					// jumping onto the repeated line must not put a new line into the world
					expect(ly.linesAdded == linesBefore, "lyrics: a repeated line was shown again with hide repeats on (" + (ly.linesAdded - linesBefore) + " new lines)");
				}
				AirClient.config().set(AirClient.modules().get("lyrics"), "hideRepeats", false);
				// "line": when the next line appears, the sung one is gone at once
				AirClient.config().set(AirClient.modules().get("lyrics"), "sung", "line");
				AirClient.config().set(AirClient.modules().get("lyrics"), "preset", "edit");
				gg.airclient.modules.Media.debugTrack = new gg.airclient.modules.Media.Track("Spotify.exe", "Never Gonna Give You Up", "Rick Astley", "Whenever You Need Somebody", true, 44500, 213000, System.currentTimeMillis());
				phase = 149;
				wait = 70;
			}
			case 149 -> {
				gg.airclient.modules.Media.Lyrics ly = AirClient.modules().get(gg.airclient.modules.Media.Lyrics.class);
				System.out.println("[AirClient] lyrics: sung=line -> lines in the world: " + ly.phraseCount() + ", newest \"" + ly.newestWorldLine() + "\"");
				expect(ly.phraseCount() == 1, "lyrics: with sung=line the sung line is still shown (" + ly.phraseCount() + " lines)");
				Compat.screenshot("air-lyrics-sung-line");
				AirClient.config().set(AirClient.modules().get("lyrics"), "sung", "words");
				gg.airclient.modules.Media.debugTrack = new gg.airclient.modules.Media.Track("Spotify.exe", "Never Gonna Give You Up", "Rick Astley", "Whenever You Need Somebody", true, 47600, 213000, System.currentTimeMillis());
				phase = 150;
				wait = 24;
			}
			case 150 -> {
				Compat.screenshot("air-lyrics-sung-words");
				AirClient.config().set(AirClient.modules().get("lyrics"), "sung", "fade");
				AirClient.config().set(AirClient.modules().get("lyrics"), "preset", "custom");
				// the 3D word style ported from Versefall: words scattered around the crosshair
				AirClient.config().set(AirClient.modules().get("lyrics"), "worldStyle", "versefall");
				AirClient.config().set(AirClient.modules().get("lyrics"), "font", "exo2");
				gg.airclient.modules.Media.debugTrack = new gg.airclient.modules.Media.Track("Spotify.exe", "Never Gonna Give You Up", "Rick Astley", "Whenever You Need Somebody", true, 43200,
						213000, System.currentTimeMillis());
				phase = 151;
				wait = 30;
			}
			case 151 -> {
				System.out.println("[AirClient] versefall lyrics: words drawn " + gg.airclient.modules.VerseLyrics.drawnLastFrame + ", pieces " + gg.airclient.modules.VerseLyrics.pieceCount());
				expect(gg.airclient.modules.VerseLyrics.drawnLastFrame > 0, "versefall lyrics: no 3D words drawn");
				Compat.screenshot("air-lyrics-versefall");
				AirClient.config().set(AirClient.modules().get("lyrics"), "vfLayout", "row");
				gg.airclient.modules.Media.debugTrack = new gg.airclient.modules.Media.Track("Spotify.exe", "Never Gonna Give You Up", "Rick Astley", "Whenever You Need Somebody", true, 47500,
						213000, System.currentTimeMillis());
				phase = 152;
				wait = 36;
			}
			case 152 -> {
				expect(gg.airclient.modules.VerseLyrics.drawnLastFrame > 0, "versefall lyrics: no 3D words drawn in a row");
				Compat.screenshot("air-lyrics-versefall-row");
				AirClient.config().set(AirClient.modules().get("lyrics"), "vfLayout", "scatter");
				AirClient.config().set(AirClient.modules().get("lyrics"), "worldStyle", "air");
				// the four skies ported from Versefall
				Module sh = AirClient.modules().get("shaders");
				AirClient.config().setEnabled(sh, true);
				AirClient.config().set(sh, "look", "custom");
				AirClient.config().set(sh, "skyIntensity", 1.0);
				AirClient.config().setEnabled(AirClient.modules().get("lyrics"), false);
				cmd("time set 18000");
				cmd("tp @s ~ ~ ~ 40 -28");
				skyStep = 0;
				phase = 153;
				wait = 4;
			}
			case 153 -> {
				String[] skies = {"northern", "starfall", "storm", "blackhole"};
				if (skyStep > 0) Compat.screenshot("air-sky-" + skies[skyStep - 1]);
				if (skyStep < skies.length) {
					AirClient.config().set(AirClient.modules().get("shaders"), "sky", skies[skyStep]);
					if (skies[skyStep].equals("storm")) cmd("time set 3000");
					skyStep++;
					wait = 14;
					return;
				}
				AirClient.config().set(AirClient.modules().get("shaders"), "look", System.getProperty("air.look", "ember"));
				AirClient.config().setEnabled(AirClient.modules().get("lyrics"), true);
				cmd("time set 6000");
				cmd("tp @s ~ ~ ~ -90 0");
				// the screen visuals ported from Versefall, all at once
				for (String id : new String[]{"title-drop", "lyric-pulse", "song-progress", "album-glow", "music-notes", "visualizer", "hit-markers", "kill-streak", "death-effect"})
					AirClient.config().setEnabled(AirClient.modules().get(id), true);
				gg.airclient.modules.Media.debugTrack = new gg.airclient.modules.Media.Track("Spotify.exe", "Never Gonna Give You Up", "Rick Astley", "Whenever You Need Somebody", true, 60000,
						213000, System.currentTimeMillis());
				phase = 154;
				wait = 30;
			}
			case 154 -> {
				AirClient.modules().get(gg.airclient.modules.VerseVisuals.TitleDrop.class).debugStart = System.currentTimeMillis() - 900;
				gg.airclient.modules.Media.lineStartedAt = System.currentTimeMillis() - 150;
				AirClient.modules().get(gg.airclient.modules.VerseVisuals.HitMarkers.class).debugHit(true);
				gg.airclient.modules.VerseVisuals.KillStreak ks = AirClient.modules().get(gg.airclient.modules.VerseVisuals.KillStreak.class);
				ks.kill("Husk");
				ks.kill("Zombie");
				phase = 155;
				wait = 8;
			}
			case 155 -> {
				expect(AirClient.modules().get(gg.airclient.modules.VerseVisuals.HitMarkers.class).shown > 0, "hit marker was not drawn");
				expect("DOUBLE KILL".equals(AirClient.modules().get(gg.airclient.modules.VerseVisuals.KillStreak.class).lastTitle), "kill streak title: "
						+ AirClient.modules().get(gg.airclient.modules.VerseVisuals.KillStreak.class).lastTitle);
				expect(AirClient.modules().get(gg.airclient.modules.VerseVisuals.MusicNotes.class).spawned > 0, "music notes: none spawned");
				Compat.screenshot("air-vf-screen");
				deathStep = 0;
				phase = 156;
				wait = 2;
			}
			case 156 -> {
				gg.airclient.modules.VerseVisuals.DeathEffect de = AirClient.modules().get(gg.airclient.modules.VerseVisuals.DeathEffect.class);
				if (deathStep > 0) {
					expect(de.seconds() > 0.5f, "death effect " + deathStep + " is not playing");
					Compat.screenshot("air-death-" + gg.airclient.modules.VerseVisuals.DeathEffect.KINDS[deathStep - 1]);
				}
				if (deathStep < 4) {
					de.preview(deathStep);
					deathStep++;
					wait = deathStep == 3 ? 50 : 22;
					return;
				}
				for (String id : new String[]{"title-drop", "lyric-pulse", "song-progress", "album-glow", "music-notes", "visualizer", "hit-markers", "kill-streak", "death-effect"})
					AirClient.config().setEnabled(AirClient.modules().get(id), false);
				gg.airclient.modules.Media.debugTrack = null;
				killStep = -1;
				phase = 157;
				wait = 2;
			}
			case 157 -> {
				// Versefall kill effects, one screenshot each at a telling moment
				gg.airclient.modules.VerseKills.KillEffectsPlus kp = AirClient.modules().get(gg.airclient.modules.VerseKills.KillEffectsPlus.class);
				int[] at = {4, 12, 6, 10, 16, 7};
				if (killStep < 0) {
					AirClient.config().setEnabled(AirClient.modules().get("knife"), false);
					AirClient.config().setEnabled(kp, true);
					cmd("kill @e[type=!player]");
					cmd("time set 18000");
					cmd("tp @s ~ ~ ~ 0 8");
					killStep = 0;
					wait = 220;
					return;
				}
				if (killStep < 12) {
					int k = killStep / 2;
					if (killStep % 2 == 0) {
						kp.preview(k);
						wait = at[k];
					} else {
						expect(kp.active() > 0 && kp.drawnFrames > 0, "kill effect " + gg.airclient.modules.VerseKills.KINDS[k] + " not drawn");
						Compat.screenshot("air-kill-" + gg.airclient.modules.VerseKills.KINDS[k]);
						wait = 45;
					}
					killStep++;
					return;
				}
				expect(kp.spawned >= 6, "kill effects spawned: " + kp.spawned);
				AirClient.config().setEnabled(kp, false);
				cmd("time set 6000");
				phase = 158;
				wait = 30;
			}
			case 158 -> {
				// Shader ESP, Shader Hands, Swing Trail and Glass HUD together
				for (String id : new String[]{"shader-esp", "shader-hands", "swing-trail", "glass-hud"}) AirClient.config().setEnabled(AirClient.modules().get(id), true);
				AirClient.config().setEnabled(AirClient.modules().get("glass-player"), false);
				AirClient.config().set(AirClient.modules().get("shader-esp"), "targets", "both");
				cmd("summon husk ~-1.2 ~ ~3 {NoAI:1b,PersistenceRequired:1b}");
				cmd("summon pig ~1.4 ~ ~3.5 {NoAI:1b,PersistenceRequired:1b}");
				cmd("tp @s ~ ~ ~ 0 8");
				mc.player.getInventory().setSelectedSlot(7);
				AirClient.modules().get(gg.airclient.modules.Shade.SwingTrail.class).debugSweep = true;
				phase = 159;
				wait = 30;
			}
			case 159 -> {
				gg.airclient.modules.Shade.ShaderEsp esp = AirClient.modules().get(gg.airclient.modules.Shade.ShaderEsp.class);
				gg.airclient.modules.Shade.SwingTrail st = AirClient.modules().get(gg.airclient.modules.Shade.SwingTrail.class);
				expect(esp.shadedThisFrame > 0, "shader esp: no model shaded");
				expect(st.drawnFrames > 0, "swing trail not drawn");
				Compat.screenshot("air-vf-esp-hands");
				st.debugSweep = false;
				AirClient.config().setEnabled(AirClient.modules().get("swing-trail"), false);
				AirClient.config().set(AirClient.modules().get("shader-esp"), "fill", "aura");
				AirClient.config().set(AirClient.modules().get("shader-hands"), "fill", "glass");
				gg.airclient.modules.Shade.Afterimages ai = AirClient.modules().get(gg.airclient.modules.Shade.Afterimages.class);
				AirClient.config().setEnabled(ai, true);
				AirClient.config().set(ai, "life", 3.0);
				ai.debugGhost(-0.6, 2.6);
				ai.debugGhost(0.4, 3.4);
				ai.debugGhost(1.4, 4.2);
				phase = 160;
				wait = 10;
			}
			case 160 -> {
				gg.airclient.modules.Shade.Afterimages ai = AirClient.modules().get(gg.airclient.modules.Shade.Afterimages.class);
				expect(ai.drawn > 0, "afterimages: no ghost drawn");
				Compat.screenshot("air-vf-afterimages");
				System.out.println("[AirClient] shader hands: hand render type asked " + gg.airclient.modules.Shade.handCalls + " times");
				AirClient.config().setEnabled(AirClient.modules().get("shader-hands"), false);
				AirClient.config().setEnabled(AirClient.modules().get("aspect-ratio"), true);
				phase = 161;
				wait = 12;
			}
			case 161 -> {
				expect(Math.abs(gg.airclient.fx.Fx.stretchX - 1f) > 0.05f, "aspect ratio: no stretch " + gg.airclient.fx.Fx.stretchX);
				Compat.screenshot("air-vf-aspect");
				for (String id : new String[]{"shader-esp", "shader-hands", "glass-hud", "afterimages", "aspect-ratio"}) AirClient.config().setEnabled(AirClient.modules().get(id), false);
				AirClient.config().setEnabled(AirClient.modules().get("glass-player"), true);
				cmd("kill @e[type=!player]");
				vfStep = 0;
				phase = 162;
				wait = 4;
			}
			case 178 -> {
				// how much the module menu costs: frame rate without and with it, and draw calls per menu frame
				if (vfStep == 0) {
					Compat.setScreen(null);
					vfStep = 1;
					wait = 80;
					return;
				}
				if (vfStep == 1) {
					menuBaseFps = gg.airclient.track.Frames.avgFps(3f);
					Compat.setScreen(new gg.airclient.ui.ModuleMenuScreen());
					vfStep = 2;
					wait = 80;
					return;
				}
				if (vfStep == 2) {
					menuFps = gg.airclient.track.Frames.avgFps(3f);
					gg.airclient.gfx.UiFont.fills = 0;
					gg.airclient.gfx.UiFont.texts = 0;
					menuFramesAt = gg.airclient.track.Frames.count;
					menuHead = gg.airclient.track.Frames.head;
					vfStep = 3;
					wait = 20;
					return;
				}
				int frames = Math.max(1, (gg.airclient.track.Frames.head - menuHead + gg.airclient.track.Frames.CAP) % gg.airclient.track.Frames.CAP);
				expect(gg.airclient.gfx.UiFont.fills / frames < 3000, "module menu draws too much: " + gg.airclient.gfx.UiFont.fills / frames + " fills per frame");
				System.out.println("[AirClient] menu perf: " + Math.round(menuBaseFps) + " fps without, " + Math.round(menuFps) + " fps with the menu, " + gg.airclient.gfx.UiFont.fills / frames + " fills and " + gg.airclient.gfx.UiFont.texts / frames + " texts per frame");
				Compat.setScreen(null);
				vfStep = 0;
				if (!JUMP.isBlank()) {
					finish();
					return;
				}
				phase = 177;
				wait = 4;
			}
			case 177 -> {
				// the module menu itself: overview, a category and a module's settings
				if (vfStep == 0) {
					Compat.setScreen(new gg.airclient.ui.ModuleMenuScreen());
					vfStep = 1;
					wait = 40;
					return;
				}
				if (vfStep == 1) {
					Compat.screenshot("air-menu-all");
					Compat.setScreen(new gg.airclient.ui.ModuleMenuScreen(AirClient.modules().get("kill-effects-plus")));
					vfStep = 2;
					wait = 30;
					return;
				}
				if (vfStep == 2) {
					Compat.screenshot("air-menu-settings");
					Compat.setScreen(new gg.airclient.ui.ModuleMenuScreen(AirClient.modules().get("keystrokes")));
					vfStep = 3;
					wait = 30;
					return;
				}
				Compat.screenshot("air-menu-hud-settings");
				Compat.setScreen(null);
				vfStep = 0;
				if (!JUMP.isBlank()) {
					finish();
					return;
				}
				phase = 175;
				wait = 4;
			}
			case 179 -> {
				// changing the menu key from the module menu
				gg.airclient.core.Config c = AirClient.config();
				if (vfStep == 0) {
					menuKeyBefore = c.menuKey();
					gg.airclient.ui.ModuleMenuScreen menu = new gg.airclient.ui.ModuleMenuScreen();
					testMenu = menu;
					Compat.setScreen(menu);
					menu.debugBindMenuKey();
					vfStep = 1;
					wait = 20;
					return;
				}
				Compat.screenshot("air-menu-key-bind");
				testMenu.debugKey(77);
				expect(c.menuKey() == 77, "menu key not changed: " + c.menuKey());
				try {
					String json = java.nio.file.Files.readString(mc.gameDirectory.toPath().resolve("config/airclient/profiles/" + c.activeId() + ".json"));
					expect(json.replaceAll("\\s", "").contains("\"menu\":77"), "menu key not saved in the profile");
				} catch (java.io.IOException e) {
					expect(false, "profile unreadable: " + e);
				}
				// Esc cancels and keeps the key
				testMenu.debugBindMenuKey();
				testMenu.debugKey(256);
				expect(c.menuKey() == 77, "Esc changed the menu key: " + c.menuKey());
				// the screen stays open while binding: the new key must not close it at once
				expect(Compat.screen() == testMenu, "menu closed while binding the key");
				c.setMenuKey(menuKeyBefore);
				c.flush();
				Compat.setScreen(null);
				vfStep = 0;
				if (!JUMP.isBlank()) {
					finish();
					return;
				}
				phase = 146;
				wait = 4;
			}
			case 175 -> {
				// custom profiles from the in-game menu: create, rename, duplicate, delete
				gg.airclient.core.Config c = AirClient.config();
				if (vfStep == 0) {
					profileBefore = c.activeId();
					for (String id : c.profileIds()) if (id.startsWith("my-pvp") || id.startsWith("ranked")) c.deleteProfile(id);
					gg.airclient.ui.ModuleMenuScreen menu = new gg.airclient.ui.ModuleMenuScreen();
					testMenu = menu;
					Compat.setScreen(menu);
					menu.debugProfiles("new", "My PvP");
					vfStep = 1;
					wait = 10;
					return;
				}
				if (vfStep == 1) {
					Compat.screenshot("air-profiles-new");
					gg.airclient.ui.ModuleMenuScreen menu = testMenu;
					int before = c.profileIds().size();
					menu.debugConfirm();
					expect(c.profileIds().size() == before + 1, "profile not created: " + c.profileIds());
					expect(c.activeId().equals("my-pvp"), "new profile not active: " + c.activeId());
					expect(c.activeName().equals("My PvP"), "new profile name: " + c.activeName());
						c.renameProfile("my-pvp", "Ranked");
					expect(c.activeName().equals("Ranked") && c.profileName("my-pvp").equals("Ranked"), "rename failed: " + c.profileName("my-pvp"));
					String dup = c.createProfile("Ranked copy", "my-pvp");
					expect("ranked-copy".equals(dup) && c.activeId().equals("ranked-copy"), "duplicate failed: " + dup);
					menu.debugProfiles(null, "");
					vfStep = 2;
					wait = 10;
					return;
				}
				Compat.screenshot("air-profiles-list");
				expect(c.deleteProfile("ranked-copy"), "delete failed");
				expect(!c.profileIds().contains("ranked-copy") && !c.activeId().equals("ranked-copy"), "deleted profile still there/active");
				expect(c.deleteProfile("my-pvp"), "delete 2 failed");
				c.switchProfile(profileBefore);
				Compat.setScreen(null);
				if (!JUMP.isBlank()) {
					finish();
					return;
				}
				vfStep = 0;
				phase = 179;
				wait = 4;
			}
			case 170 -> {
				// close-up of your own bone leg through Freelook, from the front
				String[] legs = {"right", "left", "both"};
				if (vfStep == 0) {
					Module hb = AirClient.modules().get("headless");
					AirClient.config().setEnabled(hb, true);
					AirClient.config().set(hb, "headless", true);
					AirClient.config().set(hb, "others", false);
					AirClient.config().set(hb, "bone", true);
					for (String id : new String[]{"glass-player", "coin-pets", "comet", "head-wear", "pets"}) AirClient.config().setEnabled(AirClient.modules().get(id), false);
					cmd("fill ~-8 ~24 ~-8 ~8 ~24 ~8 smooth_quartz");
					cmd("tp @s ~ ~25 ~ 0 0");
					gg.airclient.compat.Compat.setHudHidden(true);
					Module fl = AirClient.modules().get("freelook");
					AirClient.config().setEnabled(fl, true);
					AirClient.config().set(fl, "distance", 2.2);
					gg.airclient.modules.CameraMods.Freelook.forced = true;
					vfStep = 1;
					wait = 60;
					return;
				}
				if (vfStep == 1) {
					gg.airclient.modules.CameraMods.Freelook.turn(1200, 60);
					AirClient.config().set(AirClient.modules().get("headless"), "leg", legs[0]);
					vfStep = 2;
					wait = 15;
					return;
				}
				Compat.screenshot("air-bone-close-" + legs[vfStep - 2]);
				if (vfStep - 1 < legs.length) {
					AirClient.config().set(AirClient.modules().get("headless"), "leg", legs[vfStep - 1]);
					vfStep++;
					wait = 15;
					return;
				}
				gg.airclient.modules.CameraMods.Freelook.forced = false;
				AirClient.config().setEnabled(AirClient.modules().get("pets"), true);
				finish();
			}
			case 162 -> {
				// Versefall 1.4: head wear, headless & bone leg, coins and comet, seen from the front
				Module hw = AirClient.modules().get("head-wear");
				String[] styles = {"horns", "crown", "halo", "cone"};
				if (vfStep == 0) {
					for (String id : new String[]{"headless", "head-wear", "coin-pets", "comet", "static-hands", "area-titles", "item-feed"})
						AirClient.config().setEnabled(AirClient.modules().get(id), true);
					AirClient.config().setEnabled(AirClient.modules().get("glass-player"), false);
					AirClient.config().set(AirClient.modules().get("headless"), "leg", "right");
					cmd("time set 13000");
					cmd("fill ~-8 ~24 ~-8 ~8 ~24 ~8 smooth_quartz");
					cmd("tp @s ~ ~25 ~ 180 0");
					gg.airclient.compat.Compat.setHudHidden(true);
					mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
				} else {
					Compat.screenshot("air-vf14-" + styles[vfStep - 1]);
				}
				if (vfStep < styles.length) {
					AirClient.config().set(hw, "style", styles[vfStep]);
					if (vfStep == 1) {
						AirClient.config().set(AirClient.modules().get("headless"), "headless", false);
						AirClient.config().set(AirClient.modules().get("headless"), "leg", "left");
						AirClient.config().setEnabled(AirClient.modules().get("coin-pets"), false);
					}
					if (vfStep == 2) {
						AirClient.config().set(AirClient.modules().get("headless"), "leg", "both");
						AirClient.config().setEnabled(AirClient.modules().get("coin-pets"), true);
					}
					if (vfStep == 3) {
						AirClient.config().set(AirClient.modules().get("headless"), "leg", "right");
						AirClient.config().setEnabled(AirClient.modules().get("coin-pets"), false);
					}
					vfStep++;
					wait = vfStep == 1 ? 60 : 25;
					return;
				}
				expect(AirClient.modules().get(gg.airclient.modules.VerseCosmetics.HeadlessBone.class).submitted > 0, "bone leg not drawn");
				expect(AirClient.modules().get(gg.airclient.modules.VerseCosmetics.HeadWear.class).submitted > 0, "head wear not drawn");
				expect(AirClient.modules().get(gg.airclient.modules.VerseCosmetics.CoinPets.class).drawn > 0, "coin pets not drawn");
				expect(AirClient.modules().get(gg.airclient.modules.VerseCosmetics.Comet.class).drawn > 0, "comet not drawn");
				expect(AirClient.modules().get(gg.airclient.modules.VerseCosmetics.StaticHands.class).frames > 0, "static hands did not run");
				AirClient.config().set(AirClient.modules().get("headless"), "headless", true);
				AirClient.config().set(AirClient.modules().get("headless"), "leg", "right");
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				gg.airclient.compat.Compat.setHudHidden(false);
				cmd("tp @s ~ ~-25 ~ 0 10");
				cmd("fill ~-6 ~ ~-2 ~6 ~4 ~9 air");
				for (String id : new String[]{"headless", "head-wear", "coin-pets", "comet"}) AirClient.config().setEnabled(AirClient.modules().get(id), false);
				// a target to mark, the new kill effects, and the HUD pieces
				cmd("summon husk ~ ~ ~4 {NoAI:1b,PersistenceRequired:1b}");
				cmd("tp @s ~ ~ ~ 0 10");
				AirClient.config().setEnabled(AirClient.modules().get("target-marker"), true);
				AirClient.config().setEnabled(AirClient.modules().get("shaders"), false);
				vfStep = 0;
				phase = 163;
				wait = 20;
			}
			case 163 -> {
				gg.airclient.modules.VerseCosmetics.TargetMarker tm = AirClient.modules().get(gg.airclient.modules.VerseCosmetics.TargetMarker.class);
				String[] marks = {"souls", "ring", "halo"};
				if (vfStep > 0) Compat.screenshot("air-vf14-target-" + marks[vfStep - 1]);
				if (vfStep < marks.length) {
					AirClient.config().set(tm, "style", marks[vfStep]);
					for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) if (e instanceof net.minecraft.world.entity.monster.zombie.Husk) tm.debugTarget(e);
					vfStep++;
					wait = 12;
					return;
				}
				expect(tm.drawn > 0, "target marker not drawn");
				AirClient.config().setEnabled(tm, false);
				cmd("kill @e[type=!player]");
				gg.airclient.modules.VerseKills.KillEffectsPlus kp = AirClient.modules().get(gg.airclient.modules.VerseKills.KillEffectsPlus.class);
				AirClient.config().setEnabled(kp, true);
				vfStep = 0;
				phase = 164;
				wait = 30;
			}
			case 164 -> {
				gg.airclient.modules.VerseKills.KillEffectsPlus kp = AirClient.modules().get(gg.airclient.modules.VerseKills.KillEffectsPlus.class);
				int[] at = {16, 7, 9, 22};
				int k = vfStep / 2;
				if (vfStep < 8) {
					if (vfStep % 2 == 0) {
						kp.preview(6 + k);
						wait = at[k];
					} else {
						Compat.screenshot("air-kill-" + gg.airclient.modules.VerseKills.KINDS[6 + k]);
						wait = 45;
					}
					vfStep++;
					return;
				}
				expect(kp.drawn3d > 0, "3D kill effects not drawn");
				AirClient.config().setEnabled(kp, false);
				AirClient.modules().get(gg.airclient.modules.VerseCosmetics.AreaTitles.class).show("Cherry Grove");
				cmd("give @s golden_apple 3");
				cmd("give @s ender_pearl 8");
				cmd("time set 6000");
				phase = 165;
				wait = 25;
			}
			case 165 -> {
				expect(AirClient.modules().get(gg.airclient.modules.VerseCosmetics.ItemFeed.class).shown >= 2, "item feed: " + AirClient.modules().get(gg.airclient.modules.VerseCosmetics.ItemFeed.class).shown);
				Compat.screenshot("air-vf14-hud");
				for (String id : new String[]{"static-hands", "area-titles", "item-feed"}) AirClient.config().setEnabled(AirClient.modules().get(id), false);
				AirClient.config().setEnabled(AirClient.modules().get("glass-player"), true);
				AirClient.config().setEnabled(AirClient.modules().get("shaders"), true);
				if (!JUMP.isBlank()) {
					finish();
					return;
				}
				vfStep = 0;
				phase = 178;
				wait = 4;
			}
			case 146 -> {
				gg.airclient.modules.Media.Lyrics ly = AirClient.modules().get(gg.airclient.modules.Media.Lyrics.class);
				// Discord: a real handshake with the Discord app on this PC, using an id no application has.
				// Discord answers with a refusal, which shows the pipe protocol works without changing the profile.
				discordResult = null;
				discordReal = null;
				gg.airclient.modules.DiscordPresence dp = AirClient.modules().get(gg.airclient.modules.DiscordPresence.class);
				new Thread(() -> {
					discordResult = String.valueOf(dp.connect("100000000000000001"));
					// the Air Client id must be accepted; a handshake alone shows nothing on the profile
					discordReal = String.valueOf(dp.connect(gg.airclient.modules.DiscordPresence.APP_ID));
				}, "self-test discord").start();
				com.google.gson.JsonObject act = dp.activity();
				expect(act.get("details").getAsString().equals("Playing singleplayer"), "discord activity text: " + act);
				expect(act.getAsJsonObject("assets").get("large_image").getAsString().equals(gg.airclient.modules.DiscordPresence.IMAGE), "discord: large image missing: " + act);
				phase = 143;
				wait = 60;
			}
			case 143 -> {
				// both handshakes run one after the other on their own thread; wait for the second one
				if (discordReal == null && discordWait++ < 15) {
					wait = 20;
					return;
				}
				System.out.println("[AirClient] discord: handshake with an unknown id -> " + discordResult);
				expect(discordResult != null && discordResult.startsWith("Discord refused"), "discord: no answer through the IPC pipe (" + discordResult + ")");
				System.out.println("[AirClient] discord: handshake with the Air Client id -> " + ("null".equals(discordReal) ? "accepted" : discordReal));
				expect("null".equals(discordReal), "discord: the Air Client application id was not accepted (" + discordReal + ")");
				// the module itself (switched on in this profile) sends the activity and must get it accepted
				gg.airclient.modules.DiscordPresence presence = AirClient.modules().get(gg.airclient.modules.DiscordPresence.class);
				System.out.println("[AirClient] discord: module " + (presence.enabled() ? "on" : "off") + ", activities accepted " + presence.activitiesSent + ", status " + presence.status()
						+ (presence.lastError().isEmpty() ? "" : ", last error " + presence.lastError()));
				if (presence.enabled()) expect(presence.activitiesSent > 0, "discord: no activity was accepted (" + presence.lastError() + ")");
				gg.airclient.modules.Media.debugTrack = null;
				gg.airclient.modules.Media.stop();
				AirClient.config().setEnabled(AirClient.modules().get("lyrics"), false);
				for (Module h : hiddenHud) AirClient.config().setEnabled(h, true);
				hiddenHud.clear();
				Compat.setScreen(new ModuleMenuScreen());
				phase = 6;
				wait = 12;
			}
			case 120 -> {
				// Auto Reconnect: leave the world, then show a disconnect screen for a server that does not exist
				AirClient.config().set(AirClient.modules().get("auto-reconnect"), "delay", 10.0);
				mc.disconnectFromWorld(net.minecraft.network.chat.Component.literal("Air Client self-test"));
				phase = 121;
				wait = 40;
			}
			case 121 -> {
				gg.airclient.modules.HudExtras.AutoReconnect.remember(null, new net.minecraft.client.multiplayer.ServerData("Self-test", "127.0.0.1:1", net.minecraft.client.multiplayer.ServerData.Type.OTHER));
				Compat.setScreen(new net.minecraft.client.gui.screens.DisconnectedScreen(new net.minecraft.client.gui.screens.TitleScreen(), net.minecraft.network.chat.Component.literal("Connection Lost"),
						net.minecraft.network.chat.Component.literal("Self-test disconnect")));
				phase = 122;
				wait = 150;
			}
			case 122 -> {
				expect(gg.airclient.modules.HudExtras.AutoReconnect.counting(), "auto reconnect did not start its countdown");
				expect(gg.airclient.modules.HudExtras.AutoReconnect.screenDraws > 0, "auto reconnect countdown is not drawn");
				Compat.screenshot("air-pack-reconnect");
				phase = 123;
				wait = 100;
			}
			case 123 -> {
				expect(gg.airclient.modules.HudExtras.AutoReconnect.started > 0, "auto reconnect did not try to connect again");
				System.out.println("[AirClient] pack: reconnect attempts " + gg.airclient.modules.HudExtras.AutoReconnect.started + ", screen " + Compat.screen() + ", overlay calls " + gg.airclient.modules.HudExtras.AutoReconnect.screenCalls + ", draws " + gg.airclient.modules.HudExtras.AutoReconnect.screenDraws);
				finish();
			}
			default -> {
				if (phase < 120 && mc.level != null) {
					phase = 120;
					return;
				}
				finish();
			}
		}
	}

	private static void finish() {
		phase = -1;
		int errors = AirClient.modules().errors;
		if (errors > 0) problems.add(errors + " module errors (see log)");
		System.out.println("[AirClient] self-test complete: " + (problems.isEmpty() ? "PASS" : "FAIL " + problems) + " | modules=" + AirClient.modules().all().size() + " hud="
				+ AirClient.modules().hud().size());
		mc.stop();
	}
}
