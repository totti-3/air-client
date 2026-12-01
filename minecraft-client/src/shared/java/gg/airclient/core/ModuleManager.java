package gg.airclient.core;

import gg.airclient.compat.Compat;
import gg.airclient.gfx.Draw;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ModuleManager {
	private final Catalog catalog;
	private final Map<String, Module> byId = new LinkedHashMap<>();
	private final List<HudModule> hud = new ArrayList<>();
	private final Set<Module> held = new HashSet<>();

	public ModuleManager(Catalog catalog) {
		this.catalog = catalog;
	}

	/** Binds an implementation to its catalogue entry. Unknown ids are a programming error. */
	public void register(String id, Module m) {
		Catalog.ModuleDef def = catalog.modules.get(id);
		if (def == null) throw new IllegalStateException("Module " + id + " is not in the catalogue");
		if (def.hud != (m instanceof HudModule)) throw new IllegalStateException("Module " + id + " HUD flag does not match its implementation");
		m.def = def;
		byId.put(id, m);
		if (m instanceof HudModule h) hud.add(h);
	}

	/** Catalogue entries without an implementation; must be empty in a release build. */
	public List<String> unimplemented() {
		List<String> out = new ArrayList<>();
		for (String id : catalog.modules.keySet()) if (!byId.containsKey(id)) out.add(id);
		return out;
	}

	public Collection<Module> all() {
		return byId.values();
	}

	public List<HudModule> hud() {
		return hud;
	}

	public Module get(String id) {
		return byId.get(id);
	}

	@SuppressWarnings("unchecked")
	public <T extends Module> T get(Class<T> type) {
		for (Module m : byId.values()) if (type.isInstance(m)) return (T) m;
		throw new IllegalStateException("Module not registered: " + type.getSimpleName());
	}

	public Catalog catalog() {
		return catalog;
	}

	public void tick() {
		for (Module m : byId.values()) {
			if (!m.enabled()) continue;
			try {
				m.tick();
			} catch (RuntimeException e) {
				report(m, "tick", e);
			}
		}
	}

	/** Module keybinds: edge-triggered, only while no screen is open. */
	public void pollKeys(Config config) {
		for (Module m : byId.values()) {
			if (m.key <= 0) continue;
			if (m.def.holdKey && !m.handlesKeyPress()) continue; // hold-to-use modules read their key themselves
			boolean down = Compat.keyDown(m.key);
			boolean was = held.contains(m);
			if (down && !was) {
				held.add(m);
				if (!m.onKey()) config.setEnabled(m, !m.enabled());
			} else if (!down && was) {
				held.remove(m);
			}
		}
	}

	private final Map<String, Long> lastReport = new LinkedHashMap<>();

	/** Number of module failures since start; the self-test requires this to stay zero. */
	public int errors;

	private void report(Module m, String phase, RuntimeException e) {
		errors++;
		// One broken module must not spam the log or take the HUD down.
		long now = System.currentTimeMillis();
		Long last = lastReport.get(m.id());
		if (last != null && now - last < 10_000) return;
		lastReport.put(m.id(), now);
		System.err.println("[AirClient] " + m.id() + " failed during " + phase + ": " + e);
		e.printStackTrace();
	}

	public void renderHud(Draw d, boolean editing) {
		for (HudModule h : hud) {
			if (!h.enabled()) continue;
			try {
				h.render(d, editing);
			} catch (RuntimeException e) {
				report(h, "render", e);
			}
		}
	}

	public void renderFrame(Draw d, float dt) {
		for (Module m : byId.values()) {
			if (!m.enabled()) continue;
			try {
				m.frame(d, dt);
			} catch (RuntimeException e) {
				report(m, "frame", e);
			}
		}
	}
}
