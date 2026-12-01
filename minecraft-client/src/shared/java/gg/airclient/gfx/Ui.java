package gg.airclient.gfx;

/** Small drawing helpers built on {@link Draw}. */
public final class Ui {
	private Ui() {
	}

	/** The GUI scale as a whole number: rounded shapes are drawn in real pixels for smooth corners. */
	private static int scale() {
		try {
			return Math.max(1, Math.min(2, (int) Math.round(net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale())));
		} catch (RuntimeException e) {
			return 1;
		}
	}

	/** Inset of corner row i (0 = outermost) on a quarter circle of radius r, in whole pixels. */
	private static int inset(int r, int i) {
		double dy = r - i - 0.5;
		return (int) Math.round(r - Math.sqrt(Math.max(0, (double) r * r - dy * dy)));
	}

	/**
	 * Filled rectangle with rounded corners (radius in GUI pixels). The corners are drawn in real
	 * pixels so they look round, and rows with the same inset are merged into one fill, so a
	 * rounded rectangle costs about a dozen fills instead of one per pixel row.
	 */
	public static void round(Draw d, int x, int y, int w, int h, int r, int argb) {
		if (w <= 0 || h <= 0 || (argb >>> 24) == 0) return;
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
		if (r == 0) {
			d.fill(x, y, x + w, y + h, argb);
			return;
		}
		int g = scale();
		if (g == 1) {
			roundPx(d, x, y, w, h, r, argb);
			return;
		}
		d.push();
		d.scale(1f / g, 1f / g);
		roundPx(d, x * g, y * g, w * g, h * g, r * g, argb);
		d.pop();
	}

	private static void roundPx(Draw d, int x, int y, int w, int h, int r, int argb) {
		d.fill(x, y + r, x + w, y + h - r, argb);
		int i = 0;
		while (i < r) {
			// rows whose inset differs by at most one real pixel share a fill (half a GUI pixel: invisible)
			int first = inset(r, i), in = first, j = i + 1;
			while (j < r && first - inset(r, j) <= 1) {
				in = inset(r, j);
				j++;
			}
			in = (first + in + 1) / 2;
			d.fill(x + in, y + i, x + w - in, y + j, argb);
			d.fill(x + in, y + h - j, x + w - in, y + h - i, argb);
			i = j;
		}
	}

	/** A rounded box with a one pixel border: the border colour behind, the fill one pixel inside. */
	public static void box(Draw d, int x, int y, int w, int h, int r, int fill, int border) {
		int g = scale();
		if (g == 1 || w < 4 || h < 4) {
			round(d, x, y, w, h, r, border);
			round(d, x + 1, y + 1, w - 2, h - 2, Math.max(0, r - 1), fill);
			return;
		}
		d.push();
		d.scale(1f / g, 1f / g);
		int rr = Math.max(0, Math.min(r, Math.min(w, h) / 2)) * g;
		roundPx(d, x * g, y * g, w * g, h * g, rr, border);
		roundPx(d, x * g + 1, y * g + 1, w * g - 2, h * g - 2, Math.max(0, rr - 1), fill);
		d.pop();
	}

	/** A one GUI pixel outline with rounded corners: straight edges in one fill each, corners merged. */
	public static void roundOutline(Draw d, int x, int y, int w, int h, int r, int argb) {
		if (w <= 0 || h <= 0 || (argb >>> 24) == 0) return;
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
		if (r == 0) {
			d.outline(x, y, w, h, argb);
			return;
		}
		int g = scale();
		d.push();
		d.scale(1f / g, 1f / g);
		outlinePx(d, x * g, y * g, w * g, h * g, r * g, Math.max(1, g * 2 / 3), argb);
		d.pop();
	}

	private static void outlinePx(Draw d, int x, int y, int w, int h, int r, int t, int argb) {
		// straight parts
		d.fill(x + r, y, x + w - r, y + t, argb);
		d.fill(x + r, y + h - t, x + w - r, y + h, argb);
		d.fill(x, y + r, x + t, y + h - r, argb);
		d.fill(x + w - t, y + r, x + w, y + h - r, argb);
		// corners: per run of rows, the band between the outer and the inner arc
		int ri = Math.max(0, r - t);
		int i = 0;
		while (i < r) {
			int o = inset(r, i);
			int in = i < t ? r : Math.min(r, t + (ri > 0 ? inset(ri, i - t) : 0) + 1);
			int j = i + 1;
			while (j < r) {
				int o2 = inset(r, j), in2 = j < t ? r : Math.min(r, t + (ri > 0 ? inset(ri, j - t) : 0) + 1);
				if (o2 != o || in2 != in) break;
				j++;
			}
			if (in > o) {
				d.fill(x + o, y + i, x + in, y + j, argb);
				d.fill(x + w - in, y + i, x + w - o, y + j, argb);
				d.fill(x + o, y + h - j, x + in, y + h - i, argb);
				d.fill(x + w - in, y + h - j, x + w - o, y + h - i, argb);
			}
			i = j;
		}
	}

	/** Soft glow behind a rectangle: a few expanding translucent layers. */
	public static void glow(Draw d, int x, int y, int w, int h, int r, int argb, int spread) {
		// three soft layers spread over the distance, however wide the glow
		int layers = Math.min(3, spread);
		for (int k = layers; k >= 1; k--) {
			int i = Math.max(1, Math.round(spread * k / (float) layers));
			float a = 0.2f * (1f - (k - 1) / (float) layers) * (spread / (float) layers > 1.5f ? 0.8f : 1f);
			round(d, x - i, y - i, w + i * 2, h + i * 2, r + i, Colors.alpha(argb, a));
		}
	}

	public static void hbar(Draw d, int x, int y, int w, int h, float fraction, int bg, int fg) {
		round(d, x, y, w, h, Math.min(2, h / 2), bg);
		int fw = Math.round(w * Math.max(0f, Math.min(1f, fraction)));
		if (fw > 0) round(d, x, y, fw, h, Math.min(2, h / 2), fg);
	}

	/** Toggle switch, `t` is the animated position 0..1. */
	public static void toggle(Draw d, int x, int y, float t) {
		round(d, x, y, 22, 12, 6, Colors.lerp(0xFF232B3A, Colors.lerp(Colors.ACCENT2, Colors.ACCENT, t), t));
		int kx = x + 2 + Math.round(10 * t);
		round(d, kx, y + 2, 8, 8, 4, Colors.lerp(0xFFB4BCCB, 0xFFFFFFFF, t));
	}

	public static String trim(Draw d, String s, int maxWidth) {
		if (d.textWidth(s) <= maxWidth) return s;
		String dots = "...";
		int end = s.length();
		while (end > 0 && d.textWidth(s.substring(0, end) + dots) > maxWidth) end--;
		return s.substring(0, end) + dots;
	}

	public static float approach(float cur, float target, float speed, float dt) {
		float k = 1f - (float) Math.exp(-speed * dt);
		return cur + (target - cur) * k;
	}
}
