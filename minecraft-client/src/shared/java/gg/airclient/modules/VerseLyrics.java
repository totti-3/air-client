package gg.airclient.modules;

import com.mojang.blaze3d.vertex.PoseStack;
import gg.airclient.compat.Compat;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Lyrics as real 3D text in the world: the words of the playing line appear scattered around where
 * you look (or as a row in front of you), tilted towards you, with a glow, an outline, a karaoke pop
 * and an optional glitch.
 *
 * Ported to Minecraft 26.3 from the 3D lyrics of "Versefall" (MIT licence, (c) VerseFall-Development;
 * see META-INF/licenses/versefall-MIT.txt). Placement, word timing, animation and the glow / outline /
 * glitch passes follow the original; drawing goes through the game's own text submission instead of
 * direct OpenGL calls, which 26.3 does not allow.
 */
public final class VerseLyrics {
	private VerseLyrics() {
	}

	/** The settings, read from the Lyrics module each frame. */
	public static final class Options {
		public boolean scatter = true, wordByWord = true, uppercase = true, follow = true, flicker;
		public float size = 0.17f, opacity = 1f, blur = 1f, glow = 1f, outline = 0.7f, bounce = 1f;
		public int distMin = 4, distMax = 9;
		public String font = "";
		public boolean wide;
		public int textColor = 0xFFFFFF, idleColor = 0xD6DAE6, glowColor = 0xDDE7FF;
	}

	private static final Random RNG = new Random();
	private static final int FULL_BRIGHT = 15728880;
	private static final int APPEAR_MS = 280, FADE_MS = 550, KARAOKE_MS = 250, MAX_PIECES = 32;
	private static final double MAX_SYLLABLE_MS = 260.0;
	private static final long WORD_LEAD_MS = 80L;
	private static final int OUTLINE_COLOR = 0x070A14;
	private static final float SCALE_PER_SIZE = 0.28f;
	private static final float[][] GLOW_OFFSETS = glowOffsets();
	private static final float[][] RING = ring(8);

	private static Options opt = new Options();
	private static final List<Piece> pieces = new ArrayList<>();
	private static final List<Pending> pending = new ArrayList<>();
	private static Vec3 followPos = Vec3.ZERO;
	private static long lastFollowNanos;
	private static long currentLineKey = Long.MIN_VALUE;
	private static CameraType lastPerspective;
	private static int lastLayoutKey = -1;
	/** self-test: how many words were drawn in the last world pass */
	public static int drawnLastFrame;

	private record Pending(String word, long sungAt, long fadeAt, int index) {
	}

	private static final class Piece {
		final String[] words;
		final long[] sungAt;
		final Vec3 pos, anchor = followPos;
		final float yaw, pitch, roll, fit;
		final double halfWidth, halfHeight;
		final float driftSeed = RNG.nextFloat() * 6.28f;
		long fadeAt = Long.MAX_VALUE;

		Piece(String[] words, long[] sungAt, Vec3 pos, float yaw, float pitch, float roll, float fit, double halfWidth, double halfHeight) {
			this.words = words;
			this.sungAt = sungAt;
			this.pos = pos;
			this.yaw = yaw;
			this.pitch = pitch;
			this.roll = roll;
			this.fit = fit;
			this.halfWidth = halfWidth;
			this.halfHeight = halfHeight;
		}
	}

	public static void options(Options o) {
		opt = o;
	}

	public static int pieceCount() {
		synchronized (pieces) {
			return pieces.size();
		}
	}

	private static Vec3 worldPos(Piece p) {
		return !opt.follow ? p.pos : p.pos.add(followPos.subtract(p.anchor));
	}

	private static void updateFollow(Minecraft mc, float partial) {
		Vec3 target = mc.player.getPosition(partial);
		long nowNs = System.nanoTime();
		float dt = lastFollowNanos == 0L ? 1f : Math.min(0.25f, (nowNs - lastFollowNanos) / 1e9f);
		lastFollowNanos = nowNs;
		if (followPos != Vec3.ZERO && followPos.distanceToSqr(target) <= 1024.0) {
			double k = 1.0 - Math.exp(-dt * 9.0);
			followPos = followPos.add(target.subtract(followPos).scale(k));
		} else followPos = target;
	}

	public static void forget() {
		synchronized (pieces) {
			pieces.clear();
			pending.clear();
		}
		followPos = Vec3.ZERO;
		currentLineKey = Long.MIN_VALUE;
	}

	/**
	 * Called every frame with the line being sung (null between lines). A new line retires the shown
	 * words and lays out the new ones.
	 */
	public static void setCurrentLine(String lineText, long lineStartMs, long lineEndMs, long progressMs) {
		long key = lineText == null ? Long.MIN_VALUE : lineStartMs;
		Minecraft mc = Minecraft.getInstance();
		CameraType perspective = mc.options.getCameraType();
		int layoutKey = (opt.wordByWord ? 0 : 1) | (opt.scatter ? 0 : 1) << 2 | opt.font.hashCode() << 4 | (opt.uppercase ? 1 << 3 : 0);
		if (key == currentLineKey && perspective == lastPerspective && layoutKey == lastLayoutKey) return;
		currentLineKey = key;
		lastPerspective = perspective;
		lastLayoutKey = layoutKey;
		long now = System.currentTimeMillis();
		synchronized (pieces) {
			for (Piece p : pieces) p.fadeAt = Math.min(p.fadeAt, now);
			pending.clear();
			if (lineText == null || mc.player == null) return;
			if (followPos == Vec3.ZERO || followPos.distanceToSqr(mc.player.position()) > 1024.0) followPos = mc.player.position();
			String text = opt.uppercase ? lineText.toUpperCase(Locale.ROOT) : lineText;
			String[] words = text.trim().split("\\s+");
			if (words.length == 0 || words[0].isEmpty()) return;
			long lineStart = now - (progressMs - lineStartMs);
			long[] sungAt = wordTimes(words, lineStart, lineEndMs - lineStartMs);
			Vec3 eye = Compat.cameraPos();
			float yaw = Compat.cameraYaw(), pitch = Compat.cameraPitch();
			if (!opt.wordByWord) {
				Vec3 pos = inFront(eye, opt.scatter ? scatterPos(eye, yaw, pitch, words, sungAt[0], lineEndMs - progressMs) : centerPos(eye, yaw, pitch));
				addPiece(words, sungAt, pos, eye, yaw, opt.scatter, 1f);
			} else if (opt.scatter) {
				long wordGap = words.length > 1 ? (sungAt[words.length - 1] - sungAt[0]) / (words.length - 1) : 300L;
				long lifetime = Math.max(1200L, Math.min(2400L, 4L * wordGap));
				for (int i = 0; i < words.length; i++) {
					if (sungAt[i] + lifetime >= now) pending.add(new Pending(words[i], sungAt[i], sungAt[i] + lifetime, i));
				}
			} else {
				// a row of words in front of you, each one appearing when it is sung
				Font tr = mc.font;
				float unit = worldScale() * stretch();
				float space = tr.width(styled(" ", false));
				float total = -space;
				for (String w : words) total += tr.width(styled(w, false)) + space;
				Vec3 right = Vec3.directionFromRotation(0f, yaw + 90f);
				Vec3 center = inFront(eye, centerPos(eye, yaw, pitch));
				float rowFit = (float) Math.min(1.0, 2.0 * center.distanceTo(eye) * Math.tan(Math.toRadians(horizontalFov() * 0.38)) / Math.max(total * unit, 0.001));
				unit *= rowFit;
				float cursor = -total / 2f;
				for (int i = 0; i < words.length; i++) {
					float w = tr.width(styled(words[i], false));
					Vec3 pos = center.add(right.scale((cursor + w / 2f) * unit));
					addPiece(new String[]{words[i]}, new long[]{sungAt[i]}, pos, eye, yaw, false, rowFit);
					cursor += w + space;
				}
			}
			while (pieces.size() > MAX_PIECES) pieces.remove(0);
		}
	}

	/** When each word is sung: spread over the line by syllables, at most 260 ms per syllable. */
	public static long[] wordTimes(String[] words, long lineStart, long lineLength) {
		int[] syl = new int[words.length];
		int total = 0;
		for (int i = 0; i < words.length; i++) {
			syl[i] = syllables(words[i]);
			total += syl[i];
		}
		double per = Math.min(lineLength * 0.85 / Math.max(1, total), MAX_SYLLABLE_MS);
		long[] at = new long[words.length];
		int before = 0;
		for (int i = 0; i < words.length; i++) {
			at[i] = lineStart - WORD_LEAD_MS + Math.round(before * per);
			before += syl[i];
		}
		return at;
	}

	static int syllables(String word) {
		String w = word.toLowerCase(Locale.ROOT);
		int groups = 0, letters = 0;
		boolean prev = false;
		for (int i = 0; i < w.length(); i++) {
			char c = w.charAt(i);
			if (Character.isLetter(c)) letters++;
			boolean vowel = "aeiouyàáâäãåèéêëìíîïòóôöõùúûüæœ".indexOf(c) >= 0;
			if (vowel && !prev) groups++;
			prev = vowel;
		}
		if (groups > 1 && w.endsWith("e") && !w.endsWith("le")) groups--;
		if (groups == 0) groups = Math.max(1, letters / 3);
		return Math.min(groups, 5);
	}

	private static Piece addPiece(String[] words, long[] sungAt, Vec3 pos, Vec3 eye, float playerYaw, boolean tilted, float maxFit) {
		double dist = pos.distanceTo(eye);
		double width = textWidth(words) * worldScale() * stretch();
		double halfFov = Math.toRadians(horizontalFov() * 0.38);
		float fit = (float) Math.min(maxFit, 2.0 * dist * Math.tan(halfFov) / Math.max(width, 0.001));
		double halfWidth = Math.toDegrees(Math.atan(width * fit / (2.0 * dist))) + 2.0;
		double halfHeight = Math.toDegrees(Math.atan(9.0 * worldScale() * fit / (2.0 * dist))) + 2.0;
		float yaw, pitch, roll;
		if (tilted) {
			float amount = words.length > 1 ? 0.4f : 1f;
			Vec3 d = pos.subtract(eye);
			double horiz = Math.sqrt(d.x * d.x + d.z * d.z);
			yaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90f + (RNG.nextFloat() - 0.5f) * 50f * amount;
			pitch = (float) -Math.toDegrees(Math.atan2(d.y, horiz));
			roll = (RNG.nextFloat() - 0.5f) * 16f * amount;
		} else {
			yaw = playerYaw;
			pitch = 0f;
			roll = 0f;
		}
		Piece piece = new Piece(words, sungAt, pos, yaw, pitch, roll, fit, halfWidth, halfHeight);
		pieces.add(piece);
		return piece;
	}

	private static void placePending(long now) {
		if (pending.isEmpty()) return;
		Vec3 eye = Compat.cameraPos();
		float yaw = Compat.cameraYaw(), pitch = Compat.cameraPitch();
		for (Iterator<Pending> it = pending.iterator(); it.hasNext();) {
			Pending w = it.next();
			if (now < w.sungAt() - 60L) continue;
			it.remove();
			if (now > w.fadeAt()) continue;
			long lifetime = w.fadeAt() - w.sungAt();
			Vec3 pos = frontCamera() ? scatterPos(eye, yaw, pitch, new String[]{w.word()}, w.sungAt(), lifetime)
					: crosshairScatter(eye, yaw, pitch, w.word(), w.index(), w.sungAt(), lifetime);
			Vec3 placed = inFront(eye, pos);
			float keepSize = (float) Math.min(1.0, placed.distanceTo(eye) / Math.max(0.01, pos.distanceTo(eye)) * 1.1);
			Piece p = addPiece(new String[]{w.word()}, new long[]{w.sungAt()}, placed, eye, yaw, true, keepSize);
			p.fadeAt = w.fadeAt();
		}
		while (pieces.size() > MAX_PIECES) pieces.remove(0);
	}

	/** Words gather around the crosshair: four preferred slots, the spot with the most room wins. */
	private static Vec3 crosshairScatter(Vec3 eye, float yaw, float pitch, String word, int index, long showAt, long lifetime) {
		double fovX = horizontalFov(), fovY = verticalFov();
		double spreadX = Math.min(fovX * 0.21, 18.0), spreadY = Math.min(fovY * 0.17, 10.0);
		int slot = index % 4;
		double preferX = -spreadX + slot * (2.0 * spreadX / 3.0);
		double preferY = (index % 2 == 0 ? 0.5 : -0.3) * spreadY;
		float min = opt.distMin, max = Math.max(min + 0.5f, opt.distMax);
		Vec3 best = null;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (int attempt = 0; attempt < 28; attempt++) {
			double reach = 3.0 + attempt * 0.6;
			double dx = Mth.clamp(preferX + RNG.nextGaussian() * reach, -spreadX * 1.25, spreadX * 1.25);
			double dy = Mth.clamp(preferY + RNG.nextGaussian() * reach * 0.6, -spreadY * 1.25, spreadY * 1.25);
			double dist = min + RNG.nextDouble() * (max - min);
			double width = textWidth(new String[]{word}) * worldScale() * stretch();
			double fit = Math.min(1.0, 2.0 * dist * Math.tan(Math.toRadians(fovX * 0.38)) / Math.max(width, 0.001));
			double halfW = Math.toDegrees(Math.atan(width * fit / (2.0 * dist))) + 2.0;
			double halfH = Math.toDegrees(Math.atan(9.0 * worldScale() * fit / (2.0 * dist))) + 2.0;
			Vec3 candidate = aboveFloor(eye.add(Vec3.directionFromRotation(pitch + (float) dy, yaw + (float) dx).scale(dist)));
			double gap = nearestGap(eye, candidate, halfW, halfH, showAt, showAt + lifetime);
			double score = Math.min(gap, 6.0) * 10.0 - Math.hypot(dx - preferX, dy - preferY) * 0.3;
			if (score > bestScore) {
				best = candidate;
				bestScore = score;
			}
		}
		return best;
	}

	/** Never inside a wall: a point behind a block moves in front of it. */
	private static Vec3 inFront(Vec3 eye, Vec3 pos) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || pos == null) return pos;
		BlockHitResult hit = mc.level.clip(new ClipContext(eye, pos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
		if (hit.getType() == HitResult.Type.MISS) return pos;
		double full = pos.distanceTo(eye);
		double d = Math.max(1.3, hit.getLocation().distanceTo(eye) - 0.8);
		return d >= full ? pos : eye.add(pos.subtract(eye).scale(d / full));
	}

	private static Vec3 scatterPos(Vec3 eye, float yaw, float pitch, String[] words, long showAt, long lifetime) {
		float min = opt.distMin, max = Math.max(min + 0.5f, opt.distMax);
		Vec3 best = null;
		double bestGap = Double.NEGATIVE_INFINITY;
		double fovX = horizontalFov(), fovY = verticalFov();
		for (int attempt = 0; attempt < 32; attempt++) {
			double dist = screenDist(min + RNG.nextDouble() * (max - min));
			double width = textWidth(words) * worldScale() * stretch();
			double fit = Math.min(1.0, 2.0 * dist * Math.tan(Math.toRadians(fovX * 0.38)) / Math.max(width, 0.001));
			double halfW = Math.toDegrees(Math.atan(width * fit / (2.0 * dist))) + 2.0;
			double halfH = Math.toDegrees(Math.atan(9.0 * worldScale() * fit / (2.0 * dist))) + 2.0;
			float dx = (float) ((RNG.nextDouble() * 2.0 - 1.0) * Math.max(0.0, fovX * 0.42 - halfW));
			float dy = (float) ((RNG.nextDouble() * 2.0 - 1.0) * Math.max(0.0, fovY * 0.38 - halfH));
			if (frontCamera()) {
				float edge = (float) Math.max(12.0, fovY * 0.38 - halfH);
				dy = (RNG.nextBoolean() ? 1 : -1) * (12f + RNG.nextFloat() * Math.max(0f, edge - 12f));
			}
			Vec3 candidate = aboveFloor(eye.add(Vec3.directionFromRotation(pitch + dy, yaw + dx).scale(dist)));
			double gap = nearestGap(eye, candidate, halfW, halfH, showAt, showAt + lifetime);
			if (gap > bestGap) {
				best = candidate;
				bestGap = gap;
			}
			if (gap > 4.0) break;
		}
		return best;
	}

	/** Angular room (degrees) between a new word and the words still visible at that time. */
	private static double nearestGap(Vec3 eye, Vec3 pos, double halfW, double halfH, long start, long end) {
		Vec3 dir = pos.subtract(eye).normalize();
		double yaw = Math.toDegrees(Math.atan2(-dir.x, dir.z)), pitch = Math.toDegrees(Math.atan2(-dir.y, Math.hypot(dir.x, dir.z)));
		double nearest = 180.0;
		for (Piece p : pieces) {
			boolean overlapsInTime = p.sungAt[0] < end + FADE_MS && (p.fadeAt == Long.MAX_VALUE || start < p.fadeAt + FADE_MS);
			if (!overlapsInTime) continue;
			Vec3 other = worldPos(p).subtract(eye).normalize();
			double oy = Math.toDegrees(Math.atan2(-other.x, other.z)), op = Math.toDegrees(Math.atan2(-other.y, Math.hypot(other.x, other.z)));
			double dx = Math.abs(Mth.wrapDegrees(yaw - oy)) - halfW - p.halfWidth;
			double dy = Math.abs(pitch - op) - halfH - p.halfHeight;
			nearest = Math.min(nearest, Math.max(dx, dy));
		}
		return nearest;
	}

	private static Vec3 centerPos(Vec3 eye, float yaw, float pitch) {
		float dist = (opt.distMin + opt.distMax) / 2f;
		if (frontCamera()) pitch -= (float) Math.min(16.0, verticalFov() * 0.28);
		else pitch = Mth.clamp(pitch, -12f, 5f);
		Vec3 pos = eye.add(Vec3.directionFromRotation(pitch, yaw).scale(screenDist(dist)));
		if (!frontCamera()) pos = pos.add(0.0, 0.8, 0.0);
		return aboveFloor(pos);
	}

	private static Vec3 aboveFloor(Vec3 pos) {
		Minecraft mc = Minecraft.getInstance();
		double y = Math.max(pos.y, mc.player.getY() + 1.35);
		for (int i = 0; i < 12; i++) {
			BlockPos block = BlockPos.containing(pos.x, y, pos.z);
			if (mc.level.getBlockState(block).getCollisionShape(mc.level, block).isEmpty()) break;
			y = block.getY() + 1.35;
		}
		return new Vec3(pos.x, y, pos.z);
	}

	private static double screenDist(double configured) {
		return frontCamera() ? Math.min(configured, 2.5) : configured;
	}

	private static boolean frontCamera() {
		return Minecraft.getInstance().options.getCameraType() == CameraType.THIRD_PERSON_FRONT;
	}

	private static int textWidth(String[] words) {
		Font tr = Minecraft.getInstance().font;
		int width = 0;
		for (String w : words) width += tr.width(styled(w, false)) + tr.width(" ");
		return width;
	}

	private static double verticalFov() {
		return Math.min(60, Minecraft.getInstance().options.fov().get());
	}

	private static double horizontalFov() {
		var window = Minecraft.getInstance().getWindow();
		double aspect = window.getWidth() / (double) Math.max(1, window.getHeight());
		return Math.toDegrees(2.0 * Math.atan(Math.tan(Math.toRadians(verticalFov() / 2.0)) * aspect));
	}

	// ───────── drawing ─────────

	/** Once per frame from the level render (Fabric's collect-submits event). The pose is camera-relative. */
	public static void render(PoseStack m, SubmitNodeCollector out, float partial) {
		drawnLastFrame = 0;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) return;
		long now = System.currentTimeMillis();
		Vec3 eye = mc.player.getEyePosition();
		synchronized (pieces) {
			updateFollow(mc, partial);
			placePending(now);
			pieces.removeIf(px -> now - px.fadeAt > FADE_MS || worldPos(px).distanceToSqr(eye) > 4096.0);
			if (pieces.isEmpty()) return;
			// a dark outline reads well in daylight; at night it is softer
			float daylight = 1f - Mth.clamp(mc.level.getSkyDarken() / 11f, 0f, 1f);
			float outline = opt.outline * (0.4f + 0.6f * daylight);
			Vec3 cam = Compat.cameraPos();
			for (Piece p : pieces) renderPiece(m, out, mc.font, p, now, cam, outline);
		}
	}

	private static void renderPiece(PoseStack m, SubmitNodeCollector out, Font tr, Piece p, long now, Vec3 cam, float outlineStrength) {
		long appearAt = p.sungAt[0];
		if (now < appearAt) return;
		float appear = clamp01((now - appearAt) / (float) APPEAR_MS);
		float fade = now < p.fadeAt ? 0f : clamp01((now - p.fadeAt) / (float) FADE_MS);
		float alpha = easeOutCubic(appear) * (1f - fade) * opt.opacity;
		if (alpha < 0.02f) return;
		float bounce = opt.bounce;
		float blur = opt.blur * Math.max(1f - appear, fade);
		float popScale = 1f - 0.6f * bounce * (1f - easeOutBack(appear, 2f));
		popScale *= 1f - 0.15f * fade;
		double rise = -0.4 * bounce * (1f - easeOutCubic(appear));
		double drift = Math.sin(now / 700.0 + p.driftSeed) * 0.05 * bounce;
		m.pushPose();
		Vec3 at = worldPos(p);
		m.translate(at.x - cam.x, at.y - cam.y + rise + drift, at.z - cam.z);
		gg.airclient.compat.Compat.rotate(m, com.mojang.math.Axis.YP, -p.yaw);
		gg.airclient.compat.Compat.rotate(m, com.mojang.math.Axis.XP, p.pitch);
		gg.airclient.compat.Compat.rotate(m, com.mojang.math.Axis.ZP, p.roll);
		float s = worldScale() * p.fit * popScale;
		m.scale(-s * stretch(), -s, s);
		boolean karaoke = p.words.length > 1;
		int current = -1;
		if (karaoke) for (int i = 0; i < p.words.length; i++) if (now >= p.sungAt[i]) current = i;
		Component[] texts = new Component[p.words.length];
		for (int i = 0; i < p.words.length; i++) texts[i] = styled(p.words[i], i == current);
		float space = tr.width(styled(" ", false));
		float total = -space;
		for (Component t : texts) total += tr.width(t) + space;
		float x = -total / 2f, y = -4.5f;
		for (int i = 0; i < texts.length; i++) {
			float w = tr.width(texts[i]);
			float wordAlpha = alpha, wordPop = 1f;
			int color = opt.textColor;
			if (karaoke && i != current) {
				wordAlpha = alpha * 0.85f;
				color = opt.idleColor;
			} else if (karaoke) {
				float sung = clamp01((now - p.sungAt[i]) / (float) KARAOKE_MS);
				if (sung < 1f) wordPop += 0.12f * bounce * (float) Math.sin(sung * Math.PI);
			}
			m.pushPose();
			m.translate(x + w / 2f, 0f, 0f);
			m.scale(wordPop, wordPop, 1f);
			drawWord(m, out, texts[i], -w / 2f, y, wordAlpha, blur, color, outlineStrength, glitch(now, p.driftSeed + i * 1.7f));
			m.popPose();
			x += w + space;
			drawnLastFrame++;
		}
		m.popPose();
	}

	/** Now and then a word jumps sideways and splits into cyan and pink for 70 ms. */
	private static float glitch(long now, float seed) {
		if (!opt.flicker) return 0f;
		long bucket = now / 70L;
		long h = bucket * -7046029254386353131L ^ Float.floatToIntBits(seed) * -4417276706812531889L;
		h ^= h >>> 29;
		h *= -4658895280553007687L;
		h ^= h >>> 32;
		float r = (h & 65535L) / 65536f;
		return r < 0.12f ? 0.15f + r / 0.12f * 0.85f : 0f;
	}

	private static void text(PoseStack m, SubmitNodeCollector out, Component t, float x, float y, int argb) {
		if (argb == 0) return;
		out.submitText(m, x, y, t.getVisualOrderText(), false, Font.DisplayMode.NORMAL, FULL_BRIGHT, argb, 0, 0);
	}

	private static void drawWord(PoseStack m, SubmitNodeCollector out, Component t, float x, float y, float alpha, float blur, int color, float outline, float glitch) {
		if (glitch > 0f) {
			x += (glitch - 0.55f) * 4f;
			alpha *= 0.55f + 0.3f * glitch;
		}
		// the passes are pushed slightly apart in depth, so they always layer glow < outline < text
		float glow = opt.glow;
		if (glow > 0.02f) {
			int c = argb(alpha * (0.1f + 0.05f * glow), opt.glowColor);
			float spread = 0.5f + 0.5f * glow;
			if (c != 0) {
				m.pushPose();
				m.translate(0f, 0f, 0.03f);
				for (float[] o : GLOW_OFFSETS) text(m, out, t, x + o[0] * spread, y + o[1] * spread, c);
				m.popPose();
			}
		}
		m.pushPose();
		m.translate(0f, 0f, 0.02f);
		if (blur > 0.01f) {
			for (int k = 1; k <= 2; k++) {
				int ghost = argb(alpha * 0.3f / k, color);
				float off = k * 1.6f * blur;
				text(m, out, t, x - off, y, ghost);
				text(m, out, t, x + off, y, ghost);
			}
		}
		if (glitch > 0f) {
			float split = 1f + 2f * glitch;
			text(m, out, t, x - split, y, argb(alpha * 0.6f, 0x5CE1FF));
			text(m, out, t, x + split, y, argb(alpha * 0.6f, 0xFF5BB8));
		}
		if (outline > 0.02f) {
			int near = argb(alpha * 0.34f * outline, OUTLINE_COLOR), far = argb(alpha * 0.16f * outline, OUTLINE_COLOR);
			for (float[] o : RING) {
				text(m, out, t, x + o[0] * 0.55f, y + o[1] * 0.55f, near);
				text(m, out, t, x + o[0] * 1.1f, y + o[1] * 1.1f, far);
			}
		}
		m.popPose();
		text(m, out, t, x, y, argb(alpha * (1f - 0.55f * blur), color));
	}

	private static int argb(float alpha, int rgb) {
		int a = (int) (clamp01(alpha) * 255f);
		return a < 26 ? 0 : a << 24 | (rgb & 0xFFFFFF);
	}

	private static Component styled(String word, boolean bold) {
		Style style = Style.EMPTY.withBold(bold);
		String f = opt.font;
		if (!f.isEmpty()) {
			// the bundled TTF families have their own bold cut
			String id = bold && (f.endsWith("exo2") || f.endsWith("montserrat")) ? f + "_bold" : f;
			Identifier font = Identifier.tryParse(id);
			if (font != null) style = Style.EMPTY.withFont(new FontDescription.Resource(font)).withBold(bold && !id.endsWith("_bold"));
		}
		return Component.literal(word).setStyle(style);
	}

	private static float stretch() {
		return opt.wide ? 1.3f : 1f;
	}

	private static float worldScale() {
		return opt.size * SCALE_PER_SIZE * (opt.wide ? 0.75f : 1f);
	}

	private static float clamp01(float v) {
		return v < 0f ? 0f : v > 1f ? 1f : v;
	}

	private static float easeOutCubic(float t) {
		float u = 1f - t;
		return 1f - u * u * u;
	}

	private static float easeOutBack(float t, float c) {
		float u = t - 1f;
		return 1f + (c + 1f) * u * u * u + c * u * u;
	}

	private static float[][] ring(int count) {
		float[][] r = new float[count][];
		for (int i = 0; i < count; i++) {
			double a = i * 2 * Math.PI / count;
			r[i] = new float[]{(float) Math.cos(a), (float) Math.sin(a)};
		}
		return r;
	}

	private static float[][] glowOffsets() {
		float[][] o = new float[16][];
		for (int i = 0; i < 8; i++) {
			double a = i * Math.PI / 4.0;
			o[i] = new float[]{(float) Math.cos(a) * 0.6f, (float) Math.sin(a) * 0.6f};
			o[i + 8] = new float[]{(float) Math.cos(a) * 1.3f, (float) Math.sin(a) * 1.3f};
		}
		return o;
	}
}
