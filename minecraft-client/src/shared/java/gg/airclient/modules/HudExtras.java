package gg.airclient.modules;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import gg.airclient.AirClient;
import gg.airclient.compat.Compat;
import gg.airclient.compat.Keys;
import gg.airclient.core.HudModule;
import gg.airclient.core.Module;
import gg.airclient.fx.Fx;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.gfx.Ui;
import gg.airclient.mixin.ContainerScreenAccessor;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Attack Indicator, Experience Bar, Shulker Preview, Waypoints, Auto Reconnect and Creamy Keys. */
public final class HudExtras {
	private HudExtras() {
	}

	// ───────── Attack Indicator ─────────
	/** The vanilla cooldown indicator in other shapes. It reads the same cooldown value the game shows. */
	public static final class AttackIndicator extends Module {
		private AttackIndicatorStatus before;
		/** set by the self-test to draw a fixed fill level */
		public float debugProgress = -1f;

		@Override
		protected void onEnable() {
			before = mc.options.attackIndicator().get();
			mc.options.attackIndicator().set(AttackIndicatorStatus.OFF);
		}

		@Override
		protected void onDisable() {
			if (before != null) mc.options.attackIndicator().set(before);
			before = null;
		}

		@Override
		public void frame(Draw d, float dt) {
			if (d == null || mc.player == null || mc.player.isSpectator()) return;
			float p = debugProgress >= 0 ? debugProgress : mc.player.getAttackStrengthScale(0f);
			boolean ready = p >= 1f;
			if (ready && bool("hideWhenReady") && !(bool("target") && mc.crosshairPickEntity != null)) return;
			if (ready && bool("target") && mc.crosshairPickEntity == null && bool("hideWhenReady")) return;
			float gui = (float) mc.getWindow().getGuiScale();
			float u = gui * f("size");
			float cx = d.width() * gui / 2f, cy = d.height() * gui / 2f + f("offsetY") * gui;
			int fg = ready ? color("readyColor") : color("color"), bg = Colors.alpha(0xFF000000, 0.4f);
			d.push();
			d.scale(1f / gui, 1f / gui);
			switch (str("style")) {
				case "ring", "arc" -> {
					boolean arc = str("style").equals("arc");
					float r = 6f * u;
					int segs = 28;
					// the arc is the lower half circle, the ring goes all the way round from the top
					double from = arc ? Math.PI : -Math.PI / 2, span = arc ? -Math.PI : Math.PI * 2;
					float ringY = arc ? cy - r : cy;
					for (int i = 0; i < segs; i++) {
						double a0 = from + span * i / segs, a1 = from + span * (i + 1) / segs;
						int c = (i + 0.5f) / segs <= p ? fg : bg;
						Fx.line(d, cx + (float) Math.cos(a0) * r, ringY + (float) Math.sin(a0) * r, cx + (float) Math.cos(a1) * r, ringY + (float) Math.sin(a1) * r, Math.max(1.5f, u), c);
					}
				}
				case "split" -> {
					float half = 9f * u, h = Math.max(2f, 1.5f * u), gap = 1.5f * u;
					rect(d, cx - gap - half, cy, half, h, bg);
					rect(d, cx + gap, cy, half, h, bg);
					rect(d, cx - gap - half * p, cy, half * p, h, fg);
					rect(d, cx + gap, cy, half * p, h, fg);
				}
				case "segments" -> {
					int n = 6;
					float w = 3.2f * u, gap = u, total = n * w + (n - 1) * gap, h = Math.max(2f, 2f * u);
					for (int i = 0; i < n; i++) rect(d, cx - total / 2 + i * (w + gap), cy, w, h, (i + 1f) / n <= p + 0.001f ? fg : bg);
				}
				case "battery" -> {
					float w = 16f * u, h = 7f * u, t = Math.max(1f, u);
					rect(d, cx - w / 2, cy, w, t, fg);
					rect(d, cx - w / 2, cy + h - t, w, t, fg);
					rect(d, cx - w / 2, cy, t, h, fg);
					rect(d, cx + w / 2 - t, cy, t, h, fg);
					rect(d, cx + w / 2, cy + h * 0.28f, 1.5f * u, h * 0.44f, fg);
					rect(d, cx - w / 2 + 2 * t, cy + 2 * t, (w - 4 * t) * p, h - 4 * t, fg);
				}
				case "brackets" -> {
					float w = 18f * u, h = 5f * u, t = Math.max(1f, u);
					rect(d, cx - w / 2, cy, t, h, fg);
					rect(d, cx - w / 2, cy, 3 * t, t, fg);
					rect(d, cx - w / 2, cy + h - t, 3 * t, t, fg);
					rect(d, cx + w / 2 - t, cy, t, h, fg);
					rect(d, cx + w / 2 - 3 * t, cy, 3 * t, t, fg);
					rect(d, cx + w / 2 - 3 * t, cy + h - t, 3 * t, t, fg);
					rect(d, cx - (w / 2 - 3 * t) * p, cy + h / 2 - t / 2, (w - 6 * t) * p, t, fg);
				}
				case "hairline" -> {
					float w = 22f * u;
					rect(d, cx - w / 2, cy, w, 1f, bg);
					rect(d, cx - w / 2, cy, w * p, 1f, fg);
				}
				default -> {
					float w = 18f * u, h = Math.max(2f, 2f * u);
					rect(d, cx - w / 2 - 1, cy - 1, w + 2, h + 2, bg);
					rect(d, cx - w / 2, cy, w * p, h, fg);
				}
			}
			d.pop();
		}

		private static void rect(Draw d, float x, float y, float w, float h, int argb) {
			if (w <= 0.4f || h <= 0.4f) return;
			d.fill(Math.round(x), Math.round(y), Math.round(x + w), Math.max(Math.round(y) + 1, Math.round(y + h)), argb);
		}
	}

	// ───────── Experience Bar ─────────
	public static final class XpBar extends HudModule {
		private float shown;

		/** The vanilla bar and level number are hidden while this returns true. */
		public boolean hidesVanilla() {
			return enabled() && bool("hideVanilla") && mc.player != null && mc.player.jumpableVehicle() == null;
		}

		@Override
		protected boolean hasContent() {
			return mc.gameMode != null && mc.gameMode.hasExperience();
		}

		@Override
		protected boolean ownBackground() {
			return true;
		}

		@Override
		protected void measure(Draw d, int[] size) {
			size[0] = i("width");
			size[1] = i("thickness") + (bool("level") ? 10 : 0);
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			float target = mc.player == null ? 0.6f : mc.player.experienceProgress;
			int level = mc.player == null ? 30 : mc.player.experienceLevel;
			if (mc.player != null && !hasContent()) {
				// editor preview in creative mode
				target = 0.6f;
				level = 30;
			}
			shown += (target - shown) * 0.12f;
			if (Math.abs(target - shown) < 0.002f || target < shown - 0.5f) shown = target;
			int t = i("thickness"), top = h - t, fill = Math.round(w * shown);
			int c1 = color("barColor"), c2 = color("barColor2");
			double time = System.currentTimeMillis() / 1000.0;
			String theme = str("theme");
			int bg = 0x99000000;
			switch (theme) {
				case "segments" -> {
					int n = 18, gap = 1;
					float sw = (w - (n - 1) * gap) / (float) n;
					for (int k = 0; k < n; k++) {
						int x1 = Math.round(k * (sw + gap)), x2 = Math.round(k * (sw + gap) + sw);
						d.fill(x1, top, x2, h, bg);
						float part = Math.max(0f, Math.min(1f, shown * n - k));
						if (part > 0) d.fill(x1, top, x1 + Math.round((x2 - x1) * part), h, Colors.lerp(c1, c2, k / (float) n));
					}
				}
				case "pulse" -> {
					d.fill(0, top, w, h, bg);
					d.fill(0, top, fill, h, Colors.lerp(c1, c2, 0.5f + 0.5f * (float) Math.sin(time * 3)));
				}
				case "glass" -> {
					d.fill(0, top, w, h, 0x33FFFFFF);
					d.fill(0, top, fill, h, Colors.alpha(c1, 0.75f));
					d.fill(0, top, w, top + 1, 0x55FFFFFF);
					d.fill(0, h - 1, w, h, 0x33000000);
				}
				case "rainbow" -> {
					d.fill(0, top, w, h, bg);
					for (int x = 0; x < fill; x += 4) d.fill(x, top, Math.min(fill, x + 4), h, Colors.hsv((float) ((x / (float) w + time * 0.15) % 1.0), 0.6f, 1f));
				}
				case "thin" -> {
					d.fill(0, h - 2, w, h - 1, bg);
					d.fill(0, h - 2, fill, h - 1, c1);
				}
				default -> {
					d.fill(0, top, w, h, bg);
					for (int x = 0; x < fill; x += 3) d.fill(x, top, Math.min(fill, x + 3), h, Colors.lerp(c1, c2, x / (float) Math.max(1, w)));
					// a highlight that keeps travelling along the filled part
					if (fill > 8) {
						int hx = (int) ((time * 60) % (fill + 30)) - 15;
						d.fill(Math.max(0, hx), top, Math.max(0, Math.min(fill, hx + 14)), h, 0x55FFFFFF);
					}
				}
			}
			if (bool("level")) {
				String s = String.valueOf(level);
				int tx = (w - d.textWidth(s)) / 2;
				d.text(s, tx + 1, 0, 0xFF000000, false);
				d.text(s, tx - 1, 0, 0xFF000000, false);
				d.text(s, tx, 1, 0xFF000000, false);
				d.text(s, tx, -1, 0xFF000000, false);
				d.text(s, tx, 0, c1, false);
			}
		}
	}

	// ───────── Shulker Preview ─────────
	public static final class ShulkerPreview extends Module {
		/** how often the preview was drawn (self-test) */
		public int drawn;
		/** set by the self-test: drawn in the middle of any open screen */
		public ItemStack debugStack;

		/** Contents of a shulker box item, or null when the stack is something else or the box is empty. */
		public static NonNullList<ItemStack> contents(ItemStack stack) {
			if (stack.isEmpty() || !(Block.byItem(stack.getItem()) instanceof ShulkerBoxBlock)) return null;
			ItemContainerContents c = stack.get(DataComponents.CONTAINER);
			if (c == null) return null;
			NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
			c.copyInto(items);
			for (ItemStack s : items) {
				if (!s.isEmpty()) return items;
			}
			return null;
		}

		public void screen(Draw d) {
			if (enabled() && debugStack != null && Compat.screen() != null) {
				draw(d, debugStack, d.width() / 2 - 90, d.height() / 2 + 60);
				return;
			}
			if (!enabled() || !(Compat.screen() instanceof AbstractContainerScreen<?> screen)) return;
			Slot slot = ((ContainerScreenAccessor) screen).air$hoveredSlot();
			if (slot == null || !slot.hasItem()) return;
			int mx = (int) mc.mouseHandler.getScaledXPos(mc.getWindow()), my = (int) mc.mouseHandler.getScaledYPos(mc.getWindow());
			draw(d, slot.getItem(), mx, my);
		}

		public void draw(Draw d, ItemStack box, int mx, int my) {
			NonNullList<ItemStack> items = contents(box);
			if (items == null) return;
			drawn++;
			float s = f("scale");
			int w = 9 * 18 + 8, h = 3 * 18 + 8;
			int pw = Math.round(w * s), ph = Math.round(h * s);
			int x = Math.max(4, Math.min(d.width() - pw - 4, mx + 12));
			int y = my - 30 - ph;
			if (y < 4) y = Math.min(d.height() - ph - 4, my + 44);
			DyeColor dye = ((ShulkerBoxBlock) Block.byItem(box.getItem())).getColor();
			int tint = bool("tint") ? 0xFF000000 | (dye == null ? 0x956794 : dye.getTextureDiffuseColor() & 0xFFFFFF) : Colors.ACCENT;
			d.push();
			d.translate(x, y);
			d.scale(s, s);
			Ui.round(d, 0, 0, w, h, 4, 0xF0090B10);
			Ui.roundOutline(d, 0, 0, w, h, 4, tint);
			for (int i = 0; i < 27; i++) {
				int sx = 4 + (i % 9) * 18, sy = 4 + (i / 9) * 18;
				d.fill(sx, sy, sx + 17, sy + 17, Colors.alpha(tint, 0.14f));
				ItemStack it = items.get(i);
				if (it.isEmpty()) continue;
				d.item(it, sx, sy);
				d.itemOverlay(it, sx, sy);
			}
			d.pop();
		}
	}

	// ───────── Waypoints ─────────
	public static final class Waypoints extends Module {
		public static final class Point {
			public String name;
			public double x, y, z;
			public boolean death;
		}

		private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
		private final Map<String, List<Point>> all = new HashMap<>();
		private boolean loaded, wasDead;
		private final float[] a = new float[3], b = new float[3];

		private static Path file() {
			return FabricLoader.getInstance().getConfigDir().resolve("airclient").resolve("waypoints.json");
		}

		private void load() {
			if (loaded) return;
			loaded = true;
			try {
				if (!Files.exists(file())) return;
				Map<String, List<Point>> read = GSON.fromJson(Files.readString(file()), new TypeToken<Map<String, List<Point>>>() {
				}.getType());
				if (read != null) all.putAll(read);
			} catch (Exception e) {
				System.err.println("[AirClient] waypoints could not be read: " + e);
			}
		}

		private void save() {
			try {
				Files.createDirectories(file().getParent());
				Files.writeString(file(), GSON.toJson(all));
			} catch (Exception e) {
				System.err.println("[AirClient] waypoints could not be saved: " + e);
			}
		}

		/** One list per world or server and dimension. */
		private String scope() {
			String world = mc.getCurrentServer() != null ? mc.getCurrentServer().ip
					: mc.getSingleplayerServer() != null ? "local:" + mc.getSingleplayerServer().getWorldData().getLevelName() : "unknown";
			return world + "|" + mc.level.dimension().identifier();
		}

		public List<Point> here() {
			load();
			return all.computeIfAbsent(scope(), k -> new ArrayList<>());
		}

		public Point add(String name, Vec3 pos, boolean death) {
			List<Point> list = here();
			if (death) list.removeIf(p -> p.death);
			Point p = new Point();
			p.name = name;
			p.x = Math.floor(pos.x) + 0.5;
			p.y = Math.floor(pos.y);
			p.z = Math.floor(pos.z) + 0.5;
			p.death = death;
			list.add(p);
			save();
			return p;
		}

		public boolean removeNearest(Vec3 pos) {
			List<Point> list = here();
			Point best = null;
			double bestD = Double.MAX_VALUE;
			for (Point p : list) {
				double dd = pos.distanceToSqr(p.x, p.y, p.z);
				if (dd < bestD) {
					bestD = dd;
					best = p;
				}
			}
			if (best == null) return false;
			list.remove(best);
			save();
			gg.airclient.compat.Compat.overlay(Component.literal("Removed " + best.name));
			return true;
		}

		@Override
		public boolean handlesKeyPress() {
			return true;
		}

		@Override
		public boolean onKey() {
			if (!enabled() || mc.player == null || mc.level == null) return true;
			if (mc.player.isShiftKeyDown()) {
				if (!removeNearest(mc.player.position())) gg.airclient.compat.Compat.overlay(Component.literal("No waypoints here"));
				return true;
			}
			int n = 1;
			for (Point p : here()) {
				if (!p.death) n++;
			}
			Point p = add("Waypoint " + n, mc.player.position(), false);
			gg.airclient.compat.Compat.overlay(Component.literal("Saved " + p.name + " (sneak + key removes the nearest)"));
			return true;
		}

		@Override
		public void tick() {
			if (mc.player == null || mc.level == null) return;
			boolean dead = mc.player.isDeadOrDying();
			if (dead && !wasDead && bool("deathPoint")) add("Death", mc.player.position(), true);
			wasDead = dead;
		}

		@Override
		public void frame(Draw d, float dt) {
			if (d == null || mc.player == null || mc.level == null) return;
			List<Point> list = here();
			if (list.isEmpty()) return;
			float gui = (float) mc.getWindow().getGuiScale();
			Fx.beginFrame(d, gui);
			Vec3 cam = Compat.cameraPos();
			double max = num("maxDistance");
			float scale = f("scale");
			for (Point p : list) {
				double dx = p.x - cam.x, dy = p.y - cam.y, dz = p.z - cam.z;
				double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
				if (max > 0 && dist > max) continue;
				// far marks are drawn on a sphere around the camera so they keep a stable place on screen
				double k = dist > 96 ? 96 / dist : 1;
				double wx = cam.x + dx * k, wy = cam.y + dy * k, wz = cam.z + dz * k;
				int color = p.death ? Colors.DANGER : color("color");
				if (bool("beam") && Fx.project(wx, wy, wz, a) && Fx.project(wx, wy + 48 * k + 6, wz, b) && a[2] > 0.3f && b[2] > 0.3f) {
					d.push();
					d.scale(1f / gui, 1f / gui);
					Fx.line(d, a[0], a[1], b[0], b[1], 7f, Colors.alpha(color, 0.18f));
					Fx.line(d, a[0], a[1], b[0], b[1], 2f, Colors.alpha(color, 0.8f));
					d.pop();
				}
				if (!Fx.project(wx, wy + 1.6 * k, wz, a) || a[2] < 0.3f) continue;
				String label = bool("distance") ? p.name + "  " + Math.round(dist) + "m" : p.name;
				int tw = d.textWidth(label);
				d.push();
				d.translate(a[0] / gui, a[1] / gui);
				d.scale(scale, scale);
				Ui.round(d, -tw / 2 - 4, -7, tw + 8, 13, 3, 0xB0090B10);
				d.fill(-tw / 2 - 4, 5, tw / 2 + 4, 6, color);
				d.text(label, -tw / 2, -4, 0xFFFFFFFF, false);
				d.pop();
			}
		}
	}

	// ───────── Auto Reconnect ─────────
	public static final class AutoReconnect extends Module {
		private static ServerData lastData;
		private static Screen seen;
		private static int ticksLeft, attempts;
		public static int started;

		public static void remember(ServerAddress address, ServerData data) {
			lastData = data;
		}

		private static AutoReconnect self() {
			return AirClient.modules() == null ? null : AirClient.modules().get(AutoReconnect.class);
		}

		/** Runs every client tick, also outside a world. */
		public static void clientTick() {
			Minecraft mc = Minecraft.getInstance();
			AutoReconnect m = self();
			if (m == null) return;
			if (mc.player != null) {
				attempts = 0;
				seen = null;
				// a singleplayer world has nothing to reconnect to
				if (mc.getSingleplayerServer() != null) lastData = null;
				return;
			}
			Screen screen = Compat.screen();
			if (screen instanceof TitleScreen || screen instanceof JoinMultiplayerScreen) {
				attempts = 0;
				seen = null;
				return;
			}
			if (!(screen instanceof DisconnectedScreen) || !m.enabled() || lastData == null) return;
			if (screen != seen) {
				seen = screen;
				ticksLeft = m.i("delay") * 20;
				return;
			}
			if (attempts >= m.i("attempts")) return;
			if (--ticksLeft > 0) return;
			attempts++;
			started++;
			ConnectScreen.startConnecting(new JoinMultiplayerScreen(new TitleScreen()), mc, ServerAddress.parseString(lastData.ip), lastData, false, null);
		}

		/** The countdown on the disconnect screen. */
		public static int screenCalls, screenDraws;

		public static void screen(Draw d) {
			screenCalls++;
			AutoReconnect m = self();
			if (m == null || !m.enabled() || lastData == null || !(Compat.screen() instanceof DisconnectedScreen) || Compat.screen() != seen) return;
			screenDraws++;
			int max = m.i("attempts");
			String s = attempts >= max ? "Auto Reconnect stopped after " + max + " tries"
					: "Reconnecting to " + lastData.ip + " in " + Math.max(1, (ticksLeft + 19) / 20) + "s  (try " + (attempts + 1) + "/" + max + ")";
			int w = d.textWidth(s) + 16, x = (d.width() - w) / 2, y = d.height() - 34;
			Ui.round(d, x, y, w, 18, 4, 0xD0090B10);
			Ui.roundOutline(d, x, y, w, 18, 4, attempts >= max ? Colors.DANGER : Colors.ACCENT);
			d.text(s, x + 8, y + 5, 0xFFFFFFFF, false);
		}

		public static boolean counting() {
			return seen != null && lastData != null;
		}
	}

	// ───────── Creamy Keys ─────────
	public static final class KeySounds extends Module {
		private static final SoundEvent KEY = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("airclient", "key"));
		private static final int[] CODES = codes();
		private final boolean[] down = new boolean[CODES.length + 2];
		private boolean primed;
		public int played;

		private static int[] codes() {
			List<Integer> list = new ArrayList<>();
			for (int k = 32; k <= 96; k++) list.add(k);
			for (int k = 256; k <= 269; k++) list.add(k);
			for (int k = 280; k <= 301; k++) list.add(k);
			for (int k = 320; k <= 347; k++) list.add(k);
			return list.stream().mapToInt(Integer::intValue).toArray();
		}

		@Override
		protected void onEnable() {
			primed = false;
		}

		public void click() {
			played++;
			float var = f("pitchVariation");
			mc.getSoundManager().play(SimpleSoundInstance.forUI(KEY, 1f + (Fx.RNG.nextFloat() * 2f - 1f) * var, f("volume")));
		}

		@Override
		public void frame(Draw d, float dt) {
			int pressed = 0;
			for (int i = 0; i < CODES.length; i++) {
				boolean now = Keys.down(CODES[i]);
				if (now && !down[i]) pressed++;
				down[i] = now;
			}
			if (bool("mouse")) {
				boolean l = mc.mouseHandler.isLeftPressed(), r = mc.mouseHandler.isRightPressed();
				if (l && !down[CODES.length]) pressed++;
				if (r && !down[CODES.length + 1]) pressed++;
				down[CODES.length] = l;
				down[CODES.length + 1] = r;
			}
			// the first frame only records which keys are already held
			if (primed && pressed > 0) click();
			primed = true;
		}
	}
}
