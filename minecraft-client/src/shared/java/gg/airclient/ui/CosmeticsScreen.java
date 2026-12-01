package gg.airclient.ui;

import gg.airclient.AirClient;
import gg.airclient.compat.AirScreen;
import gg.airclient.compat.Compat;
import gg.airclient.core.Module;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.gfx.Ui;
import gg.airclient.modules.Cosmetics;
import gg.airclient.modules.Emotes;
import gg.airclient.track.Combat;
import gg.airclient.track.Frames;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/**
 * In-game cosmetic editor. The panel sits on the left; the camera switches to third person so
 * every change shows on your own player right away: auras, capes, wings, emotes and kill effects.
 */
public final class CosmeticsScreen extends AirScreen {
	private interface Drag {
		void at(double x, double y);
	}

	private record Region(int x, int y, int w, int h, Runnable click, Drag drag) {
	}

	private static final int ROW = 26;
	/** the tab is remembered between uses */
	private static int tab;
	private final Minecraft mc = Minecraft.getInstance();
	private final List<Region> regions = new ArrayList<>();
	private final CameraType before;
	private Drag activeDrag;
	private boolean turned;
	private float scroll, appear;
	private int scrollMax;

	public CosmeticsScreen() {
		super("Cosmetics");
		before = mc.options.getCameraType();
		camera();
	}

	private String slot() {
		return Cosmetics.SLOTS[tab][0];
	}

	/** Capes and wings are looked at from behind, everything else from the front. */
	private void camera() {
		boolean back = slot().equals("cape") || slot().equals("wings");
		mc.options.setCameraType(back != turned ? CameraType.THIRD_PERSON_BACK : CameraType.THIRD_PERSON_FRONT);
	}

	public void selectTab(int index) {
		tab = Math.floorMod(index, Cosmetics.SLOTS.length);
		scroll = 0;
		turned = false;
		camera();
	}

	@Override
	protected boolean dimWorld() {
		return false;
	}

	private void region(int x, int y, int w, int h, Runnable click) {
		regions.add(new Region(x, y, w, h, click, null));
	}

	private static boolean in(int mx, int my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	private boolean button(Draw d, int mx, int my, int x, int y, int w, String label, boolean primary, Runnable click) {
		boolean hover = in(mx, my, x, y, w, 16);
		Ui.round(d, x, y, w, 16, 4, primary ? (hover ? Colors.ACCENT : Colors.alpha(Colors.ACCENT, 0.85f)) : hover ? Colors.CARD_HOVER : Colors.CARD);
		d.centered(label, x + w / 2, y + 4, primary ? Colors.BG : Colors.TEXT, false);
		region(x, y, w, 16, click);
		return hover;
	}

	/** Plays the kill effect of the active profile on the player, as a real kill would. */
	public void testKill() {
		Module kill = AirClient.modules().get("kill-effects");
		if (mc.player == null || !(kill instanceof Combat.Listener l)) return;
		if (!kill.enabled()) AirClient.config().setEnabled(kill, true);
		l.onKill(mc.player, mc.player.position().add(0, 1.0, 0));
	}

	@Override
	protected void draw(Draw d, int mx, int my, float delta) {
		regions.clear();
		appear = Ui.approach(appear, 1f, 14f, Frames.dt);
		// narrow enough that the player in the middle of the screen stays in view
		int pw = Math.max(168, Math.min(236, Math.round(d.width() * 0.4f))), ph = d.height() - 16;
		int px = 8 - Math.round((1f - appear) * 12), py = 8;
		String slot = slot();
		List<Cosmetics.Entry> entries = Cosmetics.in(slot);
		Cosmetics.Entry worn = Cosmetics.equippedEntry(slot);

		Ui.round(d, px - 1, py - 1, pw + 2, ph + 2, 6, Colors.LINE);
		Ui.round(d, px, py, pw, ph, 5, Colors.alpha(Colors.BG, 0.95f));
		d.text("§lCOSMETICS", px + 10, py + 9, Colors.TEXT, false);
		String count = entries.size() + " items";
		d.text(count, px + pw - 10 - d.textWidth(count), py + 9, Colors.MUTED, false);

		// tabs
		int tw = (pw - 12) / Cosmetics.SLOTS.length;
		for (int i = 0; i < Cosmetics.SLOTS.length; i++) {
			int x = px + 6 + i * tw;
			boolean sel = i == tab, hover = in(mx, my, x, py + 24, tw - 2, 14);
			Ui.round(d, x, py + 24, tw - 2, 14, 4, sel ? Colors.alpha(Colors.ACCENT, 0.2f) : hover ? Colors.CARD_HOVER : Colors.CARD);
			if (sel) Ui.round(d, x + 4, py + 36, tw - 10, 2, 1, Colors.ACCENT);
			d.centered(Cosmetics.SLOTS[i][1], x + (tw - 2) / 2, py + 27, sel || hover ? Colors.TEXT : Colors.MUTED, false);
			final int index = i;
			region(x, py + 24, tw - 2, 14, () -> selectTab(index));
		}

		// what the bottom of the panel offers for this tab
		boolean colors = slot.equals("particles") && worn != null;
		int footer = colors ? 62 : slot.equals("kill") || slot.equals("emote") ? 26 : 0;
		int ly = py + 44, lh = ph - 44 - footer - 6;

		d.scissor(px, ly, px + pw, ly + lh);
		for (int i = 0; i < entries.size(); i++) {
			Cosmetics.Entry e = entries.get(i);
			int x = px + 6, y = ly + i * ROW - Math.round(scroll), w = pw - 12, h = ROW - 3;
			if (y + h < ly || y > ly + lh) continue;
			boolean on = worn != null && worn.id().equals(e.id());
			boolean inList = my >= ly && my < ly + lh;
			boolean hover = inList && in(mx, my, x, y, w, h);
			Ui.round(d, x, y, w, h, 4, on ? Colors.alpha(Colors.ACCENT, 0.16f) : hover ? Colors.CARD_HOVER : Colors.CARD);
			if (on) Ui.roundOutline(d, x, y, w, h, 4, Colors.alpha(Colors.ACCENT, 0.8f));
			// swatch in the colours the cosmetic uses
			Ui.round(d, x + 4, y + 4, 15, 15, 3, Cosmetics.color(e, true));
			d.gradient(x + 5, y + 5, x + 18, y + 12, Cosmetics.color(e, false), Cosmetics.color(e, false));
			d.text(e.name(), x + 24, y + 3, Colors.TEXT, false);
			d.push();
			d.translate(x + 24, y + 13);
			d.scale(0.72f, 0.72f);
			d.text(Ui.trim(d, e.description(), Math.round((w - 62) / 0.72f)), 0, 0, Colors.MUTED, false);
			d.pop();
			if (on) {
				Ui.round(d, x + w - 37, y + 3, 19, 9, 4, Colors.ACCENT);
				d.push();
				d.translate(x + w - 33, y + 5);
				d.scale(0.7f, 0.7f);
				d.text("ON", 0, 0, Colors.BG, false);
				d.pop();
			}
			boolean fav = Cosmetics.favorite(e);
			d.text(fav ? "★" : "☆", x + w - 13, y + 3, fav ? 0xFFFFD166 : Colors.MUTED, false);
			if (!inList) continue;
			region(x, y, w, h, () -> {
				boolean now = Cosmetics.toggle(e);
				if (!now) {
					if (e.slot().equals("emote")) Emotes.stop();
					return;
				}
				// show what was just put on
				if (e.slot().equals("emote")) Emotes.play(e.id().substring(6), 4f, 1f);
				if (e.slot().equals("kill")) testKill();
			});
			region(x + w - 17, y, 17, 14, () -> Cosmetics.toggleFavorite(e));
		}
		d.endScissor();
		scrollMax = Math.max(0, entries.size() * ROW - lh);
		scroll = Math.max(0, Math.min(scrollMax, scroll));
		if (scrollMax > 0) {
			int bar = Math.max(12, lh * lh / (entries.size() * ROW));
			Ui.round(d, px + pw - 4, ly + Math.round((lh - bar) * scroll / scrollMax), 2, bar, 1, Colors.LINE);
		}

		int fy = py + ph - footer - 2;
		if (colors) {
			d.fill(px + 8, fy - 2, px + pw - 8, fy - 1, Colors.LINE);
			d.text("Colors of " + worn.name(), px + 8, fy + 3, Colors.TEXT, false);
			button(d, mx, my, px + pw - 44, fy, 36, "Reset", false, () -> Cosmetics.resetColors(worn));
			hue(d, px + 8, fy + 20, pw - 16, "Primary", worn, false);
			hue(d, px + 8, fy + 40, pw - 16, "Secondary", worn, true);
		} else if (slot.equals("kill")) {
			int half = (pw - 22) / 2;
			button(d, mx, my, px + 8, fy + 4, half, "Test effect", true, this::testKill);
			button(d, mx, my, px + 14 + half, fy + 4, half, "Customize...", false, () -> {
				Module kill = AirClient.modules().get("kill-effects");
				Compat.setScreen(new ModuleMenuScreen(kill));
			});
		} else if (slot.equals("emote")) {
			int half = (pw - 22) / 2;
			button(d, mx, my, px + 8, fy + 4, half, worn == null ? "Play wave" : "Play " + worn.name(), true, () -> Emotes.play(Emotes.equipped(), 4f, 1f));
			button(d, mx, my, px + 14 + half, fy + 4, half, "Stop", false, Emotes::stop);
		}

		// view controls, away from the panel
		int vx = d.width() - 92, vy = d.height() - 26;
		button(d, mx, my, vx, vy, 84, "Turn around", false, () -> {
			turned = !turned;
			camera();
		});
		d.text("Esc: close", vx + 84 - d.textWidth("Esc: close"), vy - 12, Colors.MUTED, true);
	}

	/** A hue strip: click or drag to choose the colour; the swatch on the left shows the current one. */
	private void hue(Draw d, int x, int y, int w, String label, Cosmetics.Entry e, boolean second) {
		d.text(label, x, y + 3, Colors.MUTED, false);
		int sx = x + 56;
		Ui.round(d, sx, y, 14, 14, 3, Cosmetics.color(e, second));
		int bx = sx + 20, bw = w - 76 - 18, steps = 36;
		for (int i = 0; i < steps; i++) {
			d.fill(bx + i * bw / steps, y + 2, bx + (i + 1) * bw / steps, y + 12, Colors.hsv(i / (float) steps, 0.62f, 1f));
		}
		regions.add(new Region(bx, y, bw, 14, null, (px, py) -> {
			float t = (float) Math.max(0, Math.min(0.999, (px - bx) / bw));
			Cosmetics.setColor(e, second, Colors.hsv(t, 0.62f, 1f));
		}));
		// white as a fixed extra choice
		Ui.round(d, bx + bw + 4, y, 14, 14, 3, 0xFFFFFFFF);
		region(bx + bw + 4, y, 14, 14, () -> {
			Cosmetics.setColor(e, second, 0xFFFFFFFF);
			Cosmetics.saveIfChanged();
		});
	}

	@Override
	protected boolean mouseDown(double x, double y, int button) {
		if (button != 0) return false;
		for (int k = regions.size() - 1; k >= 0; k--) {
			Region r = regions.get(k);
			if (!in((int) x, (int) y, r.x, r.y, r.w, r.h)) continue;
			if (r.drag != null) {
				activeDrag = r.drag;
				r.drag.at(x, y);
			} else r.click.run();
			return true;
		}
		return true;
	}

	@Override
	protected boolean mouseDrag(double x, double y, int button, double dx, double dy) {
		if (activeDrag != null) activeDrag.at(x, y);
		return true;
	}

	@Override
	protected boolean mouseUp(double x, double y, int button) {
		activeDrag = null;
		Cosmetics.saveIfChanged();
		return true;
	}

	@Override
	protected boolean scroll(double x, double y, double amount) {
		scroll -= (float) amount * 20f;
		return true;
	}

	@Override
	protected boolean key(int key, int modifiers) {
		if (key == 263 || key == 262) { // left / right: previous / next tab
			selectTab(tab + (key == 262 ? 1 : -1));
			return true;
		}
		return false;
	}

	@Override
	public void removed() {
		Cosmetics.saveIfChanged();
		mc.options.setCameraType(before);
		super.removed();
	}
}
