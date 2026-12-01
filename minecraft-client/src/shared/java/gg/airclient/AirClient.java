package gg.airclient;

import gg.airclient.compat.Compat;
import gg.airclient.core.Catalog;
import gg.airclient.core.Config;
import gg.airclient.core.Module;
import gg.airclient.core.ModuleManager;
import gg.airclient.fx.Fx;
import gg.airclient.gfx.Draw;
import gg.airclient.compat.PostFx;
import gg.airclient.modules.CameraMods;
import gg.airclient.modules.Effects;
import gg.airclient.modules.Extras;
import gg.airclient.modules.Emotes;
import gg.airclient.modules.InfoHuds;
import gg.airclient.modules.Pipeline;
import gg.airclient.modules.Tweaks;
import gg.airclient.modules.WidgetHuds;
import gg.airclient.track.Combat;
import gg.airclient.track.Frames;
import gg.airclient.ui.HudEditorScreen;
import gg.airclient.ui.ModuleMenuScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public final class AirClient implements ClientModInitializer {
	public static final String VERSION = "0.1.0";
	private static ModuleManager modules;
	private static Config config;
	private static boolean active;

	public static ModuleManager modules() {
		return modules;
	}

	public static Config config() {
		return config;
	}

	@Override
	public void onInitializeClient() {
		Catalog catalog = Catalog.load();
		String running = SharedConstants.getCurrentVersion().name();
		// The jar is built per Minecraft version; refuse to run anywhere else instead of half-working.
		if (!catalog.supportedVersions.contains(running)) {
			System.err.println("[AirClient] Minecraft " + running + " is not supported (supported: " + catalog.supportedVersions + "). Air Client stays inactive.");
			return;
		}
		modules = new ModuleManager(catalog);
		registerModules();
		List<String> missing = modules.unimplemented();
		if (!missing.isEmpty()) throw new IllegalStateException("Air Client modules without implementation: " + missing);

		config = new Config(FabricLoader.getInstance().getConfigDir(), catalog, modules);
		active = true;
		System.out.println("[AirClient] " + VERSION + " on Minecraft " + running + " (" + Compat.FAMILY + " compat), " + modules.all().size() + " modules");

		// the sky textures ship as a built-in resource pack that the Custom Sky module switches on
		FabricLoader.getInstance().getModContainer("airclient").ifPresent(container -> net.fabricmc.fabric.api.resource.ResourceManagerHelper.registerBuiltinResourcePack(
				net.minecraft.resources.Identifier.fromNamespaceAndPath("airclient", "air_sky"), container, net.fabricmc.fabric.api.resource.ResourcePackActivationType.NORMAL));
		// one small pack per knife shape and finish; the Knife module switches the matching one on
		FabricLoader.getInstance().getModContainer("airclient").ifPresent(container -> {
			for (String id : gg.airclient.modules.Personal.EnchantGlint.packIds()) {
				net.fabricmc.fabric.api.resource.ResourceManagerHelper.registerBuiltinResourcePack(net.minecraft.resources.Identifier.fromNamespaceAndPath("airclient", id), container,
						net.fabricmc.fabric.api.resource.ResourcePackActivationType.NORMAL);
			}
			for (String id : gg.airclient.modules.Knives.packIds()) {
				net.fabricmc.fabric.api.resource.ResourceManagerHelper.registerBuiltinResourcePack(net.minecraft.resources.Identifier.fromNamespaceAndPath("airclient", id), container,
						net.fabricmc.fabric.api.resource.ResourcePackActivationType.NORMAL);
			}
		});

		Extras.Atmosphere atmosphere = modules.get(Extras.Atmosphere.class);
		Compat.registerUnderlay(d -> {
			if (started) atmosphere.underlay(d);
		});
		Compat.registerHud(AirClient::renderHud);
		// lyrics as real 3D text in the world (style ported from Versefall)
		gg.airclient.modules.Media.Lyrics lyrics = modules.get(gg.airclient.modules.Media.Lyrics.class);
		gg.airclient.modules.Shade.Afterimages afterimages = modules.get(gg.airclient.modules.Shade.Afterimages.class);
		gg.airclient.compat.Compat.onWorldSubmit((pose, collector, camera) -> {
			if (started) {
				modules.get(gg.airclient.modules.VerseCosmetics.StaticHands.class).apply();
				gg.airclient.modules.VerseCosmetics.worldPass(pose, collector, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
			}
			if (started) afterimages.render(pose, collector, camera, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
			if (started && lyrics.versefall())
				gg.airclient.modules.VerseLyrics.render(pose, collector, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
		});
		Extras.BlockOutline outline = modules.get(Extras.BlockOutline.class);
		Compat.hideBlockOutline(outline::hidesVanilla);
		InfoHuds.Watermark watermark = modules.get(InfoHuds.Watermark.class);
		Extras.Spotify spotify = modules.get(Extras.Spotify.class);
		gg.airclient.modules.HudExtras.ShulkerPreview shulkerPreview = modules.get(gg.airclient.modules.HudExtras.ShulkerPreview.class);
		Compat.onScreenClick((x, y) -> started && spotify.click(x, y));
		Compat.onScreenRender(d -> {
			if (started) spotify.chatControls(d);
			if (started) {
				shulkerPreview.screen(d);
				gg.airclient.modules.HudExtras.AutoReconnect.screen(d);
			}
			// "only in menus": the watermark is drawn on top of chests, the inventory, the pause menu, ...
			if (!started || !watermark.enabled() || !watermark.onlyInGuis()) return;
			InfoHuds.Watermark.screenPass = true;
			try {
				watermark.render(d, false);
			} finally {
				InfoHuds.Watermark.screenPass = false;
			}
		});
		registerVanillaWrappers();

		for (Module m : modules.all()) {
			if (m instanceof Combat.Listener l) Combat.listen(gate(m, l));
		}
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide()) Combat.onAttack(player, entity);
			return InteractionResult.PASS;
		});
		ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> {
			Effects.BlockParticles m = modules.get(Effects.BlockParticles.class);
			if (m.enabled()) m.onBlockBroken(pos);
		});
		ClientTickEvents.END_CLIENT_TICK.register(AirClient::tick);
		// Options are only touched once the game has finished loading them.
		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
			Pipeline.init();
			config.init();
			started = true;
			System.out.println("[AirClient] profile \"" + config.activeName() + "\" loaded, "
					+ modules.all().stream().filter(Module::enabled).count() + " modules enabled");
			SelfTest.maybeStart();
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> shutdown());
	}

	private static boolean started;
	private static boolean menuHeld;
	private static int heartbeat;

	/** Only forwards combat events to a module while it is enabled. */
	private static Combat.Listener gate(Module m, Combat.Listener l) {
		return new Combat.Listener() {
			@Override
			public void onHit(Combat.Hit hit) {
				if (m.enabled()) l.onHit(hit);
			}

			@Override
			public void onKill(LivingEntity target, Vec3 pos) {
				if (m.enabled()) l.onKill(target, pos);
			}

			@Override
			public void onDamage(LivingEntity entity, float amount, boolean crit, boolean byMe) {
				if (m.enabled()) l.onDamage(entity, amount, crit, byMe);
			}

			@Override
			public void onHurt() {
				if (m.enabled()) l.onHurt();
			}
		};
	}

	private static void tick(Minecraft mc) {
		if (!started) return;
		if (++heartbeat % 20 == 0) config.heartbeat();
		Combat.tick();
		gg.airclient.modules.DiscordPresence.clientTick();
		gg.airclient.modules.HudExtras.AutoReconnect.clientTick();
		if (mc.player != null && mc.level != null) modules.tick();

		boolean inGame = mc.player != null && Compat.screen() == null;
		boolean menu = Compat.keyDown(config.menuKey());
		if (menu && !menuHeld && inGame) Compat.setScreen(new ModuleMenuScreen());
		menuHeld = menu;
		if (inGame) modules.pollKeys(config);
		SelfTest.tick();
	}

	private static boolean hudFrame;

	/**
	 * Once per frame before anything is drawn (26.3). Keeps the shader pipeline running when the HUD
	 * is hidden with F1, and Zoom and Freelook too, which otherwise only update in the HUD pass.
	 */
	public static void frameHook() {
		if (!started) return;
		PostFx.frame(Pipeline.frame(PostFx.LAYOUT_DIALECT));
		gg.airclient.modules.Knives.frameTick();
		Minecraft mc = Minecraft.getInstance();
		// the HUD pass did not run last frame: do its non-drawing work here
		if (!hudFrame && mc.player != null) {
			Frames.frame();
			for (Module m : new Module[]{modules.get("zoom"), modules.get("freelook")}) {
				if (m.enabled()) m.frame(null, Frames.dt);
			}
		}
		hudFrame = false;
	}

	private static void renderHud(Draw d) {
		if (!started) return;
		Frames.frame();
		Minecraft mc = Minecraft.getInstance();
		if (!PostFx.OWN_FRAME_HOOK) PostFx.frame(Pipeline.frame(PostFx.LAYOUT_DIALECT));
		hudFrame = true;
		if (mc.player == null || Compat.hudHidden()) return;
		float gui = (float) mc.getWindow().getGuiScale();
		Fx.render(d, Frames.dt, gui);
		modules.renderFrame(d, Frames.dt);
		// the HUD editor draws the elements itself, with handles
		if (!(Compat.screen() instanceof HudEditorScreen)) modules.renderHud(d, false);
	}

	private static void registerVanillaWrappers() {
		Tweaks.Crosshair crosshair = modules.get(Tweaks.Crosshair.class);
		Compat.wrapVanilla("crosshair", crosshair::replacesVanilla);
		WidgetHuds.PotionEffects potions = modules.get(WidgetHuds.PotionEffects.class);
		Compat.wrapVanilla("effects", () -> potions.enabled() && potions.bool("hideVanilla"));
		Tweaks.Scoreboard sb = modules.get(Tweaks.Scoreboard.class);
		Compat.wrapVanilla("scoreboard", new Compat.Wrap() {
			@Override
			public boolean hidden() {
				return sb.enabled() && sb.bool("hide");
			}

			@Override
			public float scale() {
				return sb.enabled() ? sb.f("scale") : 1f;
			}

			@Override
			public float dx() {
				return sb.enabled() ? sb.f("offsetX") : 0f;
			}

			@Override
			public float dy() {
				return sb.enabled() ? sb.f("offsetY") : 0f;
			}

			@Override
			public float pivotX() {
				return 1f;
			}
		});
		gg.airclient.modules.HudExtras.XpBar xp = modules.get(gg.airclient.modules.HudExtras.XpBar.class);
		Compat.wrapVanilla("xpbar", xp::hidesVanilla);
		Compat.wrapVanilla("xplevel", xp::hidesVanilla);
		Tweaks.BossBar bb = modules.get(Tweaks.BossBar.class);
		Compat.wrapVanilla("bossbar", new Compat.Wrap() {
			@Override
			public boolean hidden() {
				return bb.enabled() && bb.bool("hide");
			}

			@Override
			public float scale() {
				return bb.enabled() ? bb.f("scale") : 1f;
			}

			@Override
			public float dy() {
				return bb.enabled() ? bb.f("offsetY") : 0f;
			}

			@Override
			public float pivotY() {
				return 0f;
			}
		});
	}

	/** Restores every vanilla option a module changed, then saves, so nothing leaks into options.txt. */
	/** True once the game is closing; modules then keep their resource packs as they are. */
	public static boolean stopping() {
		return stopping;
	}

	private static volatile boolean stopping;

	private static void shutdown() {
		stopping = true;
		if (!active || !started) return;
		config.flush();
		for (Module m : modules.all()) {
			if (m.enabled()) m.shutdown();
		}
		Minecraft.getInstance().options.save();
	}

	private static void registerModules() {
		ModuleManager m = modules;
		// PvP
		m.register("cps", new WidgetHuds.Cps());
		m.register("keystrokes", new WidgetHuds.Keystrokes());
		m.register("combo-counter", new InfoHuds.ComboCounter());
		m.register("reach-display", new InfoHuds.ReachDisplay());
		m.register("armor-status", new WidgetHuds.ArmorStatus());
		m.register("potion-effects", new WidgetHuds.PotionEffects());
		m.register("target-hud", new WidgetHuds.TargetHud());
		m.register("block-counter", new WidgetHuds.BlockCounter());
		m.register("kill-counter", new InfoHuds.KillCounter());
		m.register("arrow-counter", new WidgetHuds.ArrowCounter());
		m.register("totem-counter", new WidgetHuds.TotemCounter());
		m.register("firework-counter", new WidgetHuds.FireworkCounter());
		m.register("inventory-hud", new WidgetHuds.InventoryHud());
		m.register("session-stats", new InfoHuds.SessionStats());
		m.register("hit-color", new Tweaks.HitColor());
		m.register("hit-sound", new Effects.HitSound());
		m.register("crosshair", new Tweaks.Crosshair());
		// Visuals
		m.register("hit-particles", new Effects.HitParticles());
		m.register("crit-effects", new Effects.CritEffects());
		m.register("kill-effects", new Effects.KillEffects());
		m.register("damage-indicators", new Effects.DamageIndicators());
		m.register("projectile-trails", new Effects.ProjectileTrails());
		m.register("movement-trail", new Effects.MovementTrail());
		m.register("block-particles", new Effects.BlockParticles());
		m.register("camera-effects", new Effects.CameraEffects());
		m.register("fullbright", new Tweaks.Fullbright());
		m.register("dynamic-fov", new Tweaks.DynamicFov());
		m.register("scoreboard", new Tweaks.Scoreboard());
		m.register("boss-bar", new Tweaks.BossBar());
		m.register("particle-customizer", new Effects.ParticleCustomizer());
		m.register("zoom", new CameraMods.Zoom());
		m.register("freelook", new CameraMods.Freelook());
		m.register("motion-blur", new Extras.MotionBlur());
		m.register("atmosphere", new Extras.Atmosphere());
		m.register("custom-sky", new Extras.CustomSky());
		m.register("shaders", new Pipeline.Shaders());
		m.register("knife", new gg.airclient.modules.Knives.Knife());
		m.register("emotes", new Emotes.EmoteModule());
		m.register("glass-player", new gg.airclient.modules.Glass.GlassPlayer());
		m.register("hitboxes", new gg.airclient.modules.Hitboxes.Boxes());
		m.register("toggle-sprint", new gg.airclient.modules.Hitboxes.ToggleSprint());
		m.register("block-outline", new Extras.BlockOutline());
		m.register("spotify", new Extras.Spotify());
		// HUD
		m.register("fps", new InfoHuds.Fps());
		m.register("ping", new InfoHuds.Ping());
		m.register("coordinates", new InfoHuds.Coordinates());
		m.register("direction", new InfoHuds.Direction());
		m.register("compass", new WidgetHuds.Compass());
		m.register("clock", new InfoHuds.Clock());
		m.register("stopwatch", new InfoHuds.Stopwatch());
		m.register("playtime", new InfoHuds.Playtime());
		m.register("memory", new InfoHuds.Memory());
		m.register("biome", new InfoHuds.Biome());
		m.register("world-info", new InfoHuds.WorldInfo());
		m.register("server-info", new InfoHuds.ServerInfo());
		m.register("durability", new WidgetHuds.Durability());
		m.register("item-counter", new WidgetHuds.ItemCounter());
		m.register("custom-text", new InfoHuds.CustomText());
		m.register("custom-image", new WidgetHuds.CustomImage());
		m.register("watermark", new InfoHuds.Watermark());
		m.register("keybind-display", new InfoHuds.KeybindDisplay());
		// Performance
		m.register("fps-optimizer", new Tweaks.FpsOptimizer());
		m.register("entity-culling", new Tweaks.EntityCulling());
		m.register("particle-optimizer", new Tweaks.ParticleOptimizer());
		m.register("dynamic-render-distance", new Tweaks.DynamicRenderDistance());
		m.register("performance-monitor", new WidgetHuds.PerformanceMonitor());
		m.register("performance-diagnostics", new InfoHuds.PerformanceDiagnostics());
		// Visual pack (26.3)
		m.register("viewmodel", new gg.airclient.modules.Viewmodel.Hands());
		m.register("low-shield", new gg.airclient.modules.Viewmodel.LowShield());
		m.register("low-axe", new gg.airclient.modules.Viewmodel.LowAxe());
		m.register("small-sword", new gg.airclient.modules.Viewmodel.SmallSword());
		m.register("totem-size", new gg.airclient.modules.Viewmodel.TotemSize());
		m.register("swing-speed", new gg.airclient.modules.Viewmodel.SwingSpeed());
		m.register("camera-motion", new gg.airclient.modules.Viewmodel.CameraMotion());
		m.register("jump-circles", new gg.airclient.modules.WorldFx.JumpCircles());
		m.register("landing-fx", new gg.airclient.modules.WorldFx.LandingFx());
		m.register("footsteps", new gg.airclient.modules.WorldFx.Footsteps());
		m.register("player-trails", new gg.airclient.modules.WorldFx.PlayerTrails());
		m.register("totem-particles", new gg.airclient.modules.WorldFx.TotemParticles());
		m.register("explosion-fx", new gg.airclient.modules.WorldFx.ExplosionFx());
		m.register("world-effects", new gg.airclient.modules.WorldFx.WorldEffects());
		m.register("shooting-stars", new gg.airclient.modules.WorldFx.ShootingStars());
		m.register("halo", new gg.airclient.modules.WorldFx.Halo());
		m.register("china-hat", new gg.airclient.modules.WorldFx.ChinaHat());
		m.register("storm", new gg.airclient.modules.WorldTweaks.Storm());
		m.register("no-clouds", new gg.airclient.modules.WorldTweaks.NoClouds());
		m.register("clear-water", new gg.airclient.modules.WorldTweaks.ClearWater());
		m.register("no-particles", new gg.airclient.modules.WorldTweaks.NoParticles());
		m.register("item-physics", new gg.airclient.modules.WorldTweaks.ItemPhysics());
		m.register("attack-indicator", new gg.airclient.modules.HudExtras.AttackIndicator());
		m.register("xp-bar", new gg.airclient.modules.HudExtras.XpBar());
		m.register("shulker-preview", new gg.airclient.modules.HudExtras.ShulkerPreview());
		m.register("waypoints", new gg.airclient.modules.HudExtras.Waypoints());
		m.register("auto-reconnect", new gg.airclient.modules.HudExtras.AutoReconnect());
		m.register("key-sounds", new gg.airclient.modules.HudExtras.KeySounds());
		// Visual pack, second wave (26.3)
		m.register("hand-animations", new gg.airclient.modules.Viewmodel.HandAnimations());
		m.register("sword-inspect", new gg.airclient.modules.Viewmodel.SwordInspect());
		m.register("low-fire", new gg.airclient.modules.Viewmodel.LowFire());
		m.register("fog-control", new gg.airclient.modules.WorldTweaks.FogControl());
		m.register("biome-ambience", new gg.airclient.modules.Ambience.BiomeAmbience());
		m.register("constellations", new gg.airclient.modules.Ambience.Constellations());
		m.register("money-rain", new gg.airclient.modules.Ambience.MoneyRain());
		m.register("menu-sounds", new gg.airclient.modules.Personal.MenuSounds());
		m.register("name-changer", new gg.airclient.modules.Personal.NameChanger());
		m.register("skin-changer", new gg.airclient.modules.Personal.SkinChanger());
		m.register("enchant-glint", new gg.airclient.modules.Personal.EnchantGlint());
		m.register("depth-of-field", new gg.airclient.modules.Pipeline.DepthOfField());
		m.register("sun-rays", new gg.airclient.modules.Pipeline.SunRays());
		m.register("pets", new gg.airclient.modules.Pets.Pet());
		m.register("lyrics", new gg.airclient.modules.Media.Lyrics());
		m.register("discord-presence", new gg.airclient.modules.DiscordPresence());
		// Versefall visuals (26.3)
		m.register("title-drop", new gg.airclient.modules.VerseVisuals.TitleDrop());
		m.register("lyric-pulse", new gg.airclient.modules.VerseVisuals.LyricPulse());
		m.register("song-progress", new gg.airclient.modules.VerseVisuals.SongProgress());
		m.register("album-glow", new gg.airclient.modules.VerseVisuals.AlbumGlow());
		m.register("music-notes", new gg.airclient.modules.VerseVisuals.MusicNotes());
		m.register("visualizer", new gg.airclient.modules.VerseVisuals.Visualizer());
		m.register("hit-markers", new gg.airclient.modules.VerseVisuals.HitMarkers());
		m.register("kill-streak", new gg.airclient.modules.VerseVisuals.KillStreak());
		m.register("death-effect", new gg.airclient.modules.VerseVisuals.DeathEffect());
		m.register("kill-effects-plus", new gg.airclient.modules.VerseKills.KillEffectsPlus());
		m.register("shader-esp", new gg.airclient.modules.Shade.ShaderEsp());
		m.register("shader-hands", new gg.airclient.modules.Shade.ShaderHands());
		m.register("afterimages", new gg.airclient.modules.Shade.Afterimages());
		m.register("swing-trail", new gg.airclient.modules.Shade.SwingTrail());
		m.register("aspect-ratio", new gg.airclient.modules.Shade.AspectRatio());
		m.register("glass-hud", new gg.airclient.modules.Shade.GlassHud());
		// Versefall 1.4 (26.3)
		m.register("headless", new gg.airclient.modules.VerseCosmetics.HeadlessBone());
		m.register("head-wear", new gg.airclient.modules.VerseCosmetics.HeadWear());
		m.register("coin-pets", new gg.airclient.modules.VerseCosmetics.CoinPets());
		m.register("comet", new gg.airclient.modules.VerseCosmetics.Comet());
		m.register("target-marker", new gg.airclient.modules.VerseCosmetics.TargetMarker());
		m.register("area-titles", new gg.airclient.modules.VerseCosmetics.AreaTitles());
		m.register("item-feed", new gg.airclient.modules.VerseCosmetics.ItemFeed());
		m.register("static-hands", new gg.airclient.modules.VerseCosmetics.StaticHands());
		// Cosmetics
		m.register("cosmetic-particles", new Effects.CosmeticParticles());
	}
}
