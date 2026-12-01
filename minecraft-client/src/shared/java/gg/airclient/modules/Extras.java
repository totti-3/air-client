package gg.airclient.modules;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.ptr.IntByReference;
import gg.airclient.core.HudModule;
import gg.airclient.core.Module;
import gg.airclient.fx.Fx;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.gfx.Ui;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Locale;

/** Second wave of visual modules. */
public final class Extras {
	private Extras() {
	}

	/** Marker module: its strength is read by the shader pipeline (see Pipeline). */
	public static final class MotionBlur extends Module {
	}

	public static final class Atmosphere extends Module {
		private float carry;

		@Override
		public void tick() {
			LocalPlayer p = mc.player;
			String style = str("style");
			if (p == null || mc.level == null || style.equals("none") || mc.isPaused()) return;
			int c1 = color("color1"), c2 = color("color2");
			float size = f("size"), glow = f("glow");
			float perTick = switch (style) {
				case "rain" -> 14f;
				case "snow" -> 6f;
				case "fireflies" -> 0.9f;
				case "ash" -> 3f;
				case "petals" -> 2f;
				default -> 2.5f;
			} * f("density") * Fx.density;
			carry += perTick;
			boolean skyOnly = bool("skyOnly") && !style.equals("fireflies");
			while (carry >= 1f) {
				carry -= 1f;
				double x = p.getX() + (Fx.RNG.nextDouble() - 0.5) * 26, z = p.getZ() + (Fx.RNG.nextDouble() - 0.5) * 26;
				double top = p.getY() + 9 + Fx.RNG.nextDouble() * 4;
				int ground = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
				if (skyOnly && ground > top) continue; // under a roof or overhang
				int col = Colors.lerp(c1, c2, Fx.RNG.nextFloat());
				switch (style) {
					case "rain" -> {
						float fall = (float) Math.max(0.3, (top - Math.max(ground, p.getY() - 6)) / 17.0);
						Fx.spawn(x, top, z, 0.4f, -17f, 0f, 0f, 0f, fall, 2.2f * size, col, col, Fx.SPARK, glow * 0.3f, 0.55f, false);
					}
					case "snow" -> {
						float fall = (float) Math.max(0.5, (top - Math.max(ground, p.getY() - 6)) / 1.8);
						Fx.spawn(x, top, z, (Fx.RNG.nextFloat() - 0.5f) * 0.6f, -1.8f, (Fx.RNG.nextFloat() - 0.5f) * 0.6f, 0f, 0f, Math.min(fall, 9f), 2.4f * size, 0xFFFFFFFF, col, Fx.CIRCLE,
								glow * 0.4f, 0.85f, true);
					}
					case "fireflies" -> {
						double y = Math.max(ground, p.getY() - 3) + 0.4 + Fx.RNG.nextDouble() * 3.5;
						Fx.spawn(x, y, z, (Fx.RNG.nextFloat() - 0.5f) * 0.5f, (Fx.RNG.nextFloat() - 0.4f) * 0.3f, (Fx.RNG.nextFloat() - 0.5f) * 0.5f, 0f, 0.1f, 4f + Fx.RNG.nextFloat() * 3f,
								2.8f * size, col, c2, Fx.CIRCLE, glow, 0.95f, true);
					}
					case "ash" -> Fx.spawn(x, p.getY() - 1 + Fx.RNG.nextDouble() * 8, z, 0.5f, 0.35f + Fx.RNG.nextFloat() * 0.4f, 0.2f, 0f, 0f, 5f, 1.8f * size, col, c2, Fx.SQUARE, glow * 0.5f,
							0.7f, true);
					case "petals" -> Fx.spawn(x, top - 3, z, 0.9f, -0.9f, (Fx.RNG.nextFloat() - 0.5f) * 0.8f, 0f, 0f, 8f, 3f * size, col, c2, Fx.HEART, glow * 0.3f, 0.9f, true);
					default -> Fx.spawn(x, p.getY() - 2 + Fx.RNG.nextDouble() * 12, z, 0f, 0.05f, 0f, 0f, 0f, 3f + Fx.RNG.nextFloat() * 3f, 2.2f * size, col, c2, Fx.STAR, glow, 0.9f, true);
				}
			}
		}

		/** Drawn below the vanilla HUD so the hotbar and chat stay untinted. */
		public void underlay(Draw d) {
			if (!enabled() || mc.player == null) return;
			if (bool("tint")) d.fill(0, 0, d.width(), d.height(), Colors.alpha(Colors.withAlpha(color("tintColor"), 255), f("tintStrength")));
			if (bool("vignette")) Fx.vignette(d, Colors.withAlpha(Colors.lerp(color("tintColor"), 0xFF000000, 0.75f), 150));
		}
	}

	/** A module that switches one of the bundled resource packs on and off. */
	public static class PackToggle extends Module {
		private final String pack;

		public PackToggle(String pack) {
			this.pack = pack;
		}

		private void set(boolean on) {
			var repo = mc.getResourcePackRepository();
			repo.reload();
			if (!repo.getAvailableIds().contains(pack)) {
				System.err.println("[AirClient] resource pack " + pack + " is not available");
				return;
			}
			boolean changed = on ? repo.addPack(pack) : repo.removePack(pack);
			// only reload resources when the selection really changed
			// no reload while the game is closing: it races with the shutdown of the font engine
			if (changed && !gg.airclient.AirClient.stopping()) mc.options.updateResourcePacks(repo);
		}

		@Override
		protected void onEnable() {
			set(true);
		}

		@Override
		protected void onDisable() {
			set(false);
		}
	}

	/** Ringed planet and soft star instead of moon and sun. */
	public static final class CustomSky extends PackToggle {
		public CustomSky() {
			super("airclient:air_sky");
		}
	}

	public static final class BlockOutline extends Module {
		private static final int[][] EDGES = {{0, 1}, {1, 3}, {3, 2}, {2, 0}, {4, 5}, {5, 7}, {7, 6}, {6, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
		private final float[][] pts = new float[8][3];

		public boolean hidesVanilla() {
			return enabled() && bool("hideVanilla");
		}

		@Override
		public void frame(Draw d, float dt) {
			if (mc.level == null || mc.player == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
			BlockPos pos = hit.getBlockPos();
			VoxelShape shape = mc.level.getBlockState(pos).getShape(mc.level, pos);
			if (shape.isEmpty()) return;
			AABB b = shape.bounds().move(pos).inflate(0.002);
			float gui = (float) mc.getWindow().getGuiScale();
			Fx.beginFrame(d, gui);
			boolean[] ok = new boolean[8];
			for (int k = 0; k < 8; k++) {
				ok[k] = Fx.project((k & 1) == 0 ? b.minX : b.maxX, (k & 2) == 0 ? b.minY : b.maxY, (k & 4) == 0 ? b.minZ : b.maxZ, pts[k]);
			}
			int color = bool("chroma") ? Colors.chroma(0f) : color("color");
			float w = f("width");
			d.push();
			d.scale(1f / gui, 1f / gui);
			for (int pass = bool("glow") ? 0 : 1; pass < 2; pass++) {
				int c = pass == 0 ? Colors.alpha(color, 0.22f) : color;
				float lw = pass == 0 ? w * 3.2f : w;
				for (int[] e : EDGES) {
					if (ok[e[0]] && ok[e[1]]) Fx.line(d, pts[e[0]][0], pts[e[0]][1], pts[e[1]][0], pts[e[1]][1], lw, c);
				}
			}
			d.pop();
		}
	}

	public static final class Spotify extends HudModule {
		private static final Identifier COVER = Identifier.fromNamespaceAndPath("airclient", "spotify_cover");
		private static final int COVER_PX = 64;
		private static volatile String title = "";
		/** Self-test only: a song title that the window poller must not overwrite. */
		private static volatile String simulated;
		private static volatile boolean supported = true;
		private static volatile boolean wantCover = true;
		/** decoded cover waiting to be uploaded on the render thread; empty array = "no cover for this song" */
		private static volatile int[] pendingCover;
		private static String coverFor = "";
		private static Thread poller;
		private boolean hasCover;
		private String line1 = "", line2 = "";

		/** Reads the title of the Spotify desktop window ("Artist - Song" while playing). */
		private static String readTitle() {
			final String[] found = {""};
			User32.INSTANCE.EnumWindows((hwnd, data) -> {
				if (!User32.INSTANCE.IsWindowVisible(hwnd)) return true;
				IntByReference pid = new IntByReference();
				User32.INSTANCE.GetWindowThreadProcessId(hwnd, pid);
				String exe = ProcessHandle.of(pid.getValue()).flatMap(h -> h.info().command()).orElse("");
				if (!exe.toLowerCase(Locale.ROOT).endsWith("spotify.exe")) return true;
				char[] buf = new char[512];
				int n = User32.INSTANCE.GetWindowText(hwnd, buf, buf.length);
				String t = n > 0 ? Native.toString(buf) : "";
				if (t.isBlank()) return true;
				found[0] = t;
				return false;
			}, null);
			return found[0];
		}

		private static boolean isSong(String t) {
			return t.contains(" - ") && !t.startsWith("Spotify");
		}

		/**
		 * Finds the album cover for "Artist - Song" through the public iTunes search (no account needed)
		 * and returns it as ARGB pixels, or an empty array when there is none. Only the artist and title
		 * are sent.
		 */
		static int[] fetchCover(String song) throws Exception {
			java.net.http.HttpClient http = java.net.http.HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(6)).build();
			String term = java.net.URLEncoder.encode(song.replace(" - ", " "), java.nio.charset.StandardCharsets.UTF_8);
			java.net.http.HttpRequest search = java.net.http.HttpRequest.newBuilder(java.net.URI.create("https://itunes.apple.com/search?media=music&entity=song&limit=1&term=" + term))
					.timeout(java.time.Duration.ofSeconds(8)).header("User-Agent", "AirClient").build();
			String body = http.send(search, java.net.http.HttpResponse.BodyHandlers.ofString()).body();
			com.google.gson.JsonObject json = com.google.gson.JsonParser.parseString(body).getAsJsonObject();
			if (!json.has("results") || json.getAsJsonArray("results").isEmpty()) return new int[0];
			com.google.gson.JsonObject hit = json.getAsJsonArray("results").get(0).getAsJsonObject();
			if (!hit.has("artworkUrl100")) return new int[0];
			String url = hit.get("artworkUrl100").getAsString();
			if (!url.startsWith("https://")) return new int[0];
			byte[] bytes = http.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(url)).timeout(java.time.Duration.ofSeconds(8)).build(),
					java.net.http.HttpResponse.BodyHandlers.ofByteArray()).body();
			java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
			if (img == null) return new int[0];
			int[] out = new int[COVER_PX * COVER_PX];
			for (int y = 0; y < COVER_PX; y++) {
				for (int x = 0; x < COVER_PX; x++) out[y * COVER_PX + x] = 0xFF000000 | img.getRGB(x * img.getWidth() / COVER_PX, y * img.getHeight() / COVER_PX);
			}
			return out;
		}

		private static synchronized void startPoller() {
			if (poller != null || !supported) return;
			if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
				supported = false;
				return;
			}
			poller = new Thread(() -> {
				String lookedUp = "";
				while (true) {
					try {
						String t = simulated != null ? simulated : readTitle();
						title = t;
						if (wantCover && isSong(t) && !t.equals(lookedUp)) {
							lookedUp = t;
							try {
								pendingCover = fetchCover(t);
							} catch (Exception e) {
								pendingCover = new int[0]; // offline or no match: just show no cover
							}
						}
						Thread.sleep(1500);
					} catch (InterruptedException e) {
						return;
					} catch (Throwable t) {
						// JNA unavailable or blocked: switch the overlay off instead of failing every poll
						supported = false;
						return;
					}
				}
			}, "Air Client Spotify overlay");
			poller.setDaemon(true);
			poller.start();
		}

		@Override
		protected void onEnable() {
			startPoller();
		}

		private boolean playing() {
			return isSong(title);
		}

		/** The most colourful average of the album cover, for effects in the colour of the song (0 = none yet). */
		public static volatile int songColor;

		private static int dominant(int[] px) {
			double r = 0, g = 0, b = 0, wsum = 0;
			for (int c : px) {
				int cr = (c >> 16) & 255, cg = (c >> 8) & 255, cb = c & 255;
				int max = Math.max(cr, Math.max(cg, cb)), min = Math.min(cr, Math.min(cg, cb));
				// saturated, not too dark pixels count most
				double w = (max - min) / 255.0 * (max / 255.0) + 0.02;
				r += cr * w;
				g += cg * w;
				b += cb * w;
				wsum += w;
			}
			int ir = (int) (r / wsum), ig = (int) (g / wsum), ib = (int) (b / wsum);
			int max = Math.max(ir, Math.max(ig, ib));
			// brighten so the colour reads on dark and light scenes
			if (max > 0 && max < 200) {
				double k = 200.0 / max;
				ir = (int) Math.min(255, ir * k);
				ig = (int) Math.min(255, ig * k);
				ib = (int) Math.min(255, ib * k);
			}
			return 0xFF000000 | ir << 16 | ig << 8 | ib;
		}

		/** Render thread: turns a downloaded cover into a texture. */
		private void uploadCover() {
			int[] px = pendingCover;
			if (px == null) return;
			pendingCover = null;
			coverFor = title;
			hasCover = px.length == COVER_PX * COVER_PX;
			if (!hasCover) return;
			songColor = dominant(px);
			com.mojang.blaze3d.platform.NativeImage img = new com.mojang.blaze3d.platform.NativeImage(COVER_PX, COVER_PX, false);
			for (int y = 0; y < COVER_PX; y++) for (int x = 0; x < COVER_PX; x++) img.setPixel(x, y, px[y * COVER_PX + x]);
			mc.getTextureManager().register(COVER, new net.minecraft.client.renderer.texture.DynamicTexture(() -> "airclient spotify cover", img));
		}

		@Override
		protected boolean hasContent() {
			wantCover = bool("cover");
			return supported && (playing() || !bool("hidePaused"));
		}

		private boolean showCover() {
			return bool("cover") && hasCover && playing() && coverFor.equals(title);
		}

		@Override
		protected void measure(Draw d, int[] size) {
			uploadCover();
			String t = title;
			if (!supported) {
				line1 = "Spotify overlay";
				line2 = "Windows only";
			} else if (playing()) {
				int cut = t.indexOf(" - ");
				line2 = t.substring(0, cut);
				line1 = t.substring(cut + 3);
			} else {
				line1 = t.isEmpty() ? "Spotify" : "Paused";
				line2 = t.isEmpty() ? "Not running" : "Spotify";
			}
			int left = showCover() ? 24 : 0;
			int max = i("maxWidth") - 16 - left;
			line1 = Ui.trim(d, line1, max);
			line2 = Ui.trim(d, line2, max);
			size[0] = left + 16 + Math.max(labelWidth(d, line1), d.textWidth(line2));
			size[1] = 20;
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			int x = 0;
			if (showCover()) {
				d.texture(COVER, 0, 0, 20, 20);
				x = 24;
			}
			int accent = Colors.alpha(0xFF1ED760, opacity);
			boolean play = playing() && bool("equalizer");
			for (int k = 0; k < 3; k++) {
				float t = (System.currentTimeMillis() % 100000L) / 1000f;
				int bar = play ? 4 + Math.round(6 + 6 * (float) Math.sin(t * (5.5 + k * 1.7) + k * 2.1)) : 5 + k * 2;
				bar = Math.max(3, Math.min(17, bar));
				Ui.round(d, x + k * 4, 19 - bar, 3, bar, 1, accent);
			}
			label(d, line1, x + 16, 1);
			d.text(line2, x + 16, 11, Colors.alpha(Colors.MUTED, opacity), false);
		}

		// ── playback buttons, only while the chat is open ──
		private static final int BTN = 22, BTN_H = 16, GAP = 3;
		private int btnX, btnY;
		private boolean buttonsShown;
		/** self-test: record the key instead of sending it */
		public static boolean dryRun;
		public static int lastMediaKey;

		/** Sends one of the Windows media keys; they act on whichever player Windows treats as active. */
		private static void mediaKey(int vk) {
			lastMediaKey = vk;
			if (dryRun || !supported) return;
			try {
				for (int up = 0; up < 2; up++) {
					com.sun.jna.platform.win32.WinUser.INPUT in = new com.sun.jna.platform.win32.WinUser.INPUT();
					in.type = new WinDef.DWORD(com.sun.jna.platform.win32.WinUser.INPUT.INPUT_KEYBOARD);
					in.input.setType("ki");
					in.input.ki.wVk = new WinDef.WORD(vk);
					in.input.ki.wScan = new WinDef.WORD(0);
					in.input.ki.time = new WinDef.DWORD(0);
					in.input.ki.dwExtraInfo = new com.sun.jna.platform.win32.BaseTSD.ULONG_PTR(0);
					in.input.ki.dwFlags = new WinDef.DWORD(up == 0 ? 0 : 2);
					User32.INSTANCE.SendInput(new WinDef.DWORD(1), (com.sun.jna.platform.win32.WinUser.INPUT[]) in.toArray(1), in.size());
				}
			} catch (Throwable t) {
				System.err.println("[AirClient] media key could not be sent: " + t);
			}
		}

		private static void triangle(Draw d, int x, int y, int size, boolean pointsRight, int argb) {
			for (int i = 0; i < size; i++) {
				// row i of a triangle that is widest in the middle
				int w = Math.max(1, Math.round((1f - Math.abs(i - (size - 1) / 2f) / (size / 2f)) * size * 0.8f));
				if (pointsRight) d.fill(x, y + i, x + w, y + i + 1, argb);
				else d.fill(x + Math.round(size * 0.8f) - w, y + i, x + Math.round(size * 0.8f), y + i + 1, argb);
			}
		}

		/** Drawn on top of open screens: previous, play / pause and next, while the chat is open. */
		public void chatControls(Draw d) {
			buttonsShown = false;
			if (!enabled() || !bool("controls") || !supported || !(gg.airclient.compat.Compat.screen() instanceof net.minecraft.client.gui.screens.ChatScreen)) return;
			int total = BTN * 3 + GAP * 2;
			if (bw > 0) {
				// under the overlay, or above it when there is no room
				btnX = bx + bw - total;
				btnY = by + bh + 3;
				if (btnY + BTN_H > d.height() - 18) btnY = by - BTN_H - 3;
			} else {
				btnX = d.width() - total - 4;
				btnY = d.height() - 40;
			}
			btnX = Math.max(2, Math.min(d.width() - total - 2, btnX));
			buttonsShown = true;
			double mx = mc.mouseHandler.xpos() * d.width() / Math.max(1, mc.getWindow().getScreenWidth());
			double my = mc.mouseHandler.ypos() * d.height() / Math.max(1, mc.getWindow().getScreenHeight());
			int green = 0xFF1ED760;
			for (int k = 0; k < 3; k++) {
				int x = btnX + k * (BTN + GAP);
				boolean hover = mx >= x && mx < x + BTN && my >= btnY && my < btnY + BTN_H;
				Ui.round(d, x - 1, btnY - 1, BTN + 2, BTN_H + 2, 5, hover ? green : Colors.LINE);
				Ui.round(d, x, btnY, BTN, BTN_H, 4, hover ? Colors.CARD_HOVER : Colors.BG2);
				int cx = x + BTN / 2, cy = btnY + BTN_H / 2, ink = hover ? green : Colors.TEXT;
				if (k == 0) {
					d.fill(cx - 5, cy - 4, cx - 3, cy + 4, ink);
					triangle(d, cx - 3, cy - 4, 8, false, ink);
				} else if (k == 2) {
					triangle(d, cx - 3, cy - 4, 8, true, ink);
					d.fill(cx + 3, cy - 4, cx + 5, cy + 4, ink);
				} else if (playing()) {
					d.fill(cx - 4, cy - 4, cx - 1, cy + 4, ink);
					d.fill(cx + 1, cy - 4, cx + 4, cy + 4, ink);
				} else {
					triangle(d, cx - 3, cy - 4, 8, true, ink);
				}
			}
		}

		/** A left click on an open screen; true when it hit one of the playback buttons. */
		public boolean click(double x, double y) {
			if (!buttonsShown || y < btnY || y >= btnY + BTN_H) return false;
			for (int k = 0; k < 3; k++) {
				int bxk = btnX + k * (BTN + GAP);
				if (x < bxk || x >= bxk + BTN) continue;
				// previous track, play / pause, next track
				mediaKey(k == 0 ? 0xB1 : k == 1 ? 0xB3 : 0xB0);
				return true;
			}
			return false;
		}

		/** Self-test: the middle of button k (0 previous, 1 play / pause, 2 next), or null when hidden. */
		public double[] buttonCentre(int k) {
			return buttonsShown ? new double[]{btnX + k * (BTN + GAP) + BTN / 2.0, btnY + BTN_H / 2.0} : null;
		}

		/** Self-test: pretends a song is playing so the cover lookup can be checked without Spotify. */
		public static void simulate(String song) throws Exception {
			simulated = song;
			title = song;
			pendingCover = fetchCover(song);
		}

		public boolean coverLoaded() {
			return hasCover;
		}
	}
}
