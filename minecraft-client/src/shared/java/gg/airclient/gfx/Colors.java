package gg.airclient.gfx;

public final class Colors {
	public static final int BG = 0xFF090B10;
	public static final int BG2 = 0xFF11151D;
	public static final int CARD = 0xFF171C26;
	public static final int CARD_HOVER = 0xFF1E2532;
	public static final int ACCENT = 0xFF65CFFF;
	public static final int ACCENT2 = 0xFF8A9FFF;
	public static final int TEXT = 0xFFFFFFFF;
	public static final int MUTED = 0xFF929AAA;
	public static final int LINE = 0xFF232A38;
	public static final int DANGER = 0xFFFF5C7A;
	public static final int OK = 0xFF5CE6A1;

	private Colors() {
	}

	/** Parses #AARRGGBB or #RRGGBB. */
	public static int parse(String s, int fallback) {
		if (s == null) return fallback;
		String h = s.startsWith("#") ? s.substring(1) : s;
		try {
			if (h.length() == 6) return 0xFF000000 | (int) Long.parseLong(h, 16);
			if (h.length() == 8) return (int) Long.parseLong(h, 16);
		} catch (NumberFormatException ignored) {
			// fall through
		}
		return fallback;
	}

	public static String format(int argb) {
		return String.format("#%08X", argb);
	}

	public static int alpha(int argb, float mul) {
		int a = Math.round(((argb >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, mul)));
		return (a << 24) | (argb & 0xFFFFFF);
	}

	public static int withAlpha(int argb, int a) {
		return (Math.max(0, Math.min(255, a)) << 24) | (argb & 0xFFFFFF);
	}

	public static int lerp(int a, int b, float t) {
		t = Math.max(0f, Math.min(1f, t));
		int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
		int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
		return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8)
				| Math.round(ab + (bb - ab) * t);
	}

	public static int hsv(float h, float s, float v) {
		return 0xFF000000 | java.awt.Color.HSBtoRGB(h, s, v);
	}

	/** Rainbow color that shifts with time and an offset (for chroma text). */
	public static int chroma(float offset) {
		float h = ((System.currentTimeMillis() % 4000L) / 4000f + offset) % 1f;
		return hsv(h, 0.55f, 1f);
	}
}
