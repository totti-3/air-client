package gg.airclient.ui;

import gg.airclient.AirClient;
import gg.airclient.compat.AirScreen;
import gg.airclient.compat.Compat;
import gg.airclient.core.Catalog;
import gg.airclient.core.Config;
import gg.airclient.core.HudModule;
import gg.airclient.core.Module;
import gg.airclient.fx.Fx;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.gfx.Ui;
import gg.airclient.modules.Game;
import gg.airclient.track.Frames;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The in-game module menu (default key: Right Shift). Immediate-mode UI: every
 * frame lays out the widgets and records their click regions.
 */
public final class ModuleMenuScreen extends AirScreen {
	private interface Drag {
		void at(double x, double y);
	}

	private record Region(int x, int y, int w, int h, Runnable click, Drag drag) {
	}

	private final List<Region> regions = new ArrayList<>();
	private final Config config = AirClient.config();
	private final Map<String, Float> toggleAnim = new HashMap<>();
	private Drag activeDrag;

	private String category = "all";
	private String search = "";
	private boolean searchFocus = true;
	private Module open;
	private String textFocus;
	private String colorOpen;
	private boolean bindingKey;
	private boolean bindingMenuKey;
	private boolean profilesOpen;
	/** Profile editing in the dropdown: NEW, a profile id being renamed, or null. */
	private String profileEdit, profileText = "", profileDelete;
	private static final String NEW = "<new>";
	private float gridScroll, settingsScroll;
	private int gridMax, settingsMax;
	private float appear;

	public ModuleMenuScreen() {
		super("Air Client");
		gg.airclient.modules.Personal.menuSound("open");
	}

	public ModuleMenuScreen(Module preselect) {
		this();
		open = preselect;
	}

	private void region(int x, int y, int w, int h, Runnable click) {
		regions.add(new Region(x, y, w, h, click, null));
	}

	private void dragRegion(int x, int y, int w, int h, Drag drag) {
		regions.add(new Region(x, y, w, h, null, drag));
	}

	private static boolean in(int mx, int my, int x, int y, int w, int h) {
		return mx >= x && my >= y && mx < x + w && my < y + h;
	}

	private float anim(String key, boolean on) {
		float cur = toggleAnim.getOrDefault(key, on ? 1f : 0f);
		cur = Ui.approach(cur, on ? 1f : 0f, 18f, Frames.dt);
		toggleAnim.put(key, cur);
		return cur;
	}

	private List<Module> visibleModules() {
		List<Module> out = new ArrayList<>();
		String q = search.toLowerCase(Locale.ROOT).trim();
		if (category.equals("recent") && q.isEmpty()) {
			for (String id : config.recent()) {
				Module m = AirClient.modules().get(id);
				if (m != null) out.add(m);
			}
			return out;
		}
		for (Module m : AirClient.modules().all()) {
			if (!q.isEmpty()) {
				if (!m.def.name.toLowerCase(Locale.ROOT).contains(q) && !m.def.description.toLowerCase(Locale.ROOT).contains(q)) continue;
			} else if (category.equals("favorites")) {
				if (!config.favorites().contains(m.id())) continue;
			} else if (category.equals("enabled")) {
				if (!m.enabled()) continue;
			} else if (!category.equals("all") && !m.def.category.equals(category)) continue;
			out.add(m);
		}
		return out;
	}

	@Override
	protected void draw(Draw d0, int mx, int my, float delta) {
		Draw d = gg.airclient.gfx.UiFont.wrap(d0);
		regions.clear();
		appear = Ui.approach(appear, 1f, 11f, Frames.dt);
		float time = (System.currentTimeMillis() % 3_600_000L) / 1000f;
		int pw = Math.min(600, d.width() - 20), ph = Math.min(350, d.height() - 20);
		int px = (d.width() - pw) / 2, py = (d.height() - ph) / 2 + Math.round((1f - appear) * 10);
		int side = 120;
		backdrop(d, time);

		// the panel: soft glow, glassy dark body, an animated gradient rim
		int rim = Colors.lerp(Colors.ACCENT, Colors.ACCENT2, 0.5f + 0.5f * (float) Math.sin(time * 1.3));
		Ui.glow(d, px, py, pw, ph, 10, Colors.alpha(rim, 0.38f * appear), 6);
		Ui.box(d, px, py, pw, ph, 10, Colors.alpha(0xFF0A0D14, 0.97f), Colors.alpha(rim, 0.5f));
		d.gradient(px + 10, py + 1, px + pw - 10, py + 70, Colors.alpha(rim, 0.07f), 0x00000000);
		Ui.round(d, px, py, side, ph, 10, Colors.alpha(0xFF0D111A, 0.98f));
		d.fill(px + side - 10, py, px + side, py + ph, Colors.alpha(0xFF0D111A, 0.98f));
		d.gradient(px + side, py + 8, px + side + 1, py + ph / 2, 0x00000000, Colors.alpha(rim, 0.5f));
		d.gradient(px + side, py + ph / 2, px + side + 1, py + ph - 8, Colors.alpha(rim, 0.5f), 0x00000000);
		sweep(d, px, py, pw, time, rim);

		// brand
		Ui.round(d, px + 12, py + 15, 12, 2, 1, Colors.ACCENT);
		Ui.round(d, px + 15, py + 19, 11, 2, 1, Colors.lerp(Colors.ACCENT, Colors.ACCENT2, 0.5f));
		Ui.round(d, px + 12, py + 23, 8, 2, 1, Colors.ACCENT2);
		d.text("\u00a7lAIR", px + 31, py + 12, Colors.TEXT, false);
		d.text("\u00a7lCLIENT", px + 31 + d.textWidth("\u00a7lAIR "), py + 12, rim, false);
		d.push();
		d.translate(px + 31, py + 23);
		d.scale(0.62f, 0.62f);
		d.text("PLAY FREELY.", 0, 0, Colors.MUTED, false);
		d.pop();
		// the menu key: click, then press the new key
		int kbx = px + side - 22, kby = py + 12;
		boolean hk = in(mx, my, kbx, kby, 14, 14);
		Ui.round(d, kbx, kby, 14, 14, 4, bindingMenuKey ? Colors.alpha(rim, 0.35f) : hk ? 0xFF1C2433 : 0xFF151B27);
		// a small keyboard: frame, two rows of keys and a space bar
		int kc = bindingMenuKey || hk ? rim : Colors.MUTED;
		d.outline(kbx + 2, kby + 3, 10, 8, kc);
		for (int r = 0; r < 2; r++) for (int k = 0; k < 3; k++) d.fill(kbx + 4 + k * 2, kby + 5 + r * 2, kbx + 5 + k * 2, kby + 6 + r * 2, kc);
		d.fill(kbx + 5, kby + 9, kbx + 9, kby + 10, kc);
		region(kbx, kby, 14, 14, () -> bindingMenuKey = !bindingMenuKey);
		final boolean menuKeyHover = hk && !bindingMenuKey;

		// categories with icons and a sliding highlight
		String[][] fixed = {{"all", "All Modules", "\u25C8"}, {"enabled", "Enabled", "\u2714"}, {"favorites", "Favorites", "\u2605"}, {"recent", "Recent", "\u21BA"}};
		List<String[]> cats = new ArrayList<>(List.of(fixed));
		for (Catalog.Category c : AirClient.modules().catalog().categories) cats.add(new String[]{c.id, c.name, icon(c.id)});
		int listTop = py + 40, bottomH = 44;
		int rowH = Math.max(9, Math.min(17, (ph - 40 - bottomH - 10) / cats.size()));
		int cy = listTop, selTarget = -1;
		int[] rowY = new int[cats.size()];
		for (int k = 0; k < cats.size(); k++) {
			if (k == fixed.length) cy += 6;
			rowY[k] = cy;
			if (category.equals(cats.get(k)[0]) && open == null && search.isEmpty()) selTarget = cy;
			cy += rowH;
		}
		if (selTarget >= 0) {
			selY = selY < 0 ? selTarget : Ui.approach(selY, selTarget, 22f, Frames.dt);
			int sy = Math.round(selY), rh = rowH - 1;
			Ui.round(d, px + 6, sy, side - 12, rh, 5, Colors.alpha(rim, 0.16f));
			Ui.round(d, px + 6, sy + 2, 2, rh - 4, 1, rim);
			Ui.glow(d, px + 6, sy + 2, 2, rh - 4, 1, rim, 3);
		}
		d.fill(px + 14, rowY[fixed.length] - 4, px + side - 14, rowY[fixed.length] - 3, Colors.LINE);
		float catScale = rowH < 13 ? 0.8f : 1f;
		for (int k = 0; k < cats.size(); k++) {
			String id = cats.get(k)[0];
			boolean sel = category.equals(id) && open == null && search.isEmpty();
			int y0 = rowY[k], rh = rowH - 1;
			boolean hover = in(mx, my, px + 6, y0, side - 12, rh);
			if (hover && !sel) Ui.round(d, px + 6, y0, side - 12, rh, 5, Colors.alpha(0xFFFFFFFF, 0.04f));
			int col = sel ? Colors.TEXT : hover ? 0xFFDDE3EE : Colors.MUTED;
			d.push();
			d.translate(px + 14, y0 + (rh - 8 * catScale) / 2f);
			d.scale(catScale, catScale);
			d.text(cats.get(k)[2], 0, 0, sel ? rim : col, false);
			d.text(cats.get(k)[1], 13, 0, col, false);
			int n = count(id);
			if (n > 0 && rowH >= 12) {
				String ns = String.valueOf(n);
				d.push();
				d.translate((side - 30) / catScale - d.textWidth(ns) * 0.7f, 1.5f);
				d.scale(0.7f, 0.7f);
				d.text(ns, 0, 0, sel ? rim : 0xFF5E6676, false);
				d.pop();
			}
			d.pop();
			region(px + 6, y0, side - 12, rh, () -> {
				category = id;
				open = null;
				search = "";
				gridScroll = 0;
			});
		}

		// bottom: cosmetics + HUD editor side by side, profile below
		int by = py + ph - bottomH + 2, half = (side - 20) / 2;
		boolean hc = in(mx, my, px + 8, by, half, 16);
		Ui.round(d, px + 8, by, half, 16, 5, hc ? 0xFF1C2433 : 0xFF151B27);
		Ui.roundOutline(d, px + 8, by, half, 16, 5, Colors.alpha(rim, hc ? 0.9f : 0.35f));
		d.centered("Cosmetics", px + 8 + half / 2, by + 4, Colors.TEXT, false);
		region(px + 8, by, half, 16, () -> Compat.setScreen(new CosmeticsScreen()));
		int hx = px + 12 + half;
		boolean hh = in(mx, my, hx, by, half, 16);
		if (hh) Ui.glow(d, hx, by, half, 16, 5, rim, 3);
		Ui.round(d, hx, by, half, 16, 5, Colors.lerp(Colors.ACCENT2, Colors.ACCENT, hh ? 1f : 0.6f));
		d.centered("\u00a7lEdit HUD", hx + half / 2, by + 4, 0xFF071018, false);
		region(hx, by, half, 16, () -> Compat.setScreen(new HudEditorScreen()));
		by += 20;
		boolean hp = in(mx, my, px + 8, by, side - 16, 16);
		Ui.round(d, px + 8, by, side - 16, 16, 5, hp || profilesOpen ? 0xFF1C2433 : 0xFF151B27);
		Ui.round(d, px + 13, by + 5, 6, 6, 3, rim);
		d.text(Ui.trim(d, config.activeName(), side - 44), px + 23, by + 4, Colors.TEXT, false);
		d.text(profilesOpen ? "\u25B4" : "\u25BE", px + side - 18, by + 4, Colors.MUTED, false);
		final int profY = by;
		region(px + 8, by, side - 16, 16, () -> profilesOpen = !profilesOpen);

		// content
		int cx0 = px + side + 1, cw = pw - side - 1;
		if (open == null) drawGrid(d, mx, my, cx0, py, cw, ph);
		else drawSettings(d, mx, my, cx0, py, cw, ph);

		if (profilesOpen) drawProfiles(d, mx, my, px + 8, profY, side);
		if (menuKeyHover) {
			String tip = "Menu key: " + Game.keyName(config.menuKey()) + "  (click to change)";
			int tw = d.textWidth(tip) + 10;
			Ui.round(d, mx + 8, my + 10, tw, 14, 4, 0xF00B0F18);
			Ui.roundOutline(d, mx + 8, my + 10, tw, 14, 4, Colors.LINE);
			d.text(tip, mx + 13, my + 13, Colors.TEXT, false);
		}
		if (bindingMenuKey) menuKeyPopup(d, px, py, pw, ph);
	}

	/** Shown while waiting for the new menu key. */
	private void menuKeyPopup(Draw d, int px, int py, int pw, int ph) {
		int w = 230, h = 64, x = px + (pw - w) / 2, y = py + (ph - h) / 2;
		region(0, 0, d.width(), d.height(), () -> bindingMenuKey = false);
		region(x, y, w, h, () -> {
		});
		Ui.glow(d, x, y, w, h, 8, Colors.ACCENT, 5);
		Ui.box(d, x, y, w, h, 8, 0xF50B0F18, Colors.alpha(Colors.ACCENT, 0.8f));
		d.centered("\u00a7lPress the new menu key", x + w / 2, y + 12, Colors.TEXT, false);
		d.centered("Now: " + Game.keyName(config.menuKey()), x + w / 2, y + 28, Colors.ACCENT, false);
		d.push();
		d.translate(x + w / 2f, y + 46);
		d.scale(0.75f, 0.75f);
		d.centered("Esc cancels \u00b7 the key is saved in this profile", 0, 0, Colors.MUTED, false);
		d.pop();
	}

	private float selY = -1;

	private static int badgeColor(String category) {
		return switch (category) {
			case "pvp" -> 0xFFFF6B7A;
			case "visuals" -> 0xFFB48CFF;
			case "hud" -> 0xFF65CFFF;
			case "performance" -> 0xFF5CE6A1;
			case "cosmetics" -> 0xFFFFC46B;
			default -> 0xFF8A9FFF;
		};
	}

	private static String icon(String category) {
		return switch (category) {
			case "pvp" -> "\u2694";
			case "visuals" -> "\u2726";
			case "hud" -> "\u25A4";
			case "performance" -> "\u26A1";
			case "cosmetics" -> "\u2756";
			default -> "\u25C6";
		};
	}

	private final Map<String, Integer> counts = new HashMap<>();
	private long countsAt;

	/** Enabled modules per category for the little numbers in the sidebar (refreshed twice a second). */
	private int count(String id) {
		long now = System.currentTimeMillis();
		if (now - countsAt > 500) {
			countsAt = now;
			counts.clear();
			for (Module m : AirClient.modules().all()) {
				if (!m.enabled()) continue;
				counts.merge(m.def.category, 1, Integer::sum);
				counts.merge("enabled", 1, Integer::sum);
				counts.merge("all", 1, Integer::sum);
			}
			counts.put("favorites", config.favorites().size());
		}
		return counts.getOrDefault(id, 0);
	}

	/** Darkens the world behind the menu and lets two soft colour bands drift across it. */
	private void backdrop(Draw d, float time) {
		int w = d.width(), h = d.height();
		d.gradient(0, 0, w, h, Colors.alpha(0xFF04060C, 0.55f * appear), Colors.alpha(0xFF04060C, 0.8f * appear));
		for (int k = 0; k < 2; k++) {
			float t = time * (0.09f + k * 0.05f) + k * 2.4f;
			int col = k == 0 ? Colors.ACCENT : Colors.ACCENT2;
			int cy = Math.round(h * (0.5f + 0.35f * (float) Math.sin(t))), band = Math.round(h * 0.35f);
			int a = Colors.alpha(col, 0.07f * appear);
			d.gradient(0, cy - band, w, cy, 0x00000000, a);
			d.gradient(0, cy, w, cy + band, a, 0x00000000);
		}
	}

	/** A bright streak gliding along the top edge of the panel. */
	private static void sweep(Draw d, int px, int py, int pw, float time, int col) {
		float span = pw + 160;
		float x = px - 80 + (time * 110f) % span;
		for (int i = 0; i < 16; i++) {
			float f = i / 15f, a = (float) Math.sin(f * Math.PI);
			int x1 = Math.round(x + i * 5), x2 = x1 + 5;
			x1 = Math.max(px + 10, x1);
			x2 = Math.min(px + pw - 10, x2);
			if (x2 > x1) d.fill(x1, py, x2, py + 1, Colors.alpha(Colors.lerp(col, 0xFFFFFFFF, 0.6f), 0.85f * a));
		}
	}

	/** The profile list above the profile button: switch, rename, duplicate, delete, and make new ones. */
	private void drawProfiles(Draw d, int mx, int my, int lx, int anchorY, int side) {
		tooltip = null;
		List<String> ids = new java.util.ArrayList<>(config.profileIds());
		ids.sort(java.util.Comparator.comparing(id -> config.profileName(id).toLowerCase(java.util.Locale.ROOT)));
		int lw = side + 64, rowH = 16;
		int lh = (ids.size() + 1) * rowH + 6 + (profileEdit != null ? 12 : 0);
		int ly = anchorY - lh - 3;
		Ui.round(d, lx, ly, lw, lh, 5, Colors.CARD);
		Ui.roundOutline(d, lx, ly, lw, lh, 5, Colors.LINE);
		// a full-panel region below the list closes it on any outside click
		region(0, 0, d.width(), d.height(), () -> {
			profilesOpen = false;
			profileEdit = null;
			profileDelete = null;
		});
		region(lx, ly, lw, lh, () -> {
		});
		boolean caret = (System.currentTimeMillis() / 500) % 2 == 0;
		int iy = ly + 3;
		for (String id : ids) {
			boolean act = id.equals(config.activeId());
			boolean hover = in(mx, my, lx + 2, iy, lw - 4, rowH);
			if (id.equals(profileEdit)) {
				input(d, lx + 4, iy, lw - 8, caret);
				iy += rowH;
				continue;
			}
			boolean deleting = id.equals(profileDelete);
			if (hover || deleting) Ui.round(d, lx + 2, iy, lw - 4, rowH, 3, deleting ? Colors.alpha(0xFFE5484D, 0.25f) : Colors.CARD_HOVER);
			String label = deleting ? "Delete? Click again" : config.profileName(id);
			d.text(Ui.trim(d, label, lw - 56), lx + 8, iy + 4, deleting ? 0xFFFF8A8A : act ? Colors.ACCENT : Colors.TEXT, false);
			final int rowY = iy;
			region(lx + 2, iy, lw - 50, rowH, () -> {
				profileDelete = null;
				config.switchProfile(id);
				profilesOpen = false;
			});
			if (hover || deleting) {
				// rename, duplicate, delete
				int bx = lx + lw - 48;
				String[] icons = {"✎", "❐", "✕"};
				String[] tips = {"Rename", "Duplicate", "Delete"};
				for (int k = 0; k < 3; k++) {
					int ix = bx + k * 15;
					boolean h = in(mx, my, ix, rowY + 1, 14, 14);
					if (h) Ui.round(d, ix, rowY + 1, 14, 14, 3, k == 2 ? Colors.alpha(0xFFE5484D, 0.5f) : Colors.alpha(Colors.ACCENT, 0.35f));
					d.text(icons[k], ix + 3, rowY + 4, h ? Colors.TEXT : Colors.MUTED, false);
					if (h) tooltip = tips[k];
					final int which = k;
					region(ix, rowY + 1, 14, 14, () -> profileAction(which, id));
				}
			}
			iy += rowH;
		}
		// the last row makes a new profile from the current settings
		if (NEW.equals(profileEdit)) {
			input(d, lx + 4, iy, lw - 8, caret);
		} else {
			boolean hover = in(mx, my, lx + 2, iy, lw - 4, rowH);
			if (hover) Ui.round(d, lx + 2, iy, lw - 4, rowH, 3, Colors.CARD_HOVER);
			d.text("+ New profile", lx + 8, iy + 4, Colors.ACCENT, false);
			region(lx + 2, iy, lw - 4, rowH, () -> {
				profileDelete = null;
				profileEdit = NEW;
				profileText = "";
				searchFocus = false;
			});
		}
		if (tooltip != null) {
			int tw = d.textWidth(tooltip) + 8;
			Ui.round(d, mx + 8, my - 14, tw, 12, 3, Colors.BG);
			d.text(tooltip, mx + 12, my - 12, Colors.TEXT, false);
		}
		if (profileEdit != null) {
			d.push();
			d.translate(lx + 8, ly + lh - 11);
			d.scale(0.7f, 0.7f);
			d.text(NEW.equals(profileEdit) ? "Enter: create from current  Esc: cancel" : "Enter: rename  Esc: cancel", 0, 0, Colors.MUTED, false);
			d.pop();
		}
	}

	private String tooltip;

	private void input(Draw d, int x, int y, int w, boolean caret) {
		Ui.round(d, x, y + 1, w, 14, 3, Colors.BG);
		Ui.roundOutline(d, x, y + 1, w, 14, 3, Colors.alpha(Colors.ACCENT, 0.8f));
		if (profileText.isEmpty() && !caret) d.text("Profile name", x + 4, y + 4, Colors.MUTED, false);
		d.text(Ui.trim(d, profileText, w - 12) + (caret ? "_" : ""), x + 4, y + 4, Colors.TEXT, false);
		region(x, y + 1, w, 14, () -> {
		});
	}

	private void profileAction(int which, String id) {
		switch (which) {
			case 0 -> {
				profileDelete = null;
				profileEdit = id;
				profileText = config.profileName(id);
				searchFocus = false;
			}
			case 1 -> {
				profileDelete = null;
				config.createProfile(config.profileName(id) + " copy", id);
			}
			default -> {
				if (config.profileIds().size() <= 1) return;
				if (id.equals(profileDelete)) {
					config.deleteProfile(id);
					profileDelete = null;
				} else profileDelete = id;
			}
		}
	}

	/** Self-test: shows the profile list, optionally with the name field and some typed text. */
	public void debugProfiles(String edit, String text) {
		profilesOpen = true;
		profileEdit = edit == null ? null : edit.equals("new") ? NEW : edit;
		profileText = text;
	}

	/** Self-test: presses Enter in the name field. */
	/** Self-test: starts waiting for a new menu key, as a click on the key button does. */
	public void debugBindMenuKey() {
		bindingMenuKey = true;
	}

	/** Self-test: a key press in the menu. */
	public boolean debugKey(int key) {
		return key(key, 0);
	}

	public void debugConfirm() {
		confirmProfileEdit();
	}

	/** Enter in the profile name field. */
	private void confirmProfileEdit() {
		if (profileText.trim().isEmpty()) return;
		if (NEW.equals(profileEdit)) config.createProfile(profileText, null);
		else config.renameProfile(profileEdit, profileText);
		profileEdit = null;
		profileText = "";
	}

	private void drawGrid(Draw d, int mx, int my, int x, int y, int w, int h) {
		// search bar
		int sx = x + 12, sy = y + 12, sw = w - 24;
		if (searchFocus) Ui.glow(d, sx, sy, sw, 18, 6, Colors.ACCENT, 3);
		Ui.round(d, sx, sy, sw, 18, 6, 0xFF131925);
		Ui.roundOutline(d, sx, sy, sw, 18, 6, searchFocus ? Colors.alpha(Colors.ACCENT, 0.8f) : 0xFF222B3B);
		d.text("\u2315", sx + 7, sy + 5, searchFocus ? Colors.ACCENT : Colors.MUTED, false);
		boolean caret = searchFocus && (System.currentTimeMillis() / 500) % 2 == 0;
		if (search.isEmpty()) d.text("Search " + AirClient.modules().all().size() + " modules...", sx + 19, sy + 5, 0xFF5E6676, false);
		d.text(search + (caret ? "_" : ""), sx + 19, sy + 5, Colors.TEXT, false);
		region(sx, sy, sw, 18, () -> searchFocus = true);

		List<Module> list = visibleModules();
		int top = y + 38, viewH = h - 38 - 8;
		int cols = w >= 380 ? 3 : 2, gap = 6;
		int cardW = (w - 24 - gap * (cols - 1)) / cols, cardH = 60;
		int rows = (list.size() + cols - 1) / cols;
		gridMax = Math.max(0, rows * (cardH + gap) - gap - viewH);
		gridScroll = Math.max(0, Math.min(gridMax, gridScroll));
		if (list.isEmpty()) {
			d.centered(category.equals("favorites") ? "No favorites yet - click the star on a module." : "No modules found.", x + w / 2, top + 30, Colors.MUTED, false);
			return;
		}
		d.scissor(x, top, x + w, top + viewH);
		for (int k = 0; k < list.size(); k++) {
			Module m = list.get(k);
			int cxp = x + 12 + (k % cols) * (cardW + gap);
			int cyp = top + (k / cols) * (cardH + gap) - Math.round(gridScroll);
			if (cyp + cardH < top || cyp > top + viewH) continue;
			boolean visible = my >= top && my < top + viewH;
			boolean hover = visible && in(mx, my, cxp, cyp, cardW, cardH);
			float t = anim(m.id(), m.enabled());
			float lift = anim("h." + m.id(), hover);
			if (lift > 0.02f) Ui.glow(d, cxp, cyp, cardW, cardH, 8, Colors.alpha(Colors.ACCENT, lift), 4);
			Ui.box(d, cxp, cyp, cardW, cardH, 8, Colors.lerp(0xFF111620, 0xFF172030, Math.max(lift, t * 0.5f)), Colors.lerp(0xFF1D2534, Colors.ACCENT, Math.max(t * 0.75f, lift * 0.45f)));
			if (t > 0.02f) d.gradient(cxp + 8, cyp + 1, cxp + cardW - 8, cyp + cardH - 1, Colors.alpha(Colors.ACCENT, 0.10f * t), Colors.alpha(Colors.ACCENT2, 0.02f * t));
			// a round badge with the first letter, coloured per category
			int badge = badgeColor(m.def.category);
			Ui.round(d, cxp + 8, cyp + 7, 16, 16, 8, Colors.alpha(badge, 0.22f + 0.4f * t));
			String letter = m.def.name.substring(0, 1).toUpperCase(Locale.ROOT);
			d.text("\u00a7l" + letter, cxp + 16 - d.textWidth("\u00a7l" + letter) / 2, cyp + 11, t > 0.5f ? 0xFFFFFFFF : badge, false);
			if (t > 0.02f) Ui.roundOutline(d, cxp, cyp, cardW, cardH, 6, Colors.alpha(Colors.ACCENT, 0.55f * t));
			d.text("\u00a7l" + Ui.trim(d, m.def.name, cardW - 50), cxp + 30, cyp + 11, Colors.TEXT, false);
			boolean fav = config.favorites().contains(m.id());
			d.text(fav ? "\u2605" : "\u2606", cxp + cardW - 15, cyp + 8, fav ? 0xFFFFD166 : 0xFF4E5666, false);
			// two lines of description at reduced size
			d.push();
			d.translate(cxp + 9, cyp + 27);
			d.scale(0.7f, 0.7f);
			int maxW = Math.round((cardW - 16) / 0.7f);
			String desc = m.def.description;
			String l1 = desc, l2 = "";
			if (d.textWidth(desc) > maxW) {
				int cut = desc.length();
				while (cut > 0 && d.textWidth(desc.substring(0, cut)) > maxW) cut = desc.lastIndexOf(' ', cut - 1);
				if (cut <= 0) cut = Math.min(desc.length(), 20);
				l1 = desc.substring(0, cut);
				l2 = Ui.trim(d, desc.substring(cut).trim(), maxW);
			}
			d.text(l1, 0, 0, Colors.MUTED, false);
			d.text(l2, 0, 11, Colors.MUTED, false);
			d.pop();
			Ui.toggle(d, cxp + 8, cyp + cardH - 17, t);
			d.push();
			d.translate(cxp + cardW - 8, cyp + cardH - 14);
			d.scale(0.7f, 0.7f);
			String opt = m.key > 0 ? "[" + Game.keyName(m.key) + "]  Options" : "Options";
			d.text(opt, -d.textWidth(opt), 0, hover ? Colors.ACCENT : Colors.MUTED, false);
			d.pop();
			if (!visible) continue;
			region(cxp, cyp, cardW, cardH, () -> {
				open = m;
				settingsScroll = 0;
				colorOpen = null;
				textFocus = null;
				config.touchRecent(m.id());
			});
			region(cxp + 4, cyp + cardH - 21, 30, 20, () -> {
				{
				config.setEnabled(m, !m.enabled());
				gg.airclient.modules.Personal.menuSound(m.enabled() ? "on" : "off");
			}
				config.touchRecent(m.id());
			});
			region(cxp + cardW - 20, cyp + 2, 18, 18, () -> config.toggleFavorite(m.id()));
		}
		d.endScissor();
		if (gridMax > 0) {
			int trackH = viewH, thumb = Math.max(16, trackH * viewH / (viewH + gridMax));
			int ty = top + Math.round((trackH - thumb) * (gridScroll / gridMax));
			Ui.round(d, x + w - 6, ty, 2, thumb, 1, Colors.alpha(Colors.MUTED, 0.5f));
		}
	}

	private void drawSettings(Draw d, int mx, int my, int x, int y, int w, int h) {
		Module m = open;
		// header
		boolean hb = in(mx, my, x + 10, y + 10, 18, 18);
		Ui.round(d, x + 10, y + 10, 18, 18, 5, hb ? Colors.CARD_HOVER : Colors.CARD);
		d.centered("‹", x + 19, y + 15, Colors.TEXT, false);
		region(x + 10, y + 10, 18, 18, () -> open = null);
		d.text("§l" + m.def.name, x + 34, y + 11, Colors.TEXT, false);
		d.push();
		d.translate(x + 34, y + 22);
		d.scale(0.7f, 0.7f);
		d.text(Ui.trim(d, m.def.description, Math.round((w - 110) / 0.7f)), 0, 0, Colors.MUTED, false);
		d.pop();
		Ui.toggle(d, x + w - 34, y + 13, anim(m.id(), m.enabled()));
		region(x + w - 38, y + 9, 30, 20, () -> {
			config.setEnabled(m, !m.enabled());
			gg.airclient.modules.Personal.menuSound(m.enabled() ? "on" : "off");
		});

		// action row: keybind, reset, preview
		int ay = y + 36, ax = x + 12;
		String bind = bindingKey ? "Press a key... (Esc clears)" : (m.def.holdKey ? "Hold key: " : "Keybind: ") + Game.keyName(m.key);
		int bw = d.textWidth(bind) + 14;
		Ui.round(d, ax, ay, bw, 16, 4, bindingKey ? Colors.alpha(Colors.ACCENT, 0.25f) : in(mx, my, ax, ay, bw, 16) ? Colors.CARD_HOVER : Colors.CARD);
		d.text(bind, ax + 7, ay + 4, bindingKey ? Colors.ACCENT : Colors.TEXT, false);
		region(ax, ay, bw, 16, () -> bindingKey = !bindingKey);
		ax += bw + 5;
		int rw = d.textWidth("Reset") + 14;
		Ui.round(d, ax, ay, rw, 16, 4, in(mx, my, ax, ay, rw, 16) ? Colors.CARD_HOVER : Colors.CARD);
		d.text("Reset", ax + 7, ay + 4, Colors.DANGER, false);
		region(ax, ay, rw, 16, () -> config.reset(m));
		ax += rw + 5;
		boolean fx = m.def.byId.containsKey("shape") && m.def.byId.containsKey("color1");
		if (fx) {
			int vw = d.textWidth("Preview effect") + 14;
			Ui.round(d, ax, ay, vw, 16, 4, in(mx, my, ax, ay, vw, 16) ? Colors.ACCENT : Colors.alpha(Colors.ACCENT, 0.85f));
			d.text("Preview effect", ax + 7, ay + 4, Colors.BG, false);
			region(ax, ay, vw, 16, () -> previewEffect(m));
		}

		int top = y + 58, viewH = h - 58 - 8;
		int listW = w - 24;
		int previewW = 0;
		if (m instanceof HudModule hm) {
			// live preview of the element itself
			previewW = Math.min(150, w / 3);
			listW -= previewW + 8;
			int pvx = x + w - 12 - previewW;
			Ui.round(d, pvx, top, previewW, Math.min(viewH, 110), 6, Colors.BG2);
			Ui.roundOutline(d, pvx, top, previewW, Math.min(viewH, 110), 6, Colors.LINE);
			d.push();
			d.translate(pvx + 6, top + 5);
			d.scale(0.6f, 0.6f);
			d.text("LIVE PREVIEW", 0, 0, Colors.MUTED, false);
			d.pop();
			d.scissor(pvx + 1, top + 12, pvx + previewW - 1, top + Math.min(viewH, 110) - 1);
			hm.renderPreview(d, pvx + previewW / 2, top + 12 + (Math.min(viewH, 110) - 12) / 2, previewW - 12, Math.min(viewH, 110) - 22);
			d.endScissor();
		}

		List<Catalog.SettingDef> defs = m.def.settings;
		int total = 0;
		for (Catalog.SettingDef s : defs) total += rowHeight(s);
		settingsMax = Math.max(0, total - viewH);
		settingsScroll = Math.max(0, Math.min(settingsMax, settingsScroll));
		d.scissor(x, top, x + 12 + listW, top + viewH);
		int ry = top - Math.round(settingsScroll);
		boolean inView = my >= top && my < top + viewH;
		for (Catalog.SettingDef s : defs) {
			int rh = rowHeight(s);
			if (ry + rh >= top && ry <= top + viewH) drawSetting(d, mx, my, m, s, x + 12, ry, listW, inView);
			ry += rh;
		}
		d.endScissor();
		if (defs.isEmpty()) d.text("This module has no settings.", x + 12, top + 6, Colors.MUTED, false);
	}

	private static final int PIXEL_CELL = 6;
	private boolean paintValue;

	/** 15x15 grid: click or drag to draw the custom crosshair. */
	private void drawPixels(Draw d, Module m, Catalog.SettingDef s, int x, int y, boolean inView) {
		String[] rows = m.str(s.id).split("/");
		int n = 15, cell = PIXEL_CELL;
		d.fill(x - 1, y - 1, x + n * cell + 1, y + n * cell + 1, Colors.LINE);
		for (int r = 0; r < n; r++) {
			for (int c = 0; c < n; c++) {
				boolean on = r < rows.length && c < rows[r].length() && rows[r].charAt(c) == '1';
				boolean centre = r == 7 || c == 7;
				d.fill(x + c * cell, y + r * cell, x + (c + 1) * cell - 1, y + (r + 1) * cell - 1, on ? Colors.ACCENT : centre ? 0xFF1A2130 : Colors.BG2);
			}
		}
		d.text("Click or drag to draw", x + n * cell + 8, y + 2, Colors.MUTED, false);
		d.text("Shape must be: custom", x + n * cell + 8, y + 13, Colors.MUTED, false);
		int cx = x + n * cell + 8, cy = y + 28, cw = d.textWidth("Clear") + 12;
		Ui.round(d, cx, cy, cw, 14, 4, Colors.CARD_HOVER);
		d.text("Clear", cx + 6, cy + 3, Colors.DANGER, false);
		if (!inView) return;
		region(cx, cy, cw, 14, () -> config.set(m, s.id, String.join("/", java.util.Collections.nCopies(n, "0".repeat(n)))));
		final boolean[] first = {true};
		dragRegion(x, y, n * cell, n * cell, (px, py) -> {
			int c = (int) ((px - x) / cell), r = (int) ((py - y) / cell);
			if (c < 0 || r < 0 || c >= n || r >= n) return;
			char[][] g = new char[n][n];
			String[] cur = m.str(s.id).split("/");
			for (int a = 0; a < n; a++) for (int b = 0; b < n; b++) g[a][b] = a < cur.length && b < cur[a].length() && cur[a].charAt(b) == '1' ? '1' : '0';
			// the first cell decides whether this stroke paints or erases
			if (first[0]) {
				paintValue = g[r][c] != '1';
				first[0] = false;
			}
			char want = paintValue ? '1' : '0';
			if (g[r][c] == want) return;
			g[r][c] = want;
			StringBuilder sb = new StringBuilder();
			for (int a = 0; a < n; a++) sb.append(a > 0 ? "/" : "").append(g[a]);
			config.set(m, s.id, sb.toString());
		});
	}

	private int rowHeight(Catalog.SettingDef s) {
		if (s.type.equals("pixels")) return 20 + PIXEL_CELL * 15 + 6;
		return s.type.equals("color") && s.id.equals(colorOpen) ? 20 + 62 : 20;
	}

	private void drawSetting(Draw d, int mx, int my, Module m, Catalog.SettingDef s, int x, int y, int w, boolean inView) {
		boolean hover = inView && in(mx, my, x, y, w, 18);
		Ui.round(d, x, y, w, rowHeight(s) - 2, 4, hover ? Colors.CARD_HOVER : Colors.CARD);
		d.text(Ui.trim(d, s.name, nameWidth(d, m, s, w)), x + 7, y + 5, Colors.TEXT, false);
		int rx = x + w - 7;
		switch (s.type) {
			case "bool" -> {
				Ui.toggle(d, rx - 22, y + 3, anim(m.id() + "." + s.id, m.bool(s.id)));
				if (inView) region(x, y, w, 18, () -> config.set(m, s.id, !m.bool(s.id)));
			}
			case "number" -> {
				int sw = Math.min(110, w / 2 - 34), sx = rx - sw;
				double v = m.num(s.id);
				float frac = (float) ((v - s.min) / Math.max(1e-9, s.max - s.min));
				Ui.round(d, sx, y + 8, sw, 3, 1, 0xFF2A3242);
				Ui.round(d, sx, y + 8, Math.max(2, Math.round(sw * frac)), 3, 1, Colors.ACCENT);
				Ui.round(d, sx + Math.round((sw - 6) * frac), y + 5, 6, 9, 3, Colors.TEXT);
				String val = s.step >= 1 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, s.step >= 0.1 ? "%.1f" : "%.2f", v);
				d.text(val, sx - 6 - d.textWidth(val), y + 5, Colors.MUTED, false);
				if (inView) dragRegion(sx - 4, y, sw + 8, 18, (px, py) -> {
					double f = Math.max(0, Math.min(1, (px - sx) / sw));
					double raw = s.min + f * (s.max - s.min);
					double snapped = Math.round(raw / s.step) * s.step;
					config.set(m, s.id, Math.max(s.min, Math.min(s.max, snapped)));
				});
			}
			case "enum" -> {
				String v = m.str(s.id);
				int vw = d.textWidth(v) + 22;
				Ui.round(d, rx - vw, y + 2, vw, 14, 4, Colors.BG2);
				d.text("‹", rx - vw + 4, y + 5, Colors.MUTED, false);
				d.text("›", rx - 8, y + 5, Colors.MUTED, false);
				d.text(v, rx - vw + 11, y + 5, Colors.ACCENT, false);
				if (inView) {
					region(rx - vw, y, vw / 2, 18, () -> cycle(m, s, -1));
					region(rx - vw / 2, y, vw / 2 + 7, 18, () -> cycle(m, s, 1));
				}
			}
			case "pixels" -> drawPixels(d, m, s, x + 7, y + 20, inView);
			case "color" -> {
				int c = m.color(s.id);
				String hex = Colors.format(c);
				d.text(hex, rx - 20 - d.textWidth(hex), y + 5, Colors.MUTED, false);
				d.fill(rx - 15, y + 3, rx - 1, y + 15, 0xFFFFFFFF);
				d.fill(rx - 15, y + 3, rx - 8, y + 9, 0xFFBBBBBB);
				d.fill(rx - 8, y + 9, rx - 1, y + 15, 0xFFBBBBBB);
				d.fill(rx - 15, y + 3, rx - 1, y + 15, c);
				d.outline(rx - 16, y + 2, 16, 14, Colors.LINE);
				if (inView) region(x, y, w, 18, () -> colorOpen = s.id.equals(colorOpen) ? null : s.id);
				if (s.id.equals(colorOpen)) drawPicker(d, m, s, x + 7, y + 20, w - 14, inView);
			}
			default -> {
				boolean focus = s.id.equals(textFocus);
				int tw = w / 2;
				Ui.round(d, rx - tw, y + 2, tw, 14, 4, Colors.BG2);
				if (focus) Ui.roundOutline(d, rx - tw, y + 2, tw, 14, 4, Colors.alpha(Colors.ACCENT, 0.7f));
				String v = m.str(s.id);
				String shown = v + (focus && (System.currentTimeMillis() / 500) % 2 == 0 ? "_" : "");
				while (d.textWidth(shown) > tw - 8 && shown.length() > 1) shown = shown.substring(1);
				d.text(shown, rx - tw + 4, y + 5, Colors.TEXT, false);
				if (inView) region(x, y, w, 18, () -> {
					textFocus = s.id;
					searchFocus = false;
				});
			}
		}
	}

	/** Space left for a setting name next to its control. */
	private int nameWidth(Draw d, Module m, Catalog.SettingDef s, int w) {
		return switch (s.type) {
			case "bool" -> w - 44;
			case "number" -> w - Math.min(110, w / 2 - 34) - 52;
			case "enum" -> w - d.textWidth(m.str(s.id)) - 44;
			case "color" -> w - 86;
			case "pixels" -> w - 14;
			default -> w / 2 - 14;
		};
	}

	private void drawPicker(Draw d, Module m, Catalog.SettingDef s, int x, int y, int w, boolean inView) {
		int c = m.color(s.id);
		float[] hsb = java.awt.Color.RGBtoHSB((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, null);
		int a = (c >>> 24) & 0xFF;
		int svW = w - 34, svH = 56;
		// saturation / value square, drawn as vertical gradient strips
		int strips = 24;
		for (int k = 0; k < strips; k++) {
			float sat = (k + 0.5f) / strips;
			int x1 = x + svW * k / strips, x2 = x + svW * (k + 1) / strips;
			d.gradient(x1, y, x2, y + svH, Colors.hsv(hsb[0], sat, 1f), 0xFF000000);
		}
		int kx = x + Math.round(hsb[1] * svW), ky = y + Math.round((1f - hsb[2]) * svH);
		d.outline(kx - 2, ky - 2, 5, 5, 0xFFFFFFFF);
		// hue bar
		int hx = x + svW + 5;
		for (int k = 0; k < svH; k++) d.fill(hx, y + k, hx + 10, y + k + 1, Colors.hsv(k / (float) svH, 1f, 1f));
		d.fill(hx - 1, y + Math.round(hsb[0] * svH) - 1, hx + 11, y + Math.round(hsb[0] * svH) + 1, 0xFFFFFFFF);
		// alpha bar
		int ax = hx + 15;
		d.gradient(ax, y, ax + 10, y + svH, Colors.withAlpha(c, 255), Colors.withAlpha(c, 40));
		int ayk = y + Math.round((1f - a / 255f) * svH);
		d.fill(ax - 1, ayk - 1, ax + 11, ayk + 1, 0xFFFFFFFF);
		if (!inView) return;
		dragRegion(x, y, svW, svH, (px, py) -> {
			float sat = (float) Math.max(0, Math.min(1, (px - x) / svW));
			float val = 1f - (float) Math.max(0, Math.min(1, (py - y) / svH));
			config.set(m, s.id, Colors.withAlpha(Colors.hsv(hsb[0], sat, val), a));
		});
		dragRegion(hx - 2, y, 14, svH, (px, py) -> {
			float hue = (float) Math.max(0, Math.min(0.999, (py - y) / svH));
			config.set(m, s.id, Colors.withAlpha(Colors.hsv(hue, Math.max(hsb[1], 0.05f), Math.max(hsb[2], 0.05f)), a));
		});
		dragRegion(ax - 2, y, 14, svH, (px, py) -> {
			int na = Math.round(255 * (1f - (float) Math.max(0, Math.min(1, (py - y) / svH))));
			config.set(m, s.id, Colors.withAlpha(c, Math.max(8, na)));
		});
	}

	private void cycle(Module m, Catalog.SettingDef s, int dir) {
		int idx = s.options.indexOf(m.str(s.id));
		int n = s.options.size();
		config.set(m, s.id, s.options.get(((idx + dir) % n + n) % n));
	}

	/** Spawns the effect a few blocks in front of the camera so it can be judged behind the menu. */
	private void previewEffect(Module m) {
		Vec3 cam = Compat.cameraPos();
		double yaw = Math.toRadians(Compat.cameraYaw()), pitch = Math.toRadians(Compat.cameraPitch());
		Vec3 pos = cam.add(-Math.sin(yaw) * Math.cos(pitch) * 3.5, -Math.sin(pitch) * 3.5, Math.cos(yaw) * Math.cos(pitch) * 3.5);
		Fx.Style st = new Fx.Style();
		st.shape = Fx.shape(m.str("shape"));
		st.color1 = m.color("color1");
		st.color2 = m.color("color2");
		st.size = m.f("size");
		st.speed = m.f("speed");
		st.duration = m.f("duration");
		st.opacity = m.f("opacity");
		st.glow = m.f("glow");
		st.fade = m.bool("fade");
		String style = m.def.byId.containsKey("style") ? m.str("style") : "burst";
		if (style.equals("rings")) style = "shockwave";
		if (List.of("ribbon", "sparkle", "comet", "helix").contains(style)) style = "spiral";
		int amount = m.def.byId.containsKey("amount") ? m.i("amount") : 24;
		Fx.burst(style, pos, amount, st);
		if (m.def.byId.containsKey("rings")) for (int r = 0; r < m.i("rings"); r++) Fx.ring(pos.add(0, r * 0.4 - 0.4, 0), 0.2f, 3.2f + r, st.duration, r % 2 == 0 ? st.color1 : st.color2, st.opacity, false);
	}

	@Override
	protected boolean mouseDown(double x, double y, int button) {
		if (button != 0) return false;
		searchFocus = false;
		textFocus = null;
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
		return true;
	}

	@Override
	protected boolean scroll(double x, double y, double amount) {
		if (open == null) gridScroll -= (float) amount * 22f;
		else settingsScroll -= (float) amount * 20f;
		return true;
	}

	@Override
	protected boolean key(int key, int modifiers) {
		if (bindingMenuKey) {
			// Esc cancels; anything else becomes the new menu key
			if (key != 256 && key > 0) {
				config.setMenuKey(key);
				config.flush();
				gg.airclient.modules.Personal.menuSound("on");
			}
			bindingMenuKey = false;
			return true;
		}
		if (bindingKey && open != null) {
			config.setKey(open, key == 256 ? 0 : key);
			bindingKey = false;
			return true;
		}
		if (profileEdit != null) {
			if (key == 256) profileEdit = null;
			else if (key == 257 || key == 335) confirmProfileEdit();
			else if (key == 259) {
				if (!profileText.isEmpty()) profileText = profileText.substring(0, profileText.length() - 1);
			} else {
				String c = Game.charFor(key, Compat.keyDown(340) || Compat.keyDown(344));
				if (c != null && (modifiers & 2) == 0 && profileText.length() < 32) profileText += c;
			}
			return true;
		}
		if (key == 259) { // backspace
			if (textFocus != null && open != null) {
				String v = open.str(textFocus);
				if (!v.isEmpty()) config.set(open, textFocus, v.substring(0, v.length() - 1));
				return true;
			}
			if (open == null && !search.isEmpty()) {
				search = search.substring(0, search.length() - 1);
				gridScroll = 0;
				return true;
			}
		}
		if (key == 256) { // escape steps back before closing
			if (textFocus != null) {
				textFocus = null;
				return true;
			}
			if (open != null) {
				open = null;
				return true;
			}
		}
		String typedChar = Game.charFor(key, Compat.keyDown(340) || Compat.keyDown(344));
		if (typedChar != null && (modifiers & 2) == 0 && insert(typedChar)) return true;
		if (key == config.menuKey() && textFocus == null) {
			onClose();
			return true;
		}
		return false;
	}

	/** Adds typed text to the focused text setting or to the search box. */
	private boolean insert(String text) {
		if (textFocus != null && open != null) {
			String v = open.str(textFocus);
			if (v.length() < 96) config.set(open, textFocus, v + text);
			return true;
		}
		if (open == null && search.length() < 40) {
			search += text;
			searchFocus = true;
			gridScroll = 0;
			return true;
		}
		return false;
	}

	@Override
	public void removed() {
		gg.airclient.modules.Personal.menuSound("close");
		config.flush();
		super.removed();
	}
}
