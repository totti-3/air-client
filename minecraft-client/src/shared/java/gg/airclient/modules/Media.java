package gg.airclient.modules;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.airclient.core.HudModule;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import net.fabricmc.loader.api.FabricLoader;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The song playing on this PC (Windows media controls) and its synced lyrics. */
public final class Media {
	private Media() {
	}

	// ───────── Windows media timeline ─────────

	/** One snapshot of the playing media session. */
	public record Track(String app, String title, String artist, String album, boolean playing, long positionMs, long lengthMs, long updatedAt) {
		/** The position right now: the reported one moved on by the time since it was reported. */
		public long now() {
			long p = positionMs + (playing ? Math.max(0, System.currentTimeMillis() - updatedAt) : 0);
			return lengthMs > 0 ? Math.min(p, lengthMs) : p;
		}

		public boolean spotify() {
			return app != null && app.toLowerCase(Locale.ROOT).contains("spotify");
		}
	}

	private static volatile Process process;
	private static volatile Track track;
	private static volatile String readerStatus = "not started";
	private static volatile long lastLine;
	/** set by the self-test: used instead of the real media session */
	public static volatile Track debugTrack;

	public static String readerStatus() {
		return readerStatus;
	}

	public static long lastLineAt() {
		return lastLine;
	}

	/** The current media session, or null. Starts the reader on first use. */
	public static Track track() {
		if (debugTrack != null) return debugTrack;
		ensureReader();
		return track;
	}

	private static synchronized void ensureReader() {
		if (process != null && process.isAlive()) return;
		if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
			readerStatus = "only on Windows";
			return;
		}
		if (System.currentTimeMillis() - lastStart < 10_000) return;
		lastStart = System.currentTimeMillis();
		try {
			Path script = FabricLoader.getInstance().getConfigDir().resolve("airclient").resolve("media-timeline.ps1");
			Files.createDirectories(script.getParent());
			try (InputStream in = Media.class.getResourceAsStream("/assets/airclient/media/smtc.ps1")) {
				if (in == null) throw new IllegalStateException("reader script missing from the jar");
				Files.write(script, in.readAllBytes());
			}
			readerStatus = "starting";
			process = new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-WindowStyle", "Hidden", "-File", script.toString(), String.valueOf(ProcessHandle.current().pid()))
					.redirectErrorStream(true).start();
			Process p = process;
			Thread t = new Thread(() -> read(p), "Air Client media timeline");
			t.setDaemon(true);
			t.start();
		} catch (Exception e) {
			readerStatus = "could not start: " + e.getMessage();
		}
	}

	private static long lastStart;
	private static int noise;

	private static void read(Process p) {
		try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
			String line;
			while ((line = r.readLine()) != null) {
				line = line.trim();
				if (!line.startsWith("{")) {
					if (!line.isEmpty() && noise++ < 5) System.out.println("[AirClient] media reader: " + line);
					continue;
				}
				try {
					JsonObject o = JsonParser.parseString(line).getAsJsonObject();
					if (p != process) return;
					lastLine = System.currentTimeMillis();
					if (!o.get("ok").getAsBoolean()) {
						readerStatus = "error: " + (o.has("error") ? o.get("error").getAsString() : "?");
						continue;
					}
					if (p != process) return;
					readerStatus = "running";
					if (!o.get("session").getAsBoolean()) {
						track = null;
						continue;
					}
					long now = o.get("now").getAsLong();
					long updated = Math.round(o.get("updated").getAsDouble());
					// convert the reader's clock to ours (both are this PC's clock, this only removes the pipe delay)
					long shift = System.currentTimeMillis() - now;
					track = new Track(str(o, "app"), str(o, "title"), str(o, "artist"), str(o, "album"), "Playing".equals(str(o, "status")), Math.round(o.get("position").getAsDouble()),
							Math.round(o.get("length").getAsDouble()), updated + shift);
				} catch (RuntimeException ignored) {
					// a partial line; the next one follows shortly
				}
			}
		} catch (Exception e) {
			if (p == process) readerStatus = "stopped: " + e.getMessage();
			return;
		}
		if (p == process) System.out.println("[AirClient] media reader ended unexpectedly");
		// a reader that was replaced or stopped on purpose does not report
		if (p == process) readerStatus = "stopped";
	}

	private static String str(JsonObject o, String k) {
		JsonElement e = o.get(k);
		return e == null || e.isJsonNull() ? "" : e.getAsString();
	}

	public static synchronized void stop() {
		if (process != null) process.destroyForcibly();
		process = null;
		track = null;
		lastStart = 0;
		readerStatus = "not started";
	}

	// ───────── Lyrics ─────────

	/** One lyrics line; for word-timed (enhanced) lyrics, when each word starts and where it starts in the text. */
	public record Line(long atMs, String text, long[] wordAt, int[] wordPos) {
		public Line(long atMs, String text) {
			this(atMs, text, new long[0], new int[0]);
		}

		/** How many characters of the line have been sung at the given time (whole line without word timing). */
		public int sungChars(long ms) {
			if (wordAt.length == 0) return text.length();
			int n = 0;
			for (int i = 0; i < wordAt.length; i++) if (wordAt[i] <= ms) n = i + 1;
			return n == 0 ? 0 : n < wordPos.length ? wordPos[n] : text.length();
		}
	}

	private static final Pattern WORD = Pattern.compile("<(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?>");

	private static long ms(String min, String sec, String frac) {
		String f = frac == null ? "0" : frac;
		return Long.parseLong(min) * 60_000 + Long.parseLong(sec) * 1000 + Math.round(Long.parseLong(f) * Math.pow(10, 3 - f.length()));
	}

	/** Removes the word stamps of enhanced LRC and remembers them. */
	private static Line withWords(long at, String raw) {
		Matcher w = WORD.matcher(raw);
		StringBuilder text = new StringBuilder();
		List<Long> times = new ArrayList<>();
		List<Integer> pos = new ArrayList<>();
		int last = 0;
		while (w.find()) {
			text.append(raw, last, w.start());
			times.add(ms(w.group(1), w.group(2), w.group(3)));
			// the word begins after any spaces that follow the stamp
			int start = text.length();
			pos.add(start);
			last = w.end();
		}
		text.append(raw.substring(last));
		String clean = text.toString().replaceAll("\\s+", " ").trim();
		if (times.isEmpty()) return new Line(at, clean);
		// positions were taken before trimming: map them onto the cleaned text by counting words
		String[] words = clean.split(" ");
		int count = Math.min(words.length, times.size());
		long[] wa = new long[count];
		int[] wp = new int[count];
		int cursor = 0;
		for (int i = 0; i < count; i++) {
			wa[i] = times.get(i);
			wp[i] = cursor;
			cursor += words[i].length() + 1;
		}
		return new Line(at, clean, wa, wp);
	}

	private static final Pattern STAMP = Pattern.compile("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]");

	/** Parses synced LRC lyrics ("[mm:ss.xx] text", several stamps per line allowed) into a sorted list. */
	public static List<Line> parseLrc(String lrc) {
		List<Line> out = new ArrayList<>();
		if (lrc == null) return out;
		for (String raw : lrc.split("\\r?\\n")) {
			Matcher m = STAMP.matcher(raw);
			List<Long> stamps = new ArrayList<>();
			int end = 0;
			while (m.find() && m.start() == end) {
				stamps.add(ms(m.group(1), m.group(2), m.group(3)));
				end = m.end();
			}
			if (stamps.isEmpty()) continue;
			String text = raw.substring(end).trim();
			for (long at : stamps) out.add(withWords(at, text));
		}
		out.sort((a, b) -> Long.compare(a.atMs, b.atMs));
		return out;
	}

	/** Index of the line that is being sung at the given time, or -1 before the first line. */
	public static int lineAt(List<Line> lines, long ms) {
		int lo = 0, hi = lines.size() - 1, found = -1;
		while (lo <= hi) {
			int mid = (lo + hi) >>> 1;
			if (lines.get(mid).atMs <= ms) {
				found = mid;
				lo = mid + 1;
			} else hi = mid - 1;
		}
		return found;
	}

	private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();

	private static String enc(String s) {
		return URLEncoder.encode(s, StandardCharsets.UTF_8);
	}

	private static HttpResponse<String> get(String url) throws Exception {
		return HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(12)).header("User-Agent", "AirClient/0.1.0 (Minecraft mod; lyrics overlay)").build(),
				HttpResponse.BodyHandlers.ofString());
	}

	/** Result of a lyrics lookup: synced lines, or plain text only, or nothing. */
	public record Found(List<Line> synced, String plain, boolean instrumental) {
	}

	/** "Song (feat. X) - Remastered 2011" -> "Song": the decorations streaming services add to titles. */
	public static String cleanTitle(String title) {
		String t = title;
		t = t.replaceAll("(?i)\\s*[\\(\\[](feat\\.?|ft\\.?|featuring|with)\\s[^\\)\\]]*[\\)\\]]", "");
		t = t.replaceAll("(?i)\\s+-\\s+(\\d{4}\\s+)?(remaster(ed)?|live|radio edit|single version|mono|stereo|bonus track|explicit|clean)\\b.*$", "");
		t = t.replaceAll("(?i)\\s*[\\(\\[](\\d{4}\\s+)?(remaster(ed)?|live|radio edit|single version|explicit|clean)[^\\)\\]]*[\\)\\]]", "");
		return t.trim().isEmpty() ? title : t.trim();
	}

	/** "A, B & C" or "A feat. B" -> "A". */
	public static String mainArtist(String artist) {
		String a = artist.split("(?i)\\s*(,|&|\\bfeat\\.?|\\bft\\.?|\\bx\\b|;)\\s*")[0].trim();
		return a.isEmpty() ? artist : a;
	}

	private static int seconds(JsonObject o) {
		return o.has("duration") && !o.get("duration").isJsonNull() ? (int) Math.round(o.get("duration").getAsDouble()) : -1;
	}

	/**
	 * Looks the song up on lrclib.net. Only artist, title, album and length are sent. Tries the exact
	 * entry first, then the title without "(feat. ...)" / "- Remastered" and the first artist, and among
	 * search results prefers synced lyrics whose length matches the playing song.
	 */
	public static Found lookup(String artist, String title, String album, long lengthMs) throws Exception {
		int len = lengthMs > 0 ? (int) Math.round(lengthMs / 1000.0) : -1;
		String cleanT = cleanTitle(title), cleanA = mainArtist(artist);
		JsonObject hit = null;
		for (String[] q : new String[][]{{artist, title}, {cleanA, cleanT}}) {
			String url = "https://lrclib.net/api/get?artist_name=" + enc(q[0]) + "&track_name=" + enc(q[1]);
			if (q[0].equals(artist) && album != null && !album.isBlank()) url += "&album_name=" + enc(album);
			if (len > 0) url += "&duration=" + len;
			HttpResponse<String> res = get(url);
			if (res.statusCode() == 200) {
				JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
				if (has(o, "syncedLyrics") || (o.has("instrumental") && o.get("instrumental").getAsBoolean())) {
					hit = o;
					break;
				}
				if (hit == null) hit = o;
			}
			if (q[0].equals(cleanA) && q[1].equals(cleanT)) break;
		}
		if (hit == null || !has(hit, "syncedLyrics")) {
			// search: synced lyrics first, then the closest length
			JsonObject best = null;
			int bestScore = Integer.MAX_VALUE;
			for (String[] q : new String[][]{{cleanA, cleanT}, {artist, title}}) {
				HttpResponse<String> search = get("https://lrclib.net/api/search?artist_name=" + enc(q[0]) + "&track_name=" + enc(q[1]));
				if (search.statusCode() != 200) continue;
				for (JsonElement e : JsonParser.parseString(search.body()).getAsJsonArray()) {
					JsonObject o = e.getAsJsonObject();
					int diff = len > 0 && seconds(o) > 0 ? Math.abs(seconds(o) - len) : 5;
					// a version more than 15 s longer or shorter is most likely a different recording
					int score = (has(o, "syncedLyrics") ? 0 : 1000) + (diff > 15 ? 500 : 0) + diff;
					if (score < bestScore) {
						bestScore = score;
						best = o;
					}
				}
				if (best != null && bestScore < 500) break;
			}
			if (best != null && (hit == null || has(best, "syncedLyrics"))) hit = best;
		}
		if (hit == null) return new Found(List.of(), null, false);
		boolean instrumental = hit.has("instrumental") && hit.get("instrumental").getAsBoolean();
		return new Found(has(hit, "syncedLyrics") ? parseLrc(hit.get("syncedLyrics").getAsString()) : List.of(), has(hit, "plainLyrics") ? hit.get("plainLyrics").getAsString() : null,
				instrumental);
	}

	private static boolean has(JsonObject o, String k) {
		return o.has(k) && !o.get(k).isJsonNull() && !o.get(k).getAsString().isBlank();
	}

	/**
	 * For each line: true when the same words were already sung earlier in the song (a repeated chorus line).
	 * Case, punctuation and spacing do not count; empty lines are never repeats.
	 */
	public static boolean[] repeatFlags(List<Line> lines) {
		boolean[] out = new boolean[lines.size()];
		java.util.Set<String> seen = new java.util.HashSet<>();
		for (int i = 0; i < lines.size(); i++) {
			String key = lines.get(i).text().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
			if (key.isEmpty()) continue;
			out[i] = !seen.add(key);
		}
		return out;
	}

	/** When the last lyric line began (wall clock ms), for effects that pulse with the lyrics. */
	public static volatile long lineStartedAt;

	/** Font ids of the lyrics: "minecraft" and "uniform"/"galactic" are the game's own, the rest are bundled OFL fonts. */
	public static String fontId(String name) {
		return switch (name) {
			case "minecraft" -> "";
			case "uniform" -> "minecraft:uniform";
			case "galactic" -> "minecraft:alt";
			default -> "airclient:lyrics_" + name;
		};
	}

	/**
	 * Synced lyrics of the playing song. Shown as a HUD element, in the world in front of you (each new line
	 * appears where you walk or look and stays there while you move on), or both.
	 */
	public static final class Lyrics extends HudModule {
		private volatile String loadedFor = "";
		private volatile Found found;
		private volatile String status = "";
		private volatile boolean loading;
		private int shownIndex = -2;
		private Line currentLine;
		private long currentMs;
		private long changedAt;

		public String status() {
			return status;
		}

		public Found found() {
			return found;
		}

		@Override
		protected void onDisable() {
			VerseLyrics.forget();
			Media.stop();
			phrases.clear();
			worldIndex = -3;
		}

		private Track current() {
			Track t = Media.track();
			if (t == null || t.title().isBlank() || t.artist().isBlank()) return null;
			if (str("player").equals("spotify") && !t.spotify() && Media.debugTrack == null) return null;
			return t;
		}

		private void ensureLyrics(Track t) {
			String key = t.artist() + "\u0000" + t.title();
			if (key.equals(loadedFor) || loading) return;
			loadedFor = key;
			found = null;
			loading = true;
			status = "looking up";
			Thread th = new Thread(() -> {
				try {
					Found f = lookup(t.artist(), t.title(), t.album(), t.lengthMs());
					found = f;
					status = f.instrumental() ? "instrumental" : !f.synced().isEmpty() ? "synced" : f.plain() != null ? "no timing" : "not found";
				} catch (Exception e) {
					status = "lookup failed";
					loadedFor = "";
				} finally {
					loading = false;
				}
			}, "Air Client lyrics lookup");
			th.setDaemon(true);
			th.start();
		}

		private Found repeatsFor;
		private boolean[] repeats = new boolean[0];

		/** True when the setting hides repeated lines and line i repeats an earlier one. */
		private boolean hidden(Found f, int i) {
			if (!bool("hideRepeats") || f == null || i < 0 || i >= f.synced().size()) return false;
			if (repeatsFor != f) {
				repeats = repeatFlags(f.synced());
				repeatsFor = f;
			}
			return repeats[i];
		}

		/** Character position where the word being sung starts (0 before the second word). */
		private int unsungFrom(Line timing, String text) {
			String[] words = text.split(" ");
			long[] at = timing.wordAt().length == words.length ? timing.wordAt() : null;
			if (at == null) return 0;
			int last = -1;
			for (int i = 0; i < words.length; i++) if (at[i] <= currentMs) last = i;
			int pos = 0;
			for (int i = 0; i < Math.max(0, last); i++) pos += words[i].length() + 1;
			return Math.min(pos, text.length());
		}

		/** Index of the line being sung, -1 before the first line, -2 when there are no synced lyrics. */
		private int index(Track t) {
			Found f = found;
			if (f == null || f.synced().isEmpty()) return -2;
			long ms = t.now() + i("offset");
			currentMs = ms;
			int idx = lineAt(f.synced(), ms);
			if (idx != shownIndex) {
				shownIndex = idx;
				changedAt = System.currentTimeMillis();
				if (idx >= 0) lineStartedAt = changedAt;
			}
			currentLine = idx >= 0 ? f.synced().get(idx) : null;
			return idx;
		}

		/** The lines to show: previous, current and next (null where there is none). */
		private String[] lines(Track t) {
			Found f = found;
			if (f == null) return new String[]{null, loading ? "..." : null, null};
			if (f.instrumental()) return new String[]{null, "♪ Instrumental ♪", null};
			if (f.synced().isEmpty()) return new String[]{null, status.equals("no timing") ? "No synced lyrics for this song" : "No lyrics found", null};
			int idx = index(t);
			String cur = idx < 0 ? "♪" : hidden(f, idx) ? null : f.synced().get(idx).text();
			if (cur != null && cur.isBlank()) cur = "♪";
			String prev = idx > 0 && !hidden(f, idx - 1) && str("sung").equals("fade") ? f.synced().get(idx - 1).text() : null;
			String next = idx + 1 < f.synced().size() && !hidden(f, idx + 1) ? f.synced().get(idx + 1).text() : null;
			return new String[]{prev, cur, next};
		}

		private boolean showHud() {
			return !str("mode").equals("world");
		}

		private boolean showWorld() {
			return !str("mode").equals("hud");
		}

		// ───────── text in the chosen font ─────────

		private String font() {
			return fontId(opt("font"));
		}

		private String styledText(String s) {
			return switch (str("textStyle")) {
				case "bold" -> "§l" + s;
				case "italic" -> "§o" + s;
				default -> s;
			};
		}

		private int width(Draw d, String s) {
			return d.textWidth(styledText(s), font());
		}

		private String trim(Draw d, String s, int max) {
			if (width(d, s) <= max) return s;
			String t = s;
			while (t.length() > 1 && width(d, t + "...") > max) t = t.substring(0, t.length() - 1);
			return t + "...";
		}

		/** One run of text with the chosen effect: outline, drop shadow, glow or plain. */
		private void put(Draw d, String s, int x, int y, int argb) {
			if (s.isEmpty() || (argb >>> 24) < 4) return;
			String st = styledText(s), f = font();
			float a = ((argb >>> 24) & 0xFF) / 255f;
			switch (opt("effect")) {
				case "outline" -> {
					int o = Colors.alpha(0xFF000000, a * 0.85f);
					d.text(st, f, x - 1, y, o, false);
					d.text(st, f, x + 1, y, o, false);
					d.text(st, f, x, y - 1, o, false);
					d.text(st, f, x, y + 1, o, false);
					d.text(st, f, x, y, argb, false);
				}
				case "glow" -> {
					int g = Colors.alpha(argb, a * 0.22f);
					for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) if (dx != 0 || dy != 0) d.text(st, f, x + dx, y + dy, g, false);
					d.text(st, f, x, y, argb, false);
				}
				case "plain" -> d.text(st, f, x, y, argb, false);
				default -> d.text(st, f, x, y, argb, true);
			}
		}

		/** A line centred on x (or starting at it), with already sung words in the accent colour. */
		private void line(Draw d, String text, Line timing, int x, int y, boolean center, int active, int rest) {
			int w = width(d, text);
			int left = center ? x - w / 2 : x;
			if (timing != null && timing.wordAt().length > 0 && text.equals(timing.text()) && bool("karaoke")) {
				int sung = Math.min(text.length(), timing.sungChars(currentMs));
				String done = text.substring(0, sung);
				put(d, done, left, y, active);
				put(d, text.substring(sung), left + width(d, done), y, rest);
			} else {
				put(d, text, left, y, active);
			}
		}

		// ───────── HUD element ─────────

		@Override
		protected boolean hasContent() {
			Track t = current();
			if (t == null) return false;
			ensureLyrics(t);
			if (!showHud()) return false;
			return !(bool("hidePaused") && !t.playing());
		}

		@Override
		protected boolean ownBackground() {
			return !showHud();
		}

		@Override
		protected void measure(Draw d, int[] size) {
			size[0] = Math.max(80, i("width"));
			size[1] = (str("lines").equals("1") ? 10 : 30) + (bool("title") ? 11 : 0);
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			Track t = current();
			String[] l = t == null ? new String[]{"Previous line", "Current line of the song", "Next line"} : lines(t);
			boolean center = !str("align").equals("left");
			int cx = center ? w / 2 : 0;
			int fade = Colors.alpha(textColor(), opacity);
			int y = 0;
			if (bool("title")) {
				String head = t == null ? "Artist - Song" : t.artist() + " - " + t.title();
				line(d, trim(d, head, w), null, cx, y, center, Colors.alpha(fade, 0.55f), 0);
				y += 11;
			}
			// the new line slides up into place for a moment after it changes
			float k = Math.min(1f, (System.currentTimeMillis() - changedAt) / 220f);
			int slide = Math.round((1f - k) * 4f);
			boolean three = !str("lines").equals("1");
			if (three && l[0] != null) line(d, trim(d, l[0], w), null, cx, y + slide, center, Colors.alpha(fade, 0.4f * k + 0.1f), 0);
			int cy = three ? y + 10 : y;
			if (l[1] != null) {
				String full = l[1];
				Line timing = t == null ? null : currentLine;
				if (t != null && str("sung").equals("words") && timing != null && full.equals(timing.text())) {
					// only the word being sung and what is still to come
					int from = unsungFrom(timing, full);
					if (from > 0) {
						full = full.substring(from);
						timing = null;
					}
				}
				String cur = trim(d, full, w);
				line(d, cur, timing, cx, cy + slide, center, Colors.alpha(colorOf("activeColor"), (0.5f + 0.5f * k) * opacity), Colors.alpha(fade, 0.75f));
			}
			if (three && l[2] != null) line(d, trim(d, l[2], w), null, cx, cy + 10 + slide, center, Colors.alpha(fade, 0.45f), 0);
		}

		// ───────── presets ─────────

		/** Style presets: each fixes font, effect, animation, placement and accents; "custom" uses the settings. */
		private static final java.util.Map<String, java.util.Map<String, String>> PRESETS = java.util.Map.of(
				"edit", java.util.Map.of("font", "russoone", "effect", "outline", "animation", "words", "placement", "around", "emphasis", "true", "sparks", "true"),
				"cinema", java.util.Map.of("font", "inter", "effect", "shadow", "animation", "fade", "placement", "ahead", "emphasis", "false", "sparks", "false"),
				"neon", java.util.Map.of("font", "audiowide", "effect", "glow", "animation", "words", "placement", "scattered", "emphasis", "true", "sparks", "true", "activeColor",
						"#FFFF4FD8", "emphasisColor", "#FF5CF2FF"),
				"minimal", java.util.Map.of("font", "minecraft", "effect", "shadow", "animation", "rise", "placement", "ahead", "emphasis", "false", "sparks", "false"));

		private String preset(String key) {
			java.util.Map<String, String> p = PRESETS.get(str("preset"));
			return p == null ? null : p.get(key);
		}

		/** A text setting, taken from the preset when one is chosen. */
		private String opt(String key) {
			String v = preset(key);
			return v != null ? v : str(key);
		}

		private boolean flag(String key) {
			String v = preset(key);
			return v != null ? Boolean.parseBoolean(v) : bool(key);
		}

		private int colorOf(String key) {
			String v = preset(key);
			return v != null ? Colors.parse(v, color(key)) : color(key);
		}

		// ───────── lyrics in the world ─────────

		/** A line placed in the world. It stays where it appeared; the next line appears ahead of you again. */
		private static final class Phrase {
			final String text;
			final Line timing;
			final String[] words;
			/** when each word is sung (real word timing, or spread over the line by word length) */
			final long[] wordAt;
			final boolean[] emphasis, sparked;
			net.minecraft.world.phys.Vec3 anchor;
			final double born;
			double died = -1, hiddenSince = -1;

			Phrase(String text, Line timing, long startMs, long endMs, net.minecraft.world.phys.Vec3 anchor, double born) {
				this.text = text;
				this.timing = timing;
				this.anchor = anchor;
				this.born = born;
				this.words = text.split(" ");
				this.wordAt = new long[words.length];
				this.emphasis = new boolean[words.length];
				this.sparked = new boolean[words.length];
				if (timing != null && timing.wordAt().length == words.length) {
					System.arraycopy(timing.wordAt(), 0, wordAt, 0, words.length);
				} else {
					// no word timing: the words follow each other over most of the line, longer words take longer
					long span = Math.max(400, Math.min(Math.max(0, endMs - startMs) * 8 / 10, words.length * 450L));
					int total = 0;
					for (String w : words) total += w.length() + 1;
					int acc = 0;
					for (int i = 0; i < words.length; i++) {
						wordAt[i] = startMs + span * acc / Math.max(1, total);
						acc += words[i].length() + 1;
					}
				}
				for (int i = 0; i < words.length; i++) {
					String w = words[i];
					String letters = w.replaceAll("[^\\p{L}]", "");
					emphasis[i] = (letters.length() >= 2 && letters.equals(letters.toUpperCase(Locale.ROOT)) && !letters.equals(letters.toLowerCase(Locale.ROOT))) || w.endsWith("!");
				}
			}
		}

		private final List<Phrase> phrases = new ArrayList<>();
		private int worldIndex = -3;
		private int side = 1;
		private final float[] p = new float[3];
		/** set by the self-test: how many phrases were drawn last frame */
		public int worldDrawn;
		/** self-test: words that started a spark burst */
		public int sparksFired;
		/** self-test: how many lines appeared in the world so far */
		public int linesAdded;
		/** set by the self-test: place new lines in this direction instead of the camera's */
		public float debugYaw = Float.NaN;

		/** How many lines are in the world right now, fading ones included (self-test). */
		public int phraseCount() {
			return phrases.size();
		}

		/** Text of the line that appeared last in the world (self-test). */
		public String newestWorldLine() {
			return phrases.isEmpty() ? "" : phrases.get(phrases.size() - 1).text;
		}

		/** True when the world lyrics use the 3D word style ported from Versefall. */
		public boolean versefall() {
			return enabled() && showWorld() && str("worldStyle").equals("versefall");
		}

		private void feedVerse() {
			VerseLyrics.Options o = new VerseLyrics.Options();
			o.scatter = str("vfLayout").equals("scatter");
			o.wordByWord = str("vfWords").equals("word");
			o.uppercase = bool("vfUppercase");
			o.follow = bool("vfFollow");
			o.flicker = bool("vfGlitch");
			o.size = f("vfSize");
			o.glow = f("vfGlow");
			o.outline = f("vfOutline");
			o.bounce = f("vfBounce");
			o.blur = f("vfBlur");
			o.distMin = i("vfDistMin");
			o.distMax = i("vfDistMax");
			String font = opt("font");
			o.font = fontId(font);
			o.wide = font.equals("exo2");
			o.textColor = textColor() & 0xFFFFFF;
			o.glowColor = colorOf("activeColor") & 0xFFFFFF;
			o.opacity = opacity;
			VerseLyrics.options(o);
			Track t = current();
			if (t == null || (bool("hidePaused") && !t.playing())) {
				VerseLyrics.setCurrentLine(null, 0, 0, 0);
				return;
			}
			ensureLyrics(t);
			int idx = index(t);
			Found f = found;
			if (idx < 0 || f == null || hidden(f, idx) || f.synced().get(idx).text().isBlank()) {
				VerseLyrics.setCurrentLine(null, 0, 0, 0);
				return;
			}
			Line line = f.synced().get(idx);
			long end = idx + 1 < f.synced().size() ? f.synced().get(idx + 1).atMs() : line.atMs() + 4000;
			VerseLyrics.setCurrentLine(line.text(), line.atMs(), end, currentMs);
		}

		private static double seconds() {
			return System.nanoTime() / 1e9;
		}

		private static final java.util.Random RANDOM = new java.util.Random();

		/**
		 * Where a new line goes: along where you walk (or look); straight ahead, alternately left and right
		 * of it ("around"), or anywhere in front ("scattered"). Never inside a wall.
		 */
		private net.minecraft.world.phys.Vec3 placement() {
			net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
			net.minecraft.world.phys.Vec3 eye = gg.airclient.compat.Compat.cameraPos();
			double yaw = Math.toRadians(Float.isNaN(debugYaw) ? gg.airclient.compat.Compat.cameraYaw() : debugYaw);
			if (str("follow").equals("walk") && mc.player != null) {
				double vx = mc.player.getX() - mc.player.xo, vz = mc.player.getZ() - mc.player.zo;
				if (vx * vx + vz * vz > 0.03 * 0.03) yaw = Math.atan2(-vx, vz);
			}
			double dist = num("distance"), height = num("height");
			switch (opt("placement")) {
				case "around" -> {
					side = -side;
					yaw += Math.toRadians(side * (16 + RANDOM.nextDouble() * 18));
					height += (RANDOM.nextDouble() - 0.4) * 1.2;
				}
				case "scattered" -> {
					yaw += Math.toRadians((RANDOM.nextDouble() - 0.5) * 90);
					dist *= 0.7 + RANDOM.nextDouble() * 0.5;
					height += (RANDOM.nextDouble() - 0.3) * 2.0;
				}
				default -> {
				}
			}
			double dx = -Math.sin(yaw), dz = Math.cos(yaw);
			net.minecraft.world.phys.Vec3 target = eye.add(dx * dist, height, dz * dist);
			var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, target, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE,
					mc.player));
			if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
				// in front of the wall instead of inside it, but never closer than 2.5 blocks
				double along = Math.max(2.5, eye.distanceTo(hit.getLocation()) - 0.6);
				target = eye.add(dx * along, height * along / dist, dz * along);
			}
			// a little sideways variety, so consecutive lines do not stack exactly on top of each other
			double s = (RANDOM.nextDouble() - 0.5) * num("spread");
			return target.add(dz * s, 0, -dx * s);
		}

		private static float ease(float t) {
			t = Math.max(0f, Math.min(1f, t));
			return 1f - (1f - t) * (1f - t) * (1f - t);
		}

		/** Ease with a small overshoot, for words that pop in. */
		private static float back(float t) {
			t = Math.max(0f, Math.min(1f, t));
			float c = 1.9f;
			return 1f + (c + 1f) * (float) Math.pow(t - 1f, 3) + c * (float) Math.pow(t - 1f, 2);
		}

		@Override
		public void frame(Draw d, float dt) {
			worldDrawn = 0;
			net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
			if (d == null || mc.level == null || mc.player == null || !showWorld()) {
				VerseLyrics.setCurrentLine(null, 0, 0, 0);
				return;
			}
			if (versefall()) {
				// the 3D words are drawn in the level pass (VerseLyrics); here only the line is fed in
				phrases.clear();
				feedVerse();
				return;
			}
			VerseLyrics.setCurrentLine(null, 0, 0, 0);
			Track t = current();
			double now = seconds();
			long ms = currentMs;
			if (t == null || (bool("hidePaused") && !t.playing())) {
				for (Phrase ph : phrases) if (ph.died < 0) ph.died = now;
			} else {
				ensureLyrics(t);
				int idx = index(t);
				ms = currentMs;
				String text = null;
				Line timing = null;
				long start = ms, end = ms + 3000;
				Found f = found;
				if (idx >= 0) {
					timing = f.synced().get(idx);
					start = timing.atMs();
					end = idx + 1 < f.synced().size() ? f.synced().get(idx + 1).atMs() : start + 4000;
					// a line that was already sung earlier is left out when the setting says so
					text = timing.text().isBlank() || hidden(f, idx) ? null : timing.text();
				} else if (idx == -1 && bool("intro")) {
					text = "♪ " + t.artist() + " – " + t.title();
					start = ms - 10_000; // the song name appears at once, word for word only for lyrics
				} else if (f != null && f.instrumental() && bool("intro")) {
					idx = -4;
					text = "♪ " + t.title() + " ♪";
					start = ms - 10_000;
				}
				if (idx != worldIndex) {
					worldIndex = idx;
					if (str("sung").equals("fade")) {
						for (Phrase ph : phrases) if (ph.died < 0) ph.died = now;
					} else if (text != null) {
						// the next line is there: what was already sung is not shown alongside it
						phrases.clear();
					} else {
						for (Phrase ph : phrases) if (ph.died < 0) ph.died = now;
					}
					if (text != null) {
						phrases.add(new Phrase(text, timing, start, end, placement(), now));
						linesAdded++;
					}
				}
			}
			phrases.removeIf(ph -> ph.died >= 0 && now - ph.died > 0.9);
			while (phrases.size() > 6) phrases.remove(0);
			if (phrases.isEmpty()) return;

			float gui = (float) mc.getWindow().getGuiScale();
			gg.airclient.fx.Fx.beginFrame(d, gui);
			d.push();
			d.scale(1f / gui, 1f / gui);
			net.minecraft.world.phys.Vec3 cam = gg.airclient.compat.Compat.cameraPos();
			double camYaw = Math.toRadians(gg.airclient.compat.Compat.cameraYaw());
			double rx = -Math.cos(camYaw), rz = -Math.sin(camYaw);
			String anim = opt("animation");
			boolean emphasisOn = flag("emphasis"), sparksOn = flag("sparks"), karaoke = bool("karaoke");
			int activeColor = colorOf("activeColor"), emphasisColor = colorOf("emphasisColor");
			float size = f("size");
			for (Phrase ph : phrases) {
				boolean alive = ph.died < 0;
				// the current line moves ahead of you again if you leave it far behind or turn away from it for long
				double far = ph.anchor.distanceTo(cam);
				float in = ease((float) ((now - ph.born) / 0.45));
				float out = alive ? 1f : 1f - ease((float) ((now - ph.died) / 0.8));
				double lift = 0;
				float scale = 1f;
				switch (anim) {
					case "pop" -> scale = in < 1f ? 0.55f + 0.45f * in + (float) Math.sin(in * Math.PI) * 0.12f : 1f;
					case "fade", "words" -> lift = (1f - out) * 0.5;
					default -> lift = (in - 1f) * 0.45 + (1f - out) * 0.6;
				}
				if (!alive && anim.equals("pop")) scale *= 0.85f + 0.15f * out;
				net.minecraft.world.phys.Vec3 at = ph.anchor.add(0, lift, 0);
				boolean onScreen = gg.airclient.fx.Fx.project(at.x, at.y, at.z, p) && p[2] > 0.6f && p[0] > -200 && p[0] < d.width() * gui + 200 && p[1] > -100
						&& p[1] < d.height() * gui + 100;
				if (alive && bool("refollow")) {
					if (!onScreen || far > num("distance") * 3) {
						if (ph.hiddenSince < 0) ph.hiddenSince = now;
						else if (now - ph.hiddenSince > 0.8) {
							ph.anchor = placement();
							ph.hiddenSince = -1;
						}
					} else ph.hiddenSince = -1;
				}
				if (!onScreen) continue;
				// text height in blocks -> real pixels at this distance; capped so a line never fills the screen
				float lineBlocks = 0.32f * size;
				float ppb = gg.airclient.fx.Fx.pixelsPerBlock(p[2]);
				float px = Math.min(gui * 9f * 4.5f, lineBlocks * ppb);
				float s = px / 9f * scale;
				// close lines fade so they do not cover the view
				float near = Math.min(1f, (float) ((far - 1.2) / 1.5));
				float a = (anim.equals("words") ? out : in * out) * Math.max(0f, near);
				if (a <= 0.02f) continue;

				// lay the words out once per frame: emphasised words are bigger
				int n = ph.words.length;
				float[] scales = new float[n];
				float[] widths = new float[n];
				float space = width(d, " "), total = 0;
				for (int i = 0; i < n; i++) {
					scales[i] = emphasisOn && ph.emphasis[i] ? 1.3f : 1f;
					widths[i] = width(d, ph.words[i]) * scales[i];
					total += widths[i] + (i > 0 ? space : 0);
				}
				int lastSung = -1;
				for (int i = 0; i < n; i++) if (ph.wordAt[i] <= ms) lastSung = i;
				if (!alive) lastSung = n;

				d.push();
				d.translate(p[0], p[1]);
				d.scale(s, s);
				if (bool("worldBackground")) gg.airclient.gfx.Ui.round(d, Math.round(-total / 2) - 5, -7, Math.round(total) + 10, 16, 4, Colors.alpha(color("bgColor"), a));
				float x = -total / 2;
				boolean dropWords = str("sung").equals("words") && alive;
				for (int i = 0; i < n; i++) {
					float k = 1f, rise = 0f, ws = scales[i];
					if (dropWords && i + 1 < n && ph.wordAt[i + 1] <= ms) {
						float gone = (ms - ph.wordAt[i + 1]) / 200f;
						if (gone >= 1f) {
							x += widths[i] + space;
							continue;
						}
						// the word drifts up while it fades
						k = 1f - ease(gone);
						rise = -gone * 5f;
					}
					if (anim.equals("words") && alive) {
						float tWord = (ms - ph.wordAt[i]) / 230f;
						if (tWord < 0f) {
							x += widths[i] + space;
							continue;
						}
						if (k >= 1f) {
							k = ease(tWord);
							rise = (1f - k) * 6f;
						}
						ws *= 0.6f + 0.4f * back(tWord);
						if (sparksOn && !ph.sparked[i]) {
							ph.sparked[i] = true;
							sparksFired++;
							// the spark burst starts at the word's place in the world
							double blocksPerPx = s / ppb;
							double off = (x + widths[i] / 2) * blocksPerPx;
							spark(ph.anchor.add(rx * off, 0.05, rz * off), ph.emphasis[i] && emphasisOn ? emphasisColor : activeColor, ph.emphasis[i] && emphasisOn);
						}
					}
					int base;
					if (ph.emphasis[i] && emphasisOn) base = emphasisColor;
					else if (!karaoke) base = activeColor;
					else if (i == lastSung && alive) base = activeColor;
					else if (i < lastSung || !alive) base = textColor();
					else base = Colors.alpha(textColor(), 0.55f);
					int col = Colors.alpha(base, a * k * (alive ? 1f : 0.85f));
					d.push();
					// each word scales around its own middle, sitting on the line
					d.translate(x + widths[i] / 2, rise);
					d.scale(ws, ws);
					put(d, ph.words[i], Math.round(-width(d, ph.words[i]) / 2f), -4, col);
					d.pop();
					x += widths[i] + space;
				}
				d.pop();
				worldDrawn++;
			}
			d.pop();
		}

		/** A small burst of sparks where a word appears. */
		private static void spark(net.minecraft.world.phys.Vec3 at, int color, boolean big) {
			int count = big ? 10 : 5;
			for (int i = 0; i < count; i++) {
				double ang = RANDOM.nextDouble() * Math.PI * 2;
				float sp = 0.6f + RANDOM.nextFloat() * (big ? 1.6f : 0.9f);
				gg.airclient.fx.Fx.spawn(at.x, at.y, at.z, (float) Math.cos(ang) * sp, 0.4f + RANDOM.nextFloat() * 1.2f, (float) Math.sin(ang) * sp, 2.2f, 2.5f, 0.35f + RANDOM.nextFloat() * 0.35f,
						big ? 2.2f : 1.6f, color, 0xFFFFFFFF, gg.airclient.fx.Fx.SPARK, 0.9f, 1f, true);
			}
		}
	}
}
