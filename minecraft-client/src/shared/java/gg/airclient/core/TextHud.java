package gg.airclient.core;

import gg.airclient.gfx.Draw;

import java.util.ArrayList;
import java.util.List;

/** A HUD element made of one or more text lines; the common case. */
public abstract class TextHud extends HudModule {
	protected final List<String> lines = new ArrayList<>();
	/** per-line color override, 0 = default text color */
	protected final List<Integer> lineColors = new ArrayList<>();

	/** Fill {@link #lines} for this frame. */
	protected abstract void lines();

	/** Text shown in the editor when the element is empty in the current context. */
	protected String placeholder() {
		return def.name;
	}

	protected final void line(String s) {
		lines.add(s);
		lineColors.add(0);
	}

	protected final void line(String s, int argb) {
		lines.add(s);
		lineColors.add(argb);
	}

	private void collect() {
		lines.clear();
		lineColors.clear();
		if (mc.player != null) lines();
	}

	@Override
	protected boolean hasContent() {
		collect();
		return !lines.isEmpty();
	}

	@Override
	protected void measure(Draw d, int[] size) {
		if (lines.isEmpty()) line(placeholder());
		int w = 0;
		for (String s : lines) w = Math.max(w, labelWidth(d, s));
		size[0] = w;
		size[1] = lines.size() * 10 - 2;
	}

	@Override
	protected void draw(Draw d, int w, int h) {
		for (int i = 0; i < lines.size(); i++) {
			int c = lineColors.get(i);
			if (c == 0) label(d, lines.get(i), 0, i * 10);
			else label(d, lines.get(i), 0, i * 10, c);
		}
	}
}
