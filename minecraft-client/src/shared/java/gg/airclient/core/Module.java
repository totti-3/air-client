package gg.airclient.core;

import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import net.minecraft.client.Minecraft;

import java.util.HashMap;
import java.util.Map;

/**
 * Base class of every Air Client module. A module is bound to its catalogue
 * entry by id; its state (enabled, keybind, settings) lives in the active
 * profile and is pushed in by {@link Config}.
 */
public abstract class Module {
	public Catalog.ModuleDef def;
	protected final Minecraft mc = Minecraft.getInstance();
	private boolean enabled;
	public int key;
	/** resolved setting values: Boolean, Double, String or Integer (color) */
	final Map<String, Object> values = new HashMap<>();

	public final String id() {
		return def.id;
	}

	public final boolean enabled() {
		return enabled;
	}

	/** Applies the enabled flag coming from a profile, firing the lifecycle hooks on change. */
	final void applyEnabled(boolean on) {
		if (on == enabled) return;
		enabled = on;
		try {
			if (on) onEnable();
			else onDisable();
		} catch (RuntimeException e) {
			System.err.println("[AirClient] " + def.id + (on ? " onEnable" : " onDisable") + " failed: " + e);
		}
	}

	/** Runs the disable hook at shutdown without changing the saved enabled state. */
	public final void shutdown() {
		try {
			onDisable();
		} catch (RuntimeException e) {
			System.err.println("[AirClient] " + def.id + " shutdown failed: " + e);
		}
	}

	public final boolean bool(String id) {
		Object v = values.get(id);
		return v instanceof Boolean b && b;
	}

	public final double num(String id) {
		Object v = values.get(id);
		return v instanceof Double d ? d : 0;
	}

	public final float f(String id) {
		return (float) num(id);
	}

	public final int i(String id) {
		return (int) Math.round(num(id));
	}

	public final String str(String id) {
		Object v = values.get(id);
		return v instanceof String s ? s : "";
	}

	public final int color(String id) {
		Object v = values.get(id);
		return v instanceof Integer c ? c : Colors.TEXT;
	}

	protected void onEnable() {
	}

	protected void onDisable() {
	}

	/** Called after settings changed (profile switch, menu edit, launcher edit). */
	protected void onSettingsChanged() {
	}

	/** Client tick while enabled and in a world. */
	public void tick() {
	}

	/** Every frame while enabled and in a world, after HUD elements; for full-screen overlays. */
	public void frame(Draw d, float dt) {
	}

	/** True for modules whose key is an action (pressed once) although the catalogue marks it as "not a toggle". */
	public boolean handlesKeyPress() {
		return false;
	}

	/** The module keybind was pressed; default toggles the module. Return false to keep the default. */
	public boolean onKey() {
		return false;
	}
}
