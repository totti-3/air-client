package gg.airclient.compat;

import gg.airclient.gfx.Draw;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/** Everything that differs between Minecraft versions, for 26.3. */
public final class Compat {
	public static final String FAMILY = "26.x";
	/** Whether the depth buffer stores near as 1 and far as 0 (decides how shaders linearise depth). */
	public static final boolean REVERSE_DEPTH = true;
	private static final Minecraft mc = Minecraft.getInstance();
	private static final DrawImpl draw = new DrawImpl();

	private Compat() {
	}

	/** How a vanilla HUD element should be shown this frame. */
	public interface Wrap {
		boolean hidden();

		default float scale() {
			return 1f;
		}

		default float dx() {
			return 0f;
		}

		default float dy() {
			return 0f;
		}

		/** pivot the scale is applied around, as fractions of the screen */
		default float pivotX() {
			return 0.5f;
		}

		default float pivotY() {
			return 0.5f;
		}
	}

	public static void registerHud(Consumer<Draw> hud) {
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath("airclient", "hud"),
				(g, delta) -> hud.accept(draw.with(g)));
	}

	/** Drawn before every vanilla HUD element (screen tints that must not cover the hotbar). */
	public static void registerUnderlay(Consumer<Draw> underlay) {
		HudElementRegistry.attachElementBefore(VanillaHudElements.MISC_OVERLAYS, Identifier.fromNamespaceAndPath("airclient", "underlay"),
				(g, delta) -> underlay.accept(draw.with(g)));
	}

	/** Drawn on top of every open screen (chest, inventory, pause menu, ...). */
	public static void onScreenRender(Consumer<Draw> overlay) {
		DrawImpl screenDraw = new DrawImpl();
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen)
				.register((s, g, mouseX, mouseY, delta) -> overlay.accept(screenDraw.with(g))));
	}

	/** Left clicks on any open screen; a handler that returns true takes the click away from the screen. */
	public static void onScreenClick(java.util.function.BiPredicate<Double, Double> handler) {
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
				.allowMouseClick(screen).register((s, event) -> !(Keys.mouse(event.button()) == 0 && handler.test(event.x(), event.y()))));
	}

	/** Suppresses the vanilla block selection outline while the supplier returns true. */
	public static void hideBlockOutline(java.util.function.BooleanSupplier hide) {
		net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> !hide.getAsBoolean());
	}

	public static void wrapVanilla(String element, Wrap w) {
		Identifier id = switch (element) {
			case "crosshair" -> VanillaHudElements.CROSSHAIR;
			case "scoreboard" -> VanillaHudElements.SCOREBOARD;
			case "bossbar" -> VanillaHudElements.BOSS_BAR;
			case "effects" -> VanillaHudElements.MOB_EFFECTS;
			case "xpbar" -> VanillaHudElements.INFO_BAR;
			case "xplevel" -> VanillaHudElements.EXPERIENCE_LEVEL;
			default -> throw new IllegalArgumentException(element);
		};
		HudElementRegistry.replaceElement(id, original -> (g, delta) -> {
			if (w.hidden()) return;
			float s = w.scale(), dx = w.dx(), dy = w.dy();
			if (s == 1f && dx == 0f && dy == 0f) {
				original.extractRenderState(g, delta);
				return;
			}
			float px = g.guiWidth() * w.pivotX(), py = g.guiHeight() * w.pivotY();
			g.pose().pushMatrix();
			g.pose().translate(px + dx, py + dy);
			g.pose().scale(s, s);
			g.pose().translate(-px, -py);
			original.extractRenderState(g, delta);
			g.pose().popMatrix();
		});
	}

	public static Screen screen() {
		return mc.gui.screen();
	}

	public static void setScreen(Screen s) {
		mc.gui.setScreen(s);
	}

	public static boolean keyDown(int glfwKey) {
		return Keys.down(glfwKey);
	}

	/** True while the player has hidden the HUD (F1). */
	public static boolean hudHidden() {
		return mc.gui.hud.isHidden();
	}

	private static Camera camera() {
		return mc.gameRenderer.mainCamera();
	}

	public static Vec3 cameraPos() {
		return camera().position();
	}

	public static float cameraYaw() {
		return camera().yRot();
	}

	public static float cameraPitch() {
		return camera().xRot();
	}

	/** Vertical field of view in degrees, including sprint / speed modifiers. */
	public static double fov() {
		return camera().getFov();
	}

	public static Identifier effectSprite(Holder<MobEffect> effect) {
		return Hud.getMobEffectSprite(effect);
	}

	public static long dayTime() {
		return mc.level == null ? 0 : mc.level.getOverworldClockTime();
	}

	public static void face(Draw d, PlayerSkin skin, int x, int y, int size) {
		PlayerFaceExtractor.extractRenderState(((DrawImpl) d.unwrap()).g, skin, x, y, size);
	}
	// ── development self-test helpers ──
	public static void screenshot(String name) {
		net.minecraft.client.Screenshot.grab(mc.gameDirectory, name + ".png", mc.gameRenderer.mainRenderTarget(), 1, msg -> { });
	}

	public static void testWorld(String name) {
		mc.options.pauseOnLostFocus = false;
		mc.options.inactivityFpsLimit().set(net.minecraft.client.InactivityFpsLimit.MINIMIZED);
		net.minecraft.world.level.LevelSettings settings = new net.minecraft.world.level.LevelSettings(name, net.minecraft.world.level.GameType.CREATIVE,
				new net.minecraft.world.level.LevelSettings.DifficultySettings(net.minecraft.world.Difficulty.NORMAL, false, false), true,
				net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
		mc.createWorldOpenFlows().createFreshLevel(name, settings, net.minecraft.world.level.levelgen.WorldOptions.testWorldWithRandomSeed(),
				net.minecraft.world.level.levelgen.presets.WorldPresets::createTestWorldDimensions, screen());
	}

	// ───────── version helpers used by shared code ─────────

	/** Called once per frame while the world collects things to draw; the pose is camera-relative. */
	public interface WorldSubmit {
		void at(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector collector, Object camera);
	}

	public static void onWorldSubmit(WorldSubmit hook) {
		net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> hook.at(ctx.poseStack(), ctx.submitNodeCollector(), ctx.levelState().cameraRenderState));
	}

	/** Draws an entity render state at a camera-relative position (camera: the object from onWorldSubmit). */
	public static void submitEntity(net.minecraft.client.renderer.entity.state.EntityRenderState state, Object camera, double x, double y, double z,
			com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector collector) {
		mc.getEntityRenderDispatcher().submit(state, (net.minecraft.client.renderer.state.level.CameraRenderState) camera, x, y, z, pose, collector);
	}

	public static void clearScoreText(net.minecraft.client.renderer.entity.state.EntityRenderState state) {
		state.scoreText = null;
	}

	public static void rotate(com.mojang.blaze3d.vertex.PoseStack pose, com.mojang.math.Axis axis, float degrees) {
		pose.rotateDegrees(axis, degrees);
	}

	public static boolean swinging(net.minecraft.world.entity.LivingEntity e) {
		return e.isSwinging();
	}

	public static float swingProgress(net.minecraft.world.entity.LivingEntity e, float partial) {
		return e.getSwingAnimation(partial);
	}

	public static void swingMainHand(net.minecraft.world.entity.LivingEntity e) {
		e.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT, false);
	}

	/** A short message above the hotbar. */
	public static void overlay(net.minecraft.network.chat.Component text) {
		if (mc.player != null) mc.player.sendOverlayMessage(text);
	}

	public static net.minecraft.client.gui.components.ChatComponent chat() {
		return mc.gui.hud.getChat();
	}

	public static net.minecraft.client.gui.components.PlayerTabOverlay tabList() {
		return mc.gui.hud.getTabList();
	}

	public static void setHudHidden(boolean hidden) {
		if (mc.gui.hud.isHidden() != hidden) mc.gui.hud.toggle();
	}

	public static int appliedPostEffects() {
		return mc.gameRenderer.getAppliedPostEffects().size();
	}

	public static void chatMessage(net.minecraft.network.chat.Component text) {
		chat().addClientSystemMessage(text);
	}
}
