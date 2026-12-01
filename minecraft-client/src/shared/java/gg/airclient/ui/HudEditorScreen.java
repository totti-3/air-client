package gg.airclient.ui;

import gg.airclient.AirClient;
import gg.airclient.compat.AirScreen;
import gg.airclient.compat.Compat;
import gg.airclient.core.Config;
import gg.airclient.core.HudModule;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.gfx.Ui;

import java.util.List;
import java.util.Locale;

/**
 * Air HUD editor: drag elements, resize with the corner handle or the mouse
 * wheel, snap to a grid and to other elements, and tune opacity and rotation.
 */
public final class HudEditorScreen extends AirScreen {
	private final Config config = AirClient.config();
	private HudModule selected;
	private HudModule dragging;
	private boolean resizing;
	private int sliderDrag = -1;
	private double grabX, grabY;
	private int guideX = -1, guideY = -1;
	private int w, h;

	public HudEditorScreen() {
		super("Air HUD Editor");
	}

	@Override
	protected boolean dimWorld() {
		return false;
	}

	private List<HudModule> elements() {
		return AirClient.modules().hud();
	}

	private static boolean in(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	@Override
	protected void draw(Draw d, int mx, int my, float delta) {
		w = d.width();
		h = d.height();
		d.fill(0, 0, w, h, 0x50090B10);
		if (config.snap()) {
			int g = config.grid() * 4;
			for (int x = g; x < w; x += g) d.fill(x, 0, x + 1, h, 0x0CFFFFFF);
			for (int y = g; y < h; y += g) d.fill(0, y, w, y + 1, 0x0CFFFFFF);
		}
		d.fill(w / 2, 0, w / 2 + 1, h, 0x1865CFFF);
		d.fill(0, h / 2, w, h / 2 + 1, 0x1865CFFF);
		if (guideX >= 0) d.fill(guideX, 0, guideX + 1, h, Colors.ACCENT);
		if (guideY >= 0) d.fill(0, guideY, w, guideY + 1, Colors.ACCENT);

		AirClient.modules().renderHud(d, true);
		for (HudModule m : elements()) {
			if (!m.enabled() || m.bw <= 0) continue;
			boolean sel = m == selected, hover = in(mx, my, m.bx, m.by, m.bw, m.bh);
			d.outline(m.bx - 1, m.by - 1, m.bw + 2, m.bh + 2, sel ? Colors.ACCENT : hover ? Colors.alpha(Colors.ACCENT, 0.6f) : 0x40FFFFFF);
			if (sel) {
				d.fill(m.bx + m.bw - 2, m.by + m.bh - 2, m.bx + m.bw + 3, m.by + m.bh + 3, Colors.ACCENT);
				String tag = m.def.name + String.format(Locale.ROOT, "  %.0f%%", m.scale * 100);
				int ty = m.by - 11 < 22 ? m.by + m.bh + 3 : m.by - 11;
				d.fill(m.bx - 1, ty - 1, m.bx + d.textWidth(tag) + 3, ty + 9, 0xE0090B10);
				d.text(tag, m.bx + 1, ty, Colors.ACCENT, false);
			}
		}

		// toolbar
		int tw = 300, tx = (w - tw) / 2, ty = 4;
		Ui.round(d, tx, ty, tw, 18, 6, 0xF0111520);
		Ui.roundOutline(d, tx, ty, tw, 18, 6, Colors.LINE);
		d.text("§lHUD EDITOR", tx + 8, ty + 5, Colors.ACCENT, false);
		d.text(Ui.trim(d, config.activeName(), 60), tx + 84, ty + 5, Colors.MUTED, false);
		button(d, mx, my, tx + 150, ty + 2, 46, "Snap " + (config.snap() ? "on" : "off"), config.snap());
		button(d, mx, my, tx + 200, ty + 2, 46, "Modules", false);
		button(d, mx, my, tx + 250, ty + 2, 46, "Done", true);

		if (selected != null && selected.enabled()) {
			int px = (w - 250) / 2, py = h - 44;
			Ui.round(d, px, py, 250, 38, 6, 0xF0111520);
			Ui.roundOutline(d, px, py, 250, 38, 6, Colors.LINE);
			slider(d, px + 8, py + 5, "Scale", (selected.scale - 0.5f) / 2.5f, String.format(Locale.ROOT, "%.2fx", selected.scale));
			slider(d, px + 8, py + 15, "Opacity", (selected.opacity - 0.1f) / 0.9f, Math.round(selected.opacity * 100) + "%");
			slider(d, px + 8, py + 25, "Rotation", (selected.rotation + 180f) / 360f, Math.round(selected.rotation) + "°");
		} else {
			d.centered("Drag to move · scroll or corner handle to resize · right-click for settings", w / 2, h - 14, Colors.MUTED, true);
		}
	}

	private void button(Draw d, int mx, int my, int x, int y, int bw, String label, boolean accent) {
		boolean hover = in(mx, my, x, y, bw, 14);
		Ui.round(d, x, y, bw, 14, 4, accent ? Colors.alpha(Colors.ACCENT, hover ? 1f : 0.85f) : hover ? Colors.CARD_HOVER : Colors.CARD);
		d.push();
		d.translate(x + bw / 2f, y + 4);
		d.scale(0.8f, 0.8f);
		d.centered(label, 0, 0, accent ? Colors.BG : Colors.TEXT, false);
		d.pop();
	}

	private static final int SL_X = 58, SL_W = 140;

	private void slider(Draw d, int x, int y, String label, float frac, String value) {
		d.push();
		d.translate(x, y + 1);
		d.scale(0.8f, 0.8f);
		d.text(label, 0, 0, Colors.MUTED, false);
		d.pop();
		frac = Math.max(0f, Math.min(1f, frac));
		Ui.round(d, x + SL_X, y + 3, SL_W, 2, 1, 0xFF2A3242);
		Ui.round(d, x + SL_X, y + 3, Math.max(2, Math.round(SL_W * frac)), 2, 1, Colors.ACCENT);
		Ui.round(d, x + SL_X + Math.round((SL_W - 4) * frac), y + 1, 4, 6, 2, Colors.TEXT);
		d.push();
		d.translate(x + SL_X + SL_W + 6, y + 1);
		d.scale(0.8f, 0.8f);
		d.text(value, 0, 0, Colors.TEXT, false);
		d.pop();
	}

	private void applySlider(double mx) {
		if (selected == null) return;
		int px = (w - 250) / 2 + 8 + SL_X;
		float f = (float) Math.max(0, Math.min(1, (mx - px) / SL_W));
		switch (sliderDrag) {
			case 0 -> {
				float keepX = selected.bx, keepY = selected.by;
				selected.scale = Math.round((0.5f + f * 2.5f) * 20f) / 20f;
				rescale(selected, keepX, keepY);
			}
			case 1 -> selected.opacity = Math.round((0.1f + f * 0.9f) * 20f) / 20f;
			default -> {
				float r = -180f + f * 360f;
				selected.rotation = Math.abs(r) < 6f ? 0f : Math.round(r / 5f) * 5f;
			}
		}
	}

	/** Keeps the top-left corner in place when the scale changes. */
	private void rescale(HudModule m, float keepX, float keepY) {
		float base = m.bw <= 0 ? 0 : m.bw;
		// bounds are refreshed on the next frame; estimate the new size now
		float oldW = base, oldH = m.bh;
		float ratio = m.scale / Math.max(0.01f, lastScale(m));
		m.bw = Math.round(oldW * ratio);
		m.bh = Math.round(oldH * ratio);
		m.moveTo(keepX, keepY, w, h);
		scales.put(m, m.scale);
	}

	private final java.util.Map<HudModule, Float> scales = new java.util.HashMap<>();

	private float lastScale(HudModule m) {
		return scales.getOrDefault(m, m.scale);
	}

	@Override
	protected boolean mouseDown(double mx, double my, int button) {
		int tw = 300, tx = (w - tw) / 2;
		if (button == 0 && in(mx, my, tx + 150, 6, 46, 14)) {
			config.setSnap(!config.snap());
			return true;
		}
		if (button == 0 && in(mx, my, tx + 200, 6, 46, 14)) {
			Compat.setScreen(new ModuleMenuScreen());
			return true;
		}
		if (button == 0 && in(mx, my, tx + 250, 6, 46, 14)) {
			onClose();
			return true;
		}
		if (button == 0 && selected != null && in(mx, my, (w - 250) / 2, h - 44, 250, 38)) {
			sliderDrag = Math.max(0, Math.min(2, (int) ((my - (h - 39)) / 10)));
			scales.put(selected, selected.scale);
			applySlider(mx);
			return true;
		}
		if (button == 0 && selected != null && in(mx, my, selected.bx + selected.bw - 4, selected.by + selected.bh - 4, 9, 9)) {
			resizing = true;
			dragging = selected;
			scales.put(selected, selected.scale);
			return true;
		}
		List<HudModule> list = elements();
		for (int k = list.size() - 1; k >= 0; k--) {
			HudModule m = list.get(k);
			if (!m.enabled() || m.bw <= 0 || !in(mx, my, m.bx, m.by, m.bw, m.bh)) continue;
			selected = m;
			if (button == 1) {
				Compat.setScreen(new ModuleMenuScreen(m));
				return true;
			}
			dragging = m;
			resizing = false;
			grabX = mx - m.bx;
			grabY = my - m.by;
			return true;
		}
		selected = null;
		return true;
	}

	private int snapAxis(int pos, int size, int screen, boolean horizontal, HudModule self) {
		int best = pos, bestDist = 5;
		int guide = -1;
		// candidate lines: screen edges and centre, then edges and centres of other elements
		java.util.List<Integer> lines = new java.util.ArrayList<>(List.of(0, screen / 2, screen));
		for (HudModule o : elements()) {
			if (o == self || !o.enabled() || o.bw <= 0) continue;
			int a = horizontal ? o.bx : o.by, s = horizontal ? o.bw : o.bh;
			lines.add(a);
			lines.add(a + s / 2);
			lines.add(a + s);
		}
		for (int line : lines) {
			int[] anchors = {0, size / 2, size};
			for (int anchor : anchors) {
				int dist = Math.abs(pos + anchor - line);
				if (dist < bestDist) {
					bestDist = dist;
					best = line - anchor;
					guide = line;
				}
			}
		}
		if (horizontal) guideX = guide;
		else guideY = guide;
		if (guide < 0 && config.snap()) {
			int g = config.grid();
			best = Math.round(pos / (float) g) * g;
		}
		return best;
	}

	@Override
	protected boolean mouseDrag(double mx, double my, int button, double dx, double dy) {
		if (sliderDrag >= 0) {
			applySlider(mx);
			return true;
		}
		if (dragging == null) return true;
		HudModule m = dragging;
		if (resizing) {
			float baseW = m.bw / Math.max(0.01f, m.scale);
			float want = (float) Math.max(0.5, Math.min(3.0, (mx - m.bx) / Math.max(1f, baseW)));
			float keepX = m.bx, keepY = m.by;
			scales.put(m, m.scale);
			m.scale = Math.round(want * 20f) / 20f;
			rescale(m, keepX, keepY);
			return true;
		}
		int nx = (int) Math.round(mx - grabX), ny = (int) Math.round(my - grabY);
		guideX = -1;
		guideY = -1;
		if (config.snap()) {
			nx = snapAxis(nx, m.bw, w, true, m);
			ny = snapAxis(ny, m.bh, h, false, m);
		}
		nx = Math.max(0, Math.min(w - m.bw, nx));
		ny = Math.max(0, Math.min(h - m.bh, ny));
		m.bx = nx;
		m.by = ny;
		m.moveTo(nx, ny, w, h);
		return true;
	}

	@Override
	protected boolean mouseUp(double mx, double my, int button) {
		if (dragging != null) config.saveHud(dragging);
		if (sliderDrag >= 0 && selected != null) config.saveHud(selected);
		dragging = null;
		resizing = false;
		sliderDrag = -1;
		guideX = -1;
		guideY = -1;
		return true;
	}

	@Override
	protected boolean scroll(double mx, double my, double amount) {
		for (HudModule m : elements()) {
			if (!m.enabled() || m.bw <= 0 || !in(mx, my, m.bx, m.by, m.bw, m.bh)) continue;
			float keepX = m.bx, keepY = m.by;
			scales.put(m, m.scale);
			m.scale = Math.max(0.5f, Math.min(3f, Math.round((m.scale + (amount > 0 ? 0.05f : -0.05f)) * 20f) / 20f));
			rescale(m, keepX, keepY);
			config.saveHud(m);
			selected = m;
			return true;
		}
		return true;
	}

	@Override
	public void removed() {
		config.flush();
		super.removed();
	}
}
