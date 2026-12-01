package gg.airclient.modules;

import gg.airclient.AirClient;
import gg.airclient.core.HudModule;
import gg.airclient.core.Module;
import gg.airclient.fx.Fx;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.gfx.Ui;
import gg.airclient.track.Combat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Music and combat visuals ported to Minecraft 26.3 from "Versefall" (MIT licence,
 * (c) VerseFall-Development; see META-INF/licenses/versefall-MIT.txt): Title Drop, Lyric Pulse,
 * Song Progress, Album Glow, Music Notes, Visualizer, Hit Markers, Kill Streak and the Death Effect.
 * The timing, easing and layout follow the original; drawing uses Air Client's own renderer.
 */
public final class VerseVisuals {
	private VerseVisuals() {
	}

	private static final Minecraft mc = Minecraft.getInstance();
	private static final String BOLD = "airclient:lyrics_montserrat_bold", MEDIUM = "airclient:lyrics_montserrat";

	// ───────── shared music state ─────────

	private static String songKey = "";
	private static long songAt;

	/** The playing song, or null. Also notices a new song. */
	static Media.Track song() {
		Media.Track t = Media.track();
		if (t == null || t.title().isBlank()) return null;
		String key = t.title() + "\u0000" + t.artist();
		if (!key.equals(songKey)) {
			songKey = key;
			songAt = System.currentTimeMillis();
		}
		return t;
	}

	static boolean playing() {
		Media.Track t = song();
		return t != null && t.playing();
	}

	/** The colour of the song (from the album cover when the Spotify overlay has one), or the Air accent. */
	static int songColor(boolean useSong) {
		int c = Extras.Spotify.songColor;
		return useSong && c != 0 ? c : Colors.ACCENT;
	}

	/** 1 right when a lyric line starts, fading to 0 over ms. */
	static float lineFlash(long ms) {
		long at = Media.lineStartedAt, age = System.currentTimeMillis() - at;
		if (at == 0 || age >= ms) return 0f;
		float t = 1f - age / (float) ms;
		return t * t;
	}

	static float ease(float t) {
		t = Math.max(0f, Math.min(1f, t));
		return 1f - (1f - t) * (1f - t) * (1f - t);
	}

	static float back(float t) {
		t = Math.max(0f, Math.min(1f, t));
		float c = 1.7f, u = t - 1f;
		return 1f + (c + 1f) * u * u * u + c * u * u;
	}

	static int mixWhite(int c, float k) {
		return Colors.lerp(c, 0xFFFFFFFF, k);
	}

	/** A horizontal gradient drawn as thin vertical slices (the surface only has vertical gradients). */
	static void hgradient(Draw d, float x, float y, float w, float h, int left, int right) {
		int n = Math.max(1, Math.min(48, Math.round(w / 3f)));
		for (int i = 0; i < n; i++) {
			int x1 = Math.round(x + w * i / n), x2 = Math.round(x + w * (i + 1) / n);
			if (x2 > x1) d.fill(x1, Math.round(y), x2, Math.round(y + h), Colors.lerp(left, right, (i + 0.5f) / n));
		}
	}

	/** Soft glow along all four screen edges. */
	static void edgeGlow(Draw d, float depth, int col) {
		int clear = col & 0xFFFFFF;
		int w = d.width(), h = d.height(), t = Math.max(1, Math.round(depth));
		d.gradient(0, 0, w, t, col, clear);
		d.gradient(0, h - t, w, h, clear, col);
		hgradient(d, 0, 0, t, h, col, clear);
		hgradient(d, w - t, 0, t, h, clear, col);
	}

	/** Text in one of the bundled fonts at a pixel size, top-left at x, y. */
	static void text(Draw d, String font, String s, float x, float y, float size, int argb) {
		float k = size / 9f;
		d.push();
		d.translate(x, y);
		d.scale(k, k);
		d.text(s, font, 0, 0, argb, false);
		d.pop();
	}

	static float width(Draw d, String font, String s, float size) {
		return d.textWidth(s, font) * size / 9f;
	}

	static String fit(Draw d, String font, String s, float size, float max) {
		if (width(d, font, s, size) <= max) return s;
		while (s.length() > 1 && width(d, font, s + "..", size) > max) s = s.substring(0, s.length() - 1);
		return s.trim() + "..";
	}

	static void circle(Draw d, float cx, float cy, float r, int argb) {
		int rr = Math.max(1, Math.round(r));
		Ui.round(d, Math.round(cx - r), Math.round(cy - r), rr * 2, rr * 2, rr, argb);
	}

	static void ring(Draw d, float cx, float cy, float r, float width, int argb) {
		int n = 36;
		for (int i = 0; i < n; i++) {
			double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
			Fx.line(d, cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r, cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r, width, argb);
		}
	}

	private static boolean hudOff() {
		return mc.player == null || gg.airclient.compat.Compat.hudHidden();
	}

	// ───────── Title Drop ─────────
	/** When a new song starts its title drops onto the screen like a film title card. */
	public static final class TitleDrop extends Module {
		public long debugStart;

		@Override
		public void frame(Draw d, float dt) {
			if (d == null || hudOff()) return;
			Media.Track s = song();
			if (s == null) return;
			long start = Math.max(songAt, debugStart);
			float total = f("seconds") * 1000f, age = System.currentTimeMillis() - start;
			if (start == 0 || age < 0 || age > total) return;
			float in = ease(age / 450f), out = ease((total - age) / 600f), a = Math.min(in, out);
			if (a <= 0.01f) return;
			float sw = d.width(), sh = d.height();
			float size = 18f * f("size"), artistSize = size * 0.5f, labelSize = size * 0.32f;
			float cy = switch (str("position")) {
				case "top" -> size * 2.2f;
				case "bottom" -> sh - 60f - size;
				default -> sh * 0.3f;
			} + (1f - in) * 8f - (1f - out) * 6f;
			int songCol = songColor(bool("songColor"));
			if (bool("backdrop")) {
				float bandH = size * 4.2f;
				int dark = Colors.alpha(0xFF000000, 0.5f * a);
				hgradient(d, 0, cy - bandH / 2f, sw / 2f, bandH, 0, dark);
				hgradient(d, sw / 2f, cy - bandH / 2f, sw / 2f, bandH, dark, 0);
			}
			// "NOW PLAYING" with letters that draw together as it appears
			String label = "NOW PLAYING";
			float tracking = labelSize * (0.5f + (1f - in) * 1.2f);
			float lw = (label.length() - 1) * tracking;
			for (int i = 0; i < label.length(); i++) lw += width(d, BOLD, label.substring(i, i + 1), labelSize);
			float lx = (sw - lw) / 2f, ly = cy - size * 1.15f - labelSize * 0.5f;
			int labelColor = Colors.alpha(mixWhite(songCol, 0.35f), 0.9f * a);
			for (int i = 0; i < label.length(); i++) {
				String ch = label.substring(i, i + 1);
				text(d, BOLD, ch, lx, ly, labelSize, labelColor);
				lx += width(d, BOLD, ch, labelSize) + tracking;
			}
			String title = fit(d, BOLD, s.title(), size, sw * 0.8f);
			float tw = width(d, BOLD, title, size), ty = cy - size * 0.5f;
			text(d, BOLD, title, (sw - tw) / 2f + 1f, ty + 1f, size, Colors.alpha(0xFF000000, 0.35f * a));
			text(d, BOLD, title, (sw - tw) / 2f, ty, size, Colors.alpha(mixWhite(songCol, 0.85f), a));
			// an underline that grows out from the middle
			float line = Math.min(tw, 140f) * ease((age - 100f) / 600f);
			if (line > 1f) {
				int col = Colors.alpha(songCol, a);
				float uy = cy + size * 0.68f;
				hgradient(d, (sw - line) / 2f, uy, line / 2f, 1.2f, col & 0xFFFFFF, col);
				hgradient(d, sw / 2f, uy, line / 2f, 1.2f, col, col & 0xFFFFFF);
			}
			float artistA = Math.min(ease((age - 150f) / 450f), out);
			if (artistA > 0.01f && !s.artist().isBlank()) {
				String artist = fit(d, MEDIUM, s.artist(), artistSize, sw * 0.8f);
				float aw = width(d, MEDIUM, artist, artistSize);
				float ay = cy + size * 1.15f - artistSize * 0.5f + (1f - ease((age - 150f) / 450f)) * 4f;
				text(d, MEDIUM, artist, (sw - aw) / 2f, ay, artistSize, Colors.alpha(0xFFDDDDDD, artistA));
			}
		}
	}

	// ───────── Lyric Pulse ─────────
	/** The screen edges glow softly each time a new lyric line starts. */
	public static final class LyricPulse extends Module {
		@Override
		public void frame(Draw d, float dt) {
			if (d == null || hudOff()) return;
			float a = lineFlash(i("length")) * f("strength");
			if (a <= 0.01f) return;
			float t = Math.min(d.width(), d.height()) * 0.12f * (0.6f + 0.4f * a);
			edgeGlow(d, t, Colors.alpha(songColor(bool("songColor")), a));
		}
	}

	// ───────── Song Progress ─────────
	/** A thin line in the song's colour fills up as the song plays. */
	public static final class SongProgress extends Module {
		private float alpha;

		@Override
		public void frame(Draw d, float dt) {
			if (d == null || hudOff()) return;
			Media.Track s = song();
			if (s == null || s.lengthMs() <= 0) return;
			alpha += ((s.playing() ? 1f : 0.45f) - alpha) * Math.min(1f, dt * 6f);
			float a = alpha, p = Math.max(0f, Math.min(1f, s.now() / (float) s.lengthMs()));
			float sw = d.width(), sh = d.height(), th = f("thickness"), x = 0, w = sw;
			float y = switch (str("position")) {
				case "bottom" -> sh - th;
				case "hotbar" -> {
					th = Math.min(th, 2f);
					w = 182f;
					x = (sw - w) / 2f;
					yield sh - 24f;
				}
				default -> 0f;
			};
			int col = songColor(bool("songColor"));
			float fill = w * p;
			Ui.round(d, Math.round(x), Math.round(y), Math.round(w), Math.max(1, Math.round(th)), Math.round(th / 2f), Colors.alpha(0xFFFFFFFF, 0.12f * a));
			if (bool("glow") && fill > 1f) {
				int glow = Colors.alpha(col, 0.28f * a);
				float gh = th * 3f;
				d.gradient(Math.round(x), Math.round(y - gh), Math.round(x + fill), Math.round(y), glow & 0xFFFFFF, glow);
				d.gradient(Math.round(x), Math.round(y + th), Math.round(x + fill), Math.round(y + th + gh), glow, glow & 0xFFFFFF);
			}
			hgradient(d, x, y, fill, Math.max(1f, th), Colors.alpha(col, 0.65f * a), Colors.alpha(mixWhite(col, 0.3f), a));
			circle(d, x + fill, y + th / 2f, Math.max(1.2f, th * 1.1f), Colors.alpha(mixWhite(col, 0.6f), a));
		}
	}

	// ───────── Album Glow ─────────
	/** A soft glow in the album's colour breathes in from the screen edges while a song plays. */
	public static final class AlbumGlow extends Module {
		private float shown;
		private int color = Colors.ACCENT;

		@Override
		public void frame(Draw d, float dt) {
			if (d == null || hudOff()) return;
			boolean on = playing();
			shown += ((on ? 1f : 0f) - shown) * Math.min(1f, dt * (on ? 1.2f : 0.8f) * 3f);
			if (shown <= 0.01f) return;
			color = Colors.lerp(color, songColor(true), 0.04f);
			float t = (System.currentTimeMillis() % 100000L) / 1000f;
			float breathe = 0.8f + 0.2f * (float) Math.sin(t * 1.3f);
			float swell = bool("pulse") ? lineFlash(700) : 0f;
			float a = Math.min(1f, shown * f("strength") * (breathe + 0.6f * swell));
			float depth = Math.min(d.width(), d.height()) * (0.16f + 0.04f * swell);
			edgeGlow(d, depth, Colors.alpha(color, a * 0.55f));
		}
	}

	// ───────── Music Notes ─────────
	/** Little notes drift up around you while a song plays, in the song's colour. */
	public static final class MusicNotes extends Module {
		private static final class Note {
			double x, y, z;
			float rise, sway, size;
			long born, life;
			int color;
			boolean beamed;
		}

		private final List<Note> notes = new ArrayList<>();
		private final Random r = new Random();
		private float budget;
		private long burstFor;
		private final float[] p = new float[3];
		public int spawned;

		@Override
		public void tick() {
			long now = System.currentTimeMillis();
			notes.removeIf(n -> now - n.born > n.life);
			if (mc.player == null || !playing()) {
				budget = 0f;
				return;
			}
			budget += f("amount") / 20f;
			long line = Media.lineStartedAt;
			if (line != burstFor) {
				if (bool("onLyrics") && burstFor != 0) budget += 4f;
				burstFor = line;
			}
			int song = songColor(true);
			while (budget >= 1f) {
				budget--;
				if (notes.size() >= 16) continue;
				double angle = r.nextDouble() * Math.PI * 2, dist = 1.1 + r.nextDouble() * 0.8;
				Note n = new Note();
				n.x = mc.player.getX() + Math.cos(angle) * dist;
				n.z = mc.player.getZ() + Math.sin(angle) * dist;
				n.y = mc.player.getEyeY() + 0.1 + r.nextDouble() * 0.7;
				n.rise = 0.3f + r.nextFloat() * 0.2f;
				n.sway = (float) (r.nextDouble() * Math.PI * 2);
				n.life = 1800 + r.nextInt(1200);
				n.beamed = r.nextFloat() < 0.25f;
				n.size = 0.8f + r.nextFloat() * 0.4f;
				n.color = mixWhite(song, r.nextFloat() * 0.25f);
				n.born = now;
				notes.add(n);
				spawned++;
			}
			budget = Math.min(budget, 6f);
		}

		@Override
		public void frame(Draw d, float dt) {
			if (d == null || hudOff() || notes.isEmpty()) return;
			float gui = (float) mc.getWindow().getGuiScale();
			Fx.beginFrame(d, gui);
			long now = System.currentTimeMillis();
			for (Note n : notes) {
				float age = (now - n.born) / (float) n.life;
				float a = Math.min(1f, age * 6f) * (1f - ease((age - 0.6f) / 0.4f));
				double y = n.y + n.rise * age * n.life / 1000.0;
				double sway = Math.sin(n.sway + age * 6.0) * 0.12;
				if (!Fx.project(n.x + sway, y, n.z, p) || p[2] < 0.5f) continue;
				float px = Fx.pixelsPerBlock(p[2]) / gui;
				float size = Math.max(4f, Math.min(28f, px * 0.32f * n.size));
				String glyph = n.beamed ? "♫" : "♪";
				float gx = p[0] / gui, gy = p[1] / gui;
				// a dark chip with a ring in the song's colour, the note on top
				circle(d, gx, gy, size * 0.75f, Colors.alpha(0xFF0A0C12, 0.55f * a));
				ring(d, gx, gy, size * 0.75f, Math.max(1f, size * 0.08f), Colors.alpha(n.color, 0.9f * a));
				float w = width(d, BOLD, glyph, size);
				text(d, BOLD, glyph, gx - w / 2f, gy - size * 0.45f, size, Colors.alpha(0xFFFFFFFF, a));
			}
		}
	}

	// ───────── Visualizer ─────────
	/** Equalizer bars that bounce while a song plays, in the song's colour, kicking on every lyric line. */
	public static final class Visualizer extends HudModule {
		private static final int MAX = 48;
		private final float[] level = new float[MAX], peak = new float[MAX], noise = new float[MAX], noiseTarget = new float[MAX], phase = new float[MAX], speed = new float[MAX];
		private final Random random = new Random();
		private float energy;
		private long lastFrame, nextNoise;

		public Visualizer() {
			Random r = new Random(7L);
			for (int i = 0; i < MAX; i++) {
				phase[i] = r.nextFloat() * (float) (Math.PI * 2);
				speed[i] = 2.2f + r.nextFloat() * 3.5f;
			}
		}

		@Override
		protected boolean ownBackground() {
			return !bool("background");
		}

		@Override
		protected void measure(Draw d, int[] size) {
			size[0] = i("barsWidth");
			size[1] = i("barsHeight");
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			long nanos = System.nanoTime();
			float dt = lastFrame == 0 ? 0.016f : Math.min(0.1f, (nanos - lastFrame) / 1e9f);
			lastFrame = nanos;
			long ms = System.currentTimeMillis();
			float t = (ms % 1000000L) / 1000f;
			boolean live = playing() || mc.player == null;
			energy += ((live ? 1f : 0f) - energy) * Math.min(1f, dt * (live ? 6f : 2f));
			float kick = lineFlash(450);
			if (ms >= nextNoise) {
				for (int i = 0; i < MAX; i++) noiseTarget[i] = random.nextFloat();
				nextNoise = ms + 90;
			}
			int n = Math.max(6, Math.min(MAX, i("bars")));
			float gap = Math.max(1f, w / (float) n * 0.42f), bw = Math.max(0.8f, (w - gap * (n - 1)) / n);
			boolean mirror = str("style").equals("mirror");
			for (int i = 0; i < n; i++) {
				float f = (float) i / (n - 1);
				noise[i] += (noiseTarget[i] - noise[i]) * Math.min(1f, dt * 12f);
				float wave = 0.5f + 0.25f * (float) Math.sin(t * speed[i] + phase[i]) + 0.25f * (float) Math.sin(t * speed[i] * 0.53f + phase[i] * 1.7f);
				float shape = 0.9f - 0.55f * f, bass = (1f - f) * (1f - f);
				float target = energy * Math.max(0f, Math.min(1f, shape * (0.3f + 0.4f * wave + 0.35f * noise[i]) + kick * 0.55f * bass));
				float rate = target > level[i] ? 18f : 5f;
				level[i] += (target - level[i]) * Math.min(1f, dt * rate);
				peak[i] = level[i] > peak[i] ? level[i] : Math.max(level[i], peak[i] - dt * 0.45f);
				int base = str("colors").equals("accent") ? Colors.ACCENT : str("colors").equals("rainbow") ? Colors.hsv(f * 0.8f, 0.6f, 1f) : songColor(true);
				int tip = Colors.alpha(mixWhite(base, 0.55f), opacity), root = Colors.alpha(base, 0.9f * opacity);
				float bx = i * (bw + gap), bh = Math.max(bw, level[i] * h);
				if (mirror) {
					float mid = h / 2f;
					d.fill(Math.round(bx), Math.round(mid - bh / 2f), Math.round(bx + bw), Math.round(mid + bh / 2f), tip);
				} else {
					d.gradient(Math.round(bx), Math.round(h - bh), Math.round(bx + bw), h, tip, root);
					if (bool("peaks") && peak[i] > 0.04f) {
						float py = h - peak[i] * h - bw - 1.2f;
						d.fill(Math.round(bx), Math.round(py), Math.round(bx + bw), Math.round(py + Math.max(1f, bw * 0.6f)), Colors.alpha(0xFFFFFFFF, 0.75f * opacity));
					}
				}
			}
		}
	}

	// ───────── Hit Markers ─────────
	/** A crisp X flashes on the crosshair when a hit lands, bigger and red for the kill. */
	public static final class HitMarkers extends Module implements Combat.Listener {
		private long hitAt;
		private boolean kill;
		public int shown;

		@Override
		public void onHit(Combat.Hit hit) {
			hitAt = System.currentTimeMillis();
			kill = false;
		}

		@Override
		public void onKill(LivingEntity target, Vec3 pos) {
			hitAt = System.currentTimeMillis();
			kill = true;
		}

		public void debugHit(boolean asKill) {
			hitAt = System.currentTimeMillis();
			kill = asKill;
		}

		@Override
		public void frame(Draw d, float dt) {
			if (d == null || hudOff() || hitAt == 0) return;
			float life = f("time"), age = System.currentTimeMillis() - hitAt;
			if (age > life) return;
			shown++;
			boolean k = kill && bool("kills");
			float t = age / life, a = 1f - t * t * t;
			float grow = back(age / 110f);
			float arm = f("size") * (k ? 1.35f : 1f);
			float gap = arm * 0.6f + 1.5f * (1f - grow), len = arm * (0.4f + 0.6f * grow);
			int color = k ? 0xFFFF3B47 : switch (str("color")) {
				case "accent" -> Colors.ACCENT;
				case "song" -> songColor(true);
				default -> 0xFFFFFFFF;
			};
			float cx = d.width() / 2f, cy = d.height() / 2f, th = k ? 1.6f : 1.3f;
			arms(d, cx, cy, gap - 0.5f, len + 1f, th + 1.2f, Colors.alpha(0xFF000000, a * 0.4f));
			arms(d, cx, cy, gap, len, th, Colors.alpha(color, a));
			if (k) {
				float ringT = ease(age / life), rr = gap + len + 2f + ringT * arm * 1.6f;
				ring(d, cx, cy, rr, 1f, Colors.alpha(0xFFFF3B47, (1f - ringT) * 0.8f));
			}
		}

		private static void arms(Draw d, float cx, float cy, float gap, float len, float th, int color) {
			for (int dx = -1; dx <= 1; dx += 2) {
				for (int dy = -1; dy <= 1; dy += 2) {
					float ux = dx * 0.70710677f, uy = dy * 0.70710677f;
					Fx.line(d, cx + ux * gap, cy + uy * gap, cx + ux * (gap + len), cy + uy * (gap + len), th, color);
				}
			}
		}
	}

	// ───────── Kill Streak ─────────
	/** Each kill drops a pill near the top: KILL, DOUBLE KILL, TRIPLE KILL and up, with who you got. */
	public static final class KillStreak extends Module implements Combat.Listener {
		private static final String[] TITLES = {"KILL", "DOUBLE KILL", "TRIPLE KILL", "QUAD KILL", "RAMPAGE", "UNSTOPPABLE", "GODLIKE"};
		private long killAt;
		private int streak;
		private String who = "";
		public String lastTitle = "";

		@Override
		public void onKill(LivingEntity target, Vec3 pos) {
			if (bool("playersOnly") && !(target instanceof Player)) return;
			kill(target.getName().getString());
		}

		public void kill(String name) {
			long now = System.currentTimeMillis();
			streak = now - killAt < 12000L ? streak + 1 : 1;
			killAt = now;
			who = name;
		}

		@Override
		public void frame(Draw d, float dt) {
			if (d == null || hudOff() || killAt == 0) return;
			float age = System.currentTimeMillis() - killAt;
			if (age > 2600f) return;
			String title = TITLES[Math.max(0, Math.min(TITLES.length - 1, streak - 1))];
			lastTitle = title;
			String name = bool("names") ? who : "";
			float k = f("size");
			float h = 22f * k, titleSize = 8.2f * k, nameSize = 6.8f * k, badge = h - 8f * k;
			float titleW = width(d, BOLD, title, titleSize);
			float nameW = name.isEmpty() ? 0f : width(d, MEDIUM, name, nameSize) + 7f * k;
			float fullW = 4f * k + badge + 8f * k + titleW + nameW + 12f * k;
			float open = age < 2220f ? back(age / 340f) : ease((2600f - age) / 380f);
			float w = h + (fullW - h) * Math.max(0f, open);
			float a = Math.min(1f, Math.min(age / 120f, (2600f - age) / 160f));
			if (a <= 0.01f) return;
			float x = (d.width() - w) / 2f, y = d.height() * 0.27f - h / 2f;
			Ui.round(d, Math.round(x), Math.round(y), Math.round(w), Math.round(h), Math.round(h / 2f), Colors.alpha(0xE60A0C12, a));
			float flash = 1f - ease(age / 600f);
			Ui.roundOutline(d, Math.round(x), Math.round(y), Math.round(w), Math.round(h), Math.round(h / 2f), Colors.alpha(flash > 0.01f ? 0xFFFF3B47 : 0x40FFFFFF, a * Math.max(flash, 0.4f)));
			float cy = y + h / 2f, bx = x + 4f * k;
			float pop = 1f + 0.25f * (1f - ease(age / 220f));
			circle(d, bx + badge / 2f, cy, badge / 2f * pop, Colors.alpha(0xFFFF3B47, a));
			String num = String.valueOf(Math.max(1, streak));
			float ns = 7.4f * k * pop;
			text(d, BOLD, num, bx + badge / 2f - width(d, BOLD, num, ns) / 2f, cy - ns * 0.5f, ns, Colors.alpha(0xFFFFFFFF, a));
			float textA = a * Math.max(0f, Math.min(1f, (w - h) / Math.max(1f, fullW - h) * 1.6f - 0.6f));
			if (textA > 0.01f) {
				float tx = bx + badge + 8f * k;
				text(d, BOLD, title, tx, cy - titleSize * 0.5f, titleSize, Colors.alpha(0xFFFFFFFF, textA));
				if (!name.isEmpty()) text(d, MEDIUM, name, tx + titleW + 7f * k, cy - nameSize * 0.5f, nameSize, Colors.alpha(0xFF969AA3, textA));
			}
		}
	}

	// ───────── Death Effect ─────────
	/**
	 * What you see when you die: Shattered Glass, Flatline, Ascension or Signal Lost. The look is a
	 * full-screen pass inside the Air Client post effect; the heartbeat line of Flatline is drawn here.
	 */
	public static final class DeathEffect extends Module {
		public static final String[] KINDS = {"shattered", "flatline", "ascension", "signal"};
		private static final float[] BEATS = {0.05f, 0.75f};
		private record Cue(float at, SoundEvent sound, float volume, float pitch) {
		}
		private static Cue[][] cues;
		private static final Random RNG = new Random();
		private long diedAt = -1, previewUntil = -1;
		private boolean wasDead;
		private int mode, cue;

		private static Cue[][] cues() {
			if (cues == null) cues = new Cue[][]{
					{new Cue(0f, SoundEvents.GLASS_BREAK, 1f, 0.6f), new Cue(0.02f, SoundEvents.WARDEN_HEARTBEAT, 1f, 0.9f), new Cue(0.72f, SoundEvents.WARDEN_HEARTBEAT, 0.8f, 0.75f)},
					{new Cue(0.05f, SoundEvents.NOTE_BLOCK_BIT.value(), 0.7f, 1.9f), new Cue(0.75f, SoundEvents.NOTE_BLOCK_BIT.value(), 0.7f, 1.9f),
							new Cue(1.45f, SoundEvents.NOTE_BLOCK_FLUTE.value(), 0.8f, 1.9f), new Cue(1.75f, SoundEvents.NOTE_BLOCK_FLUTE.value(), 0.8f, 1.9f),
							new Cue(2.05f, SoundEvents.NOTE_BLOCK_FLUTE.value(), 0.7f, 1.9f)},
					{new Cue(0f, SoundEvents.BEACON_ACTIVATE, 1f, 1.3f), new Cue(0.6f, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 0.8f), new Cue(1.3f, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 1.1f)},
					{new Cue(0f, SoundEvents.BEACON_DEACTIVATE, 1f, 0.8f), new Cue(0.3f, SoundEvents.REDSTONE_TORCH_BURNOUT, 0.8f, 0.7f), new Cue(0.9f, SoundEvents.REDSTONE_TORCH_BURNOUT, 0.8f, 0.5f)}};
			return cues;
		}

		/** Seconds since death (or the preview started), or -1. */
		public float seconds() {
			return diedAt < 0 ? -1f : (System.currentTimeMillis() - diedAt) / 1000f;
		}

		public int mode() {
			return mode;
		}

		/** Shows an effect for four seconds without dying (self-test and settings preview). */
		public void preview(int type) {
			diedAt = System.currentTimeMillis();
			previewUntil = diedAt + 4000;
			mode = type >= 0 && type < 4 ? type : RNG.nextInt(4);
			cue = 0;
		}

		private int chosen() {
			String k = str("effect");
			for (int i = 0; i < KINDS.length; i++) if (KINDS[i].equals(k)) return i;
			return RNG.nextInt(4);
		}

		@Override
		public void tick() {
			boolean dead = mc.player != null && mc.player.getHealth() <= 0f;
			if (dead && !wasDead) {
				diedAt = System.currentTimeMillis();
				mode = chosen();
				cue = 0;
			}
			boolean previewing = previewUntil > System.currentTimeMillis();
			if (!previewing) previewUntil = -1;
			if (!dead && !previewing) diedAt = -1;
			wasDead = dead;
			if (diedAt >= 0 && bool("sounds")) {
				float t = seconds();
				Cue[] list = cues()[mode];
				for (; cue < list.length && t >= list[cue].at(); cue++)
					mc.getSoundManager().play(SimpleSoundInstance.forUI(list[cue].sound(), list[cue].pitch(), list[cue].volume()));
			}
		}

		@Override
		protected void onDisable() {
			diedAt = -1;
		}

		/** The two colours of the effect. */
		public int[] tints() {
			return switch (str("colors")) {
				case "accent" -> new int[]{Colors.ACCENT, Colors.ACCENT2};
				case "custom" -> new int[]{color("color1"), color("color2")};
				default -> new int[]{0xFFFFFFFF, 0xFFFFFFFF};
			};
		}

		/** Heartbeat strength right now (Shattered Glass and Flatline beat twice). */
		public float beat() {
			float t = seconds();
			if (t < 0 || mode > 1) return 0f;
			return pulse(t, BEATS[0], 0.09f) + 0.8f * pulse(t, BEATS[1], 0.1f);
		}

		public boolean cracks() {
			return bool("cracks");
		}

		@Override
		public void frame(Draw d, float dt) {
			// the green line of the heart monitor runs across the screen for Flatline
			if (d == null || diedAt < 0 || mode != 1 || mc.player == null) return;
			float w = d.width(), h = d.height(), t = seconds();
			float speed = w / 1.9f, head = Math.min(w, t * speed), midY = h * 0.5f, amp = Math.min(h * 0.16f, 46f);
			int[] tint = tints();
			float fadeIn = smooth(0f, 0.08f, t);
			float prevX = 0f, prevY = midY;
			for (float x = 0f; x <= head; x++) {
				float y = midY - amp * trace(x / speed);
				float age = (head - x) / w;
				float a = fadeIn * (0.25f + 0.75f * (1f - Math.min(1f, age * 1.4f)));
				int col = Colors.alpha(Colors.lerp(tint[0], tint[1], x / w), a);
				float top = Math.min(prevY, y) - 0.9f, bottom = Math.max(prevY, y) + 0.9f;
				d.fill(Math.round(prevX - 1.5f), Math.round(top - 2f), Math.round(x + 1.5f), Math.round(bottom + 2f), Colors.alpha(col, 0.18f));
				d.fill(Math.round(prevX), Math.round(top), Math.round(x + 1f), Math.round(bottom), col);
				prevX = x;
				prevY = y;
			}
			if (head < w) circle(d, head, prevY, 2.4f, Colors.alpha(0xFFFFFFFF, 0.95f * fadeIn));
		}

		private static float trace(float s) {
			float v = 0f;
			for (float b : BEATS) {
				float dd = s - b;
				v += 0.12f * gauss(dd + 0.1f, 0.03f);
				v -= 0.25f * gauss(dd - 0.015f, 0.008f);
				v += 1.0f * gauss(dd - 0.04f, 0.011f);
				v -= 0.45f * gauss(dd - 0.07f, 0.011f);
				v += 0.22f * gauss(dd - 0.22f, 0.045f);
			}
			return v;
		}

		private static float gauss(float x, float w) {
			return (float) Math.exp(-(x * x) / (2f * w * w));
		}

		private static float pulse(float t, float at, float width) {
			float x = (t - at) / width;
			return (float) Math.exp(-x * x);
		}

		private static float smooth(float a, float b, float x) {
			float t = Math.max(0f, Math.min(1f, (x - a) / (b - a)));
			return t * t * (3f - 2f * t);
		}
	}

	/** The death effect for the post pass, or null when nothing plays. */
	public static DeathEffect death() {
		if (AirClient.modules() == null) return null;
		DeathEffect m = AirClient.modules().get(DeathEffect.class);
		return m.enabled() && m.seconds() >= 0 ? m : null;
	}
}
