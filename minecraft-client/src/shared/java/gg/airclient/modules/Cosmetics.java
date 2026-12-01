package gg.airclient.modules;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.airclient.AirClient;
import gg.airclient.core.Catalog;
import gg.airclient.core.Module;
import gg.airclient.gfx.Colors;
import net.minecraft.SharedConstants;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The cosmetics catalogue and the player's choices (config/airclient/cosmetics.json, the same file
 * the launcher edits). Used by the in-game cosmetic editor.
 */
public final class Cosmetics {
	public record Entry(String id, String name, String description, String slot, String style, int color1, int color2, JsonObject applies) {
	}

	/** slot id, tab label */
	public static final String[][] SLOTS = {{"particles", "Auras"}, {"kill", "Kills"}, {"cape", "Capes"}, {"wings", "Wings"}, {"emote", "Emotes"}};
	private static List<Entry> catalog;
	private static boolean dirty;

	private Cosmetics() {
	}

	/** Every cosmetic that is free and available on the running Minecraft version. */
	private static List<Entry> catalog() {
		if (catalog != null) return catalog;
		List<Entry> out = new ArrayList<>();
		String running = SharedConstants.getCurrentVersion().name();
		try (InputStream in = Cosmetics.class.getResourceAsStream("/airclient/cosmetics.json")) {
			if (in != null) {
				JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				for (JsonElement e : root.getAsJsonArray("cosmetics")) {
					JsonObject c = e.getAsJsonObject();
					if (!c.get("availability").getAsString().equals("free")) continue;
					if (c.has("versions")) {
						boolean here = false;
						for (JsonElement v : c.getAsJsonArray("versions")) here |= v.getAsString().equals(running);
						if (!here) continue;
					}
					JsonObject pv = c.getAsJsonObject("preview");
					out.add(new Entry(c.get("id").getAsString(), c.get("name").getAsString(), c.get("description").getAsString(), c.get("slot").getAsString(), pv.get("style").getAsString(),
							Colors.parse(pv.get("color1").getAsString(), Colors.ACCENT), Colors.parse(pv.get("color2").getAsString(), Colors.ACCENT2),
							c.has("applies") ? c.getAsJsonObject("applies") : null));
				}
			}
		} catch (java.io.IOException | RuntimeException e) {
			System.err.println("[AirClient] cosmetics catalogue unreadable: " + e);
		}
		catalog = out;
		return out;
	}

	public static List<Entry> in(String slot) {
		List<Entry> out = new ArrayList<>();
		for (Entry e : catalog()) if (e.slot.equals(slot)) out.add(e);
		return out;
	}

	private static JsonObject state() {
		JsonObject s = AirClient.config().cosmetics();
		if (!s.has("equipped") || !s.get("equipped").isJsonObject()) s.add("equipped", new JsonObject());
		if (!s.has("favorites") || !s.get("favorites").isJsonArray()) s.add("favorites", new JsonArray());
		if (!s.has("colors") || !s.get("colors").isJsonObject()) s.add("colors", new JsonObject());
		return s;
	}

	/** Id of the cosmetic equipped in a slot, or null. */
	public static String equipped(String slot) {
		JsonObject eq = state().getAsJsonObject("equipped");
		return eq.has(slot) ? eq.get(slot).getAsString() : null;
	}

	public static Entry equippedEntry(String slot) {
		String id = equipped(slot);
		if (id == null) return null;
		for (Entry e : catalog()) if (e.id.equals(id)) return e;
		return null;
	}

	/** Equips the cosmetic, or takes it off when it already is equipped. Returns true when it is on afterwards. */
	public static boolean toggle(Entry e) {
		JsonObject eq = state().getAsJsonObject("equipped");
		boolean on = !e.id.equals(equipped(e.slot));
		if (on) eq.addProperty(e.slot, e.id);
		else eq.remove(e.slot);
		if (on && e.applies != null) apply(e);
		save();
		return on;
	}

	/** Kill effect presets are a set of module settings: write them into the active profile. */
	private static void apply(Entry e) {
		Module m = AirClient.modules().get(e.applies.get("module").getAsString());
		if (m == null) return;
		for (Map.Entry<String, JsonElement> s : e.applies.getAsJsonObject("settings").entrySet()) {
			Catalog.SettingDef def = m.def.byId.get(s.getKey());
			Object value = def == null ? null : Catalog.coerce(def, s.getValue());
			if (value != null) AirClient.config().set(m, s.getKey(), value);
		}
		AirClient.config().setEnabled(m, true);
	}

	public static boolean favorite(Entry e) {
		for (JsonElement f : state().getAsJsonArray("favorites")) if (f.getAsString().equals(e.id)) return true;
		return false;
	}

	public static void toggleFavorite(Entry e) {
		JsonArray fav = state().getAsJsonArray("favorites");
		for (int i = 0; i < fav.size(); i++) {
			if (fav.get(i).getAsString().equals(e.id)) {
				fav.remove(i);
				save();
				return;
			}
		}
		fav.add(e.id);
		save();
	}

	/** The player's own colour for a cosmetic, or its catalogue colour. */
	public static int color(Entry e, boolean second) {
		JsonObject colors = state().getAsJsonObject("colors");
		String key = second ? "color2" : "color1";
		int fallback = second ? e.color2 : e.color1;
		if (colors.has(e.id) && colors.get(e.id).isJsonObject() && colors.getAsJsonObject(e.id).has(key)) return Colors.parse(colors.getAsJsonObject(e.id).get(key).getAsString(), fallback);
		return fallback;
	}

	/** Changes a colour in memory; {@link #save()} writes it (called once the slider is let go). */
	public static void setColor(Entry e, boolean second, int argb) {
		JsonObject colors = state().getAsJsonObject("colors");
		if (!colors.has(e.id) || !colors.get(e.id).isJsonObject()) colors.add(e.id, new JsonObject());
		colors.getAsJsonObject(e.id).addProperty(second ? "color2" : "color1", Colors.format(argb));
		dirty = true;
		refresh();
	}

	public static void resetColors(Entry e) {
		state().getAsJsonObject("colors").remove(e.id);
		save();
	}

	public static void saveIfChanged() {
		if (dirty) save();
	}

	public static void save() {
		dirty = false;
		AirClient.config().saveCosmetics(state());
		refresh();
	}

	/** Makes the modules that show cosmetics pick up the change at once instead of at their next poll. */
	private static void refresh() {
		Capes.refresh();
		Effects.CosmeticParticles.stale = true;
	}
}
