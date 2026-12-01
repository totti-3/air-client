package gg.airclient.ui;

import gg.airclient.compat.AirScreen;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.gfx.Ui;
import gg.airclient.modules.Emotes;

/**
 * Emote wheel: opens with the emote key, shows eight emotes around a circle, and plays the one the
 * mouse points at when you click or let go of the key. Scrolling (or Q / E) turns the page, number
 * keys 1-8 pick directly.
 */
public final class EmoteWheelScreen extends AirScreen {
	private static final int PER_PAGE = 8;
	/** the page is remembered between uses */
	private static int page;
	private final float seconds;
	private final float speed;
	private final Runnable onPlay;
	private final int holdKey;
	private int hovered = -1;
	private float appear;
	private long openedAt = System.currentTimeMillis();

	public EmoteWheelScreen(float seconds, float speed, int holdKey, Runnable onPlay) {
		super("Emotes");
		this.seconds = seconds;
		this.speed = speed;
		this.holdKey = holdKey;
		this.onPlay = onPlay;
	}

	public static int pages() {
		return (Emotes.LIST.length + PER_PAGE - 1) / PER_PAGE;
	}

	/** Number of emotes on the current page. */
	private static int count() {
		return Math.min(PER_PAGE, Emotes.LIST.length - page * PER_PAGE);
	}

	public void turn(int by) {
		page = Math.floorMod(page + by, pages());
		hovered = -1;
	}

	@Override
	protected boolean dimWorld() {
		return false;
	}

	private void play(int index) {
		if (index < 0 || index >= count()) return;
		onClose();
		Emotes.play(Emotes.LIST[page * PER_PAGE + index][0], seconds, speed);
		onPlay.run();
	}

	@Override
	protected void draw(Draw d, int mx, int my, float delta) {
		appear = Ui.approach(appear, 1f, 16f, 0.016f);
		int cx = d.width() / 2, cy = d.height() / 2;
		int n = count();
		d.fill(0, 0, d.width(), d.height(), Colors.alpha(0xFF090B10, 0.45f * appear));
		float dx = mx - cx, dy = my - cy;
		double dist = Math.sqrt(dx * dx + dy * dy);
		hovered = -1;
		if (dist > 22) {
			double a = Math.atan2(dy, dx) + Math.PI / 2; // 0 = up
			if (a < 0) a += Math.PI * 2;
			hovered = (int) Math.round(a / (Math.PI * 2) * n) % n;
		}
		// small windows: keep the ring and the hints inside the screen
		int radius = Math.round(Math.min(84, d.height() / 2 - 46) * (0.85f + 0.15f * appear));
		for (int i = 0; i < n; i++) {
			double a = i * Math.PI * 2 / n - Math.PI / 2;
			int x = cx + (int) Math.round(Math.cos(a) * radius * 1.25), y = cy + (int) Math.round(Math.sin(a) * radius);
			String label = Emotes.LIST[page * PER_PAGE + i][1];
			int w = d.textWidth(label) + 26, h = 18;
			boolean sel = i == hovered;
			Ui.round(d, x - w / 2 - 1, y - h / 2 - 1, w + 2, h + 2, 6, sel ? Colors.ACCENT : Colors.LINE);
			Ui.round(d, x - w / 2, y - h / 2, w, h, 5, sel ? 0xFF16324A : Colors.BG2);
			d.text(String.valueOf(i + 1), x - w / 2 + 6, y - 4, sel ? Colors.ACCENT : Colors.MUTED, false);
			d.text(label, x - w / 2 + 17, y - 4, Colors.TEXT, false);
		}
		// pointer from the centre towards the selection
		Ui.round(d, cx - 16, cy - 16, 32, 32, 16, Colors.BG2);
		Ui.roundOutline(d, cx - 16, cy - 16, 32, 32, 16, hovered >= 0 ? Colors.ACCENT : Colors.LINE);
		d.centered((page + 1) + "/" + pages(), cx, cy - 4, hovered >= 0 ? Colors.ACCENT : Colors.MUTED, false);
		String hint = "Scroll or Q / E: more emotes  -  click, 1-" + n + " or release the key to play";
		int hw = d.textWidth(hint) + 16;
		Ui.round(d, cx - hw / 2, cy - radius - 36, hw, 16, 6, Colors.alpha(Colors.BG2, 0.9f));
		d.centered(hint, cx, cy - radius - 32, Colors.TEXT, false);

		// releasing the emote key plays the hovered emote (after a short hold, so a tap keeps the wheel open)
		if (holdKey > 0 && System.currentTimeMillis() - openedAt > 260 && !gg.airclient.compat.Compat.keyDown(holdKey) && hovered >= 0) play(hovered);
	}

	@Override
	protected boolean mouseDown(double x, double y, int button) {
		if (button == 0 && hovered >= 0) play(hovered);
		else if (button != 0) onClose();
		return true;
	}

	@Override
	protected boolean scroll(double x, double y, double amount) {
		if (amount != 0) turn(amount > 0 ? -1 : 1);
		return true;
	}

	@Override
	protected boolean key(int key, int modifiers) {
		if (key >= 49 && key < 49 + count()) {
			play(key - 49);
			return true;
		}
		if (key == 81 || key == 263) { // Q, left arrow
			turn(-1);
			return true;
		}
		if (key == 69 || key == 262) { // E, right arrow
			turn(1);
			return true;
		}
		return false;
	}
}
