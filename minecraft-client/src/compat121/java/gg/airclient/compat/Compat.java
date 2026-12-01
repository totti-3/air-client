package gg.airclient.compat;

import gg.airclient.gfx.Draw;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/** Everything that differs between Minecraft versions, for 1.21.11. */
public final class Compat {
	public static final String FAMILY = "1.21.11";
	/** Whether the depth buffer stores near as 1 and far as 0 (decides how shaders linearise depth). */
	public static final boolean REVERSE_DEPTH = false;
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
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterRender(screen)
				.register((s, g, mouseX, mouseY, delta) -> overlay.accept(screenDraw.with(g))));
	}

	/** Suppresses the vanilla block selection outline while the supplier returns true. */
	public static void hideBlockOutline(java.util.function.BooleanSupplier hide) {
		net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> !hide.getAsBoolean());
	}

	public static void wrapVanilla(String element, Wrap w) {
		Identifier id = switch (element) {
			case "crosshair" -> VanillaHudElements.CROSSHAIR;
			case "scoreboard" -> VanillaHudElements.SCOREBOARD;
			case "bossbar" -> VanillaHudElements.BOSS_BAR;
			case "effects" -> VanillaHudElements.STATUS_EFFECTS;
			case "xpbar" -> VanillaHudElements.INFO_BAR;
			case "xplevel" -> VanillaHudElements.EXPERIENCE_LEVEL;
			default -> throw new IllegalArgumentException(element);
		};
		HudElementRegistry.replaceElement(id, original -> (g, delta) -> {
			if (w.hidden()) return;
			float s = w.scale(), dx = w.dx(), dy = w.dy();
			if (s == 1f && dx == 0f && dy == 0f) {
				original.render(g, delta);
				return;
			}
			float px = g.guiWidth() * w.pivotX(), py = g.guiHeight() * w.pivotY();
			g.pose().pushMatrix();
			g.pose().translate(px + dx, py + dy);
			g.pose().scale(s, s);
			g.pose().translate(-px, -py);
			original.render(g, delta);
			g.pose().popMatrix();
		});
	}

	public static Screen screen() {
		return mc.screen;
	}

	public static void setScreen(Screen s) {
		mc.setScreen(s);
	}

	public static boolean keyDown(int glfwKey) {
		return Keys.down(glfwKey);
	}

	/** True while the player has hidden the HUD (F1). */
	public static boolean hudHidden() {
		return mc.options.hideGui;
	}

	private static Camera camera() {
		return mc.gameRenderer.getMainCamera();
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
		double base = mc.options.fov().get();
		if (mc.player == null) return base;
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		// the zoom mixin scales the rendered field of view; mirror it so projected effects stay aligned
		return base * mc.player.getFieldOfViewModifier(mc.options.getCameraType().isFirstPerson(), partial) * gg.airclient.modules.CameraMods.Zoom.multiplier();
	}

	public static Identifier effectSprite(Holder<MobEffect> effect) {
		return Gui.getMobEffectSprite(effect);
	}

	public static long dayTime() {
		return mc.level == null ? 0 : mc.level.getDayTime();
	}

	public static void face(Draw d, PlayerSkin skin, int x, int y, int size) {
		PlayerFaceRenderer.draw(((DrawImpl) d.unwrap()).g, skin, x, y, size);
	}
	// ── development self-test helpers ──
	public static void screenshot(String name) {
		net.minecraft.client.Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), 1, msg -> { });
	}

	public static void testWorld(String name) {
		mc.options.pauseOnLostFocus = false;
		net.minecraft.world.level.LevelSettings settings = new net.minecraft.world.level.LevelSettings(name, net.minecraft.world.level.GameType.CREATIVE, false,
				net.minecraft.world.Difficulty.NORMAL, true, new net.minecraft.world.level.gamerules.GameRules(net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS),
				net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
		mc.createWorldOpenFlows().createFreshLevel(name, settings, net.minecraft.world.level.levelgen.WorldOptions.testWorldWithRandomSeed(),
				net.minecraft.world.level.levelgen.presets.WorldPresets::createFlatWorldDimensions, screen());
	}

	// ───────── version helpers used by shared code ─────────

	/** Called once per frame while the world collects things to draw; the pose is camera-relative. */
	public interface WorldSubmit {
		void at(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector collector, Object camera);
	}

	public static void onWorldSubmit(WorldSubmit hook) {
		net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.AFTER_ENTITIES.register(ctx -> hook.at(ctx.matrices(), ctx.commandQueue(), ctx.worldState().cameraRenderState));
	}

	public static void submitEntity(net.minecraft.client.renderer.entity.state.EntityRenderState state, Object camera, double x, double y, double z,
			com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector collector) {
		mc.getEntityRenderDispatcher().submit(state, (net.minecraft.client.renderer.state.CameraRenderState) camera, x, y, z, pose, collector);
	}

	public static void clearScoreText(net.minecraft.client.renderer.entity.state.EntityRenderState state) {
		// 1.21.11 has no separate score line on the render state
	}

	public static void rotate(com.mojang.blaze3d.vertex.PoseStack pose, com.mojang.math.Axis axis, float degrees) {
		pose.mulPose(axis.rotationDegrees(degrees));
	}

	public static boolean swinging(net.minecraft.world.entity.LivingEntity e) {
		return e.swinging;
	}

	public static float swingProgress(net.minecraft.world.entity.LivingEntity e, float partial) {
		return e.getAttackAnim(partial);
	}

	public static void swingMainHand(net.minecraft.world.entity.LivingEntity e) {
		e.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
	}

	public static void overlay(net.minecraft.network.chat.Component text) {
		if (mc.player != null) mc.player.displayClientMessage(text, true);
	}

	public static net.minecraft.client.gui.components.ChatComponent chat() {
		return mc.gui.getChat();
	}

	public static net.minecraft.client.gui.components.PlayerTabOverlay tabList() {
		return mc.gui.getTabList();
	}

	public static void setHudHidden(boolean hidden) {
		mc.options.hideGui = hidden;
	}

	public static int appliedPostEffects() {
		return mc.gameRenderer.currentPostEffect() != null ? 1 : 0;
	}

	/** Left clicks on any open screen; a handler that returns true takes the click away from the screen. */
	public static void onScreenClick(java.util.function.BiPredicate<Double, Double> handler) {
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
				.allowMouseClick(screen).register((s, event) -> !(Keys.mouse(event.button()) == 0 && handler.test(event.x(), event.y()))));
	}

	public static void chatMessage(net.minecraft.network.chat.Component text) {
		chat().addMessage(text);
	}
}
