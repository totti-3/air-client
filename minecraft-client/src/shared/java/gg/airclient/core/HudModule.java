package gg.airclient.core;

import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.gfx.Ui;

/**
 * A draggable HUD element. Subclasses report their content size and draw their
 * content at (0,0); position, scale, opacity, rotation, background, border,
 * corner radius and padding are handled here for every element alike.
 */
public abstract class HudModule extends Module {
	/** position as a fraction of the free screen space (0 = left/top, 1 = right/bottom) */
	public float x;
	public float y;
	public float scale = 1f;
	public float opacity = 1f;
	public float rotation;

	/** last drawn bounds in GUI pixels, used by the HUD editor for hit testing */
	public int bx;
	public int by;
	public int bw;
	public int bh;

	/** Size of the content in GUI pixels at scale 1 (without padding). Width 0 = nothing to show. */
	protected abstract void measure(Draw d, int[] size);

	protected abstract void draw(Draw d, int w, int h);

	/** Content shown in the HUD editor when the element has nothing to display right now. */
	protected boolean hasContent() {
		return true;
	}

	/** True when the element paints its own backgrounds (e.g. one per key). */
	protected boolean ownBackground() {
		return false;
	}

	protected int textColor() {
		return bool("chroma") ? Colors.chroma(0f) : color("textColor");
	}

	protected String styled(String s) {
		return switch (str("textStyle")) {
			case "bold" -> "§l" + s;
			case "italic" -> "§o" + s;
			default -> s;
		};
	}

	protected void label(Draw d, String s, int x, int y) {
		d.text(styled(s), x, y, Colors.alpha(textColor(), opacity), bool("shadow"));
	}

	protected void label(Draw d, String s, int x, int y, int argb) {
		d.text(styled(s), x, y, Colors.alpha(argb, opacity), bool("shadow"));
	}

	protected int labelWidth(Draw d, String s) {
		return d.textWidth(styled(s));
	}

	private final int[] size = new int[2];

	public final void render(Draw d, boolean editing) {
		size[0] = 0;
		size[1] = 0;
		boolean content = hasContent();
		if (!content && !editing) {
			bw = 0;
			bh = 0;
			return;
		}
		measure(d, size);
		if (size[0] <= 0 || size[1] <= 0) {
			bw = 0;
			bh = 0;
			return;
		}
		int pad = i("padding");
		int w = size[0] + pad * 2;
		int h = size[1] + pad * 2;
		float sw = w * scale;
		float sh = h * scale;
		float px = x * Math.max(0, d.width() - sw);
		float py = y * Math.max(0, d.height() - sh);
		bx = Math.round(px);
		by = Math.round(py);
		bw = Math.round(sw);
		bh = Math.round(sh);

		d.push();
		d.translate(px, py);
		if (rotation != 0f) {
			d.translate(sw / 2f, sh / 2f);
			d.rotate((float) Math.toRadians(rotation));
			d.translate(-sw / 2f, -sh / 2f);
		}
		d.scale(scale, scale);
		int r = i("radius");
		if (!ownBackground() && bool("background")) {
			if (gg.airclient.modules.Shade.glassHud()) gg.airclient.modules.Shade.glassCard(d, 0, 0, w, h, r, color("bgColor"), opacity);
			else Ui.round(d, 0, 0, w, h, r, Colors.alpha(color("bgColor"), opacity));
		}
		if (!ownBackground() && bool("border")) Ui.roundOutline(d, 0, 0, w, h, r, Colors.alpha(color("borderColor"), opacity));
		d.translate(pad, pad);
		draw(d, size[0], size[1]);
		d.pop();
	}

	/** Draws the element centered in a box, for previews in the module menu. Does not touch its bounds. */
	public final void renderPreview(Draw d, int cx, int cy, int maxW, int maxH) {
		size[0] = 0;
		size[1] = 0;
		hasContent();
		measure(d, size);
		if (size[0] <= 0 || size[1] <= 0) return;
		int pad = i("padding");
		int w = size[0] + pad * 2, h = size[1] + pad * 2;
		float s = Math.min(1.5f, Math.min(maxW / (float) w, maxH / (float) h));
		d.push();
		d.translate(cx - w * s / 2f, cy - h * s / 2f);
		d.scale(s, s);
		int r = i("radius");
		if (!ownBackground() && bool("background")) {
			if (gg.airclient.modules.Shade.glassHud()) gg.airclient.modules.Shade.glassCard(d, 0, 0, w, h, r, color("bgColor"), 1f);
			else Ui.round(d, 0, 0, w, h, r, color("bgColor"));
		}
		if (!ownBackground() && bool("border")) Ui.roundOutline(d, 0, 0, w, h, r, color("borderColor"));
		d.translate(pad, pad);
		float keep = opacity;
		opacity = 1f;
		draw(d, size[0], size[1]);
		opacity = keep;
		d.pop();
	}

	/** Moves the element so its top-left corner sits at the given GUI pixel. */
	public final void moveTo(float px, float py, int screenW, int screenH) {
		float fw = Math.max(1, screenW - bw);
		float fh = Math.max(1, screenH - bh);
		x = Math.max(0f, Math.min(1f, px / fw));
		y = Math.max(0f, Math.min(1f, py / fh));
	}
}
