package gg.airclient.core;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.airclient.gfx.Colors;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The module catalogue shared with the launcher (bundled as /airclient/modules.json). */
public final class Catalog {
	public static final class SettingDef {
		public String id;
		public String name;
		/** bool | number | color | enum | text */
		public String type;
		public Object def;
		public double min;
		public double max;
		public double step = 1;
		public List<String> options = List.of();
	}

	public static final class ModuleDef {
		public String id;
		public String name;
		public String category;
		public String description;
		public boolean hud;
		public float hudX;
		public float hudY;
		/** GLFW key used when the profile sets none (0 = unbound) */
		public int defaultKey;
		/** the key is held to use the module instead of toggling it */
		public boolean holdKey;
		/** on unless the profile says otherwise */
		public boolean defaultEnabled;
		public List<SettingDef> settings = new ArrayList<>();
		public final Map<String, SettingDef> byId = new LinkedHashMap<>();
	}

	public static final class Category {
		public String id;
		public String name;
	}

	public final List<Category> categories = new ArrayList<>();
	public final Map<String, ModuleDef> modules = new LinkedHashMap<>();
	public final List<String> supportedVersions = new ArrayList<>();
	public int defaultMenuKey = 344;

	public static Catalog load() {
		try (InputStream in = Catalog.class.getResourceAsStream("/airclient/modules.json")) {
			if (in == null) throw new IllegalStateException("modules.json is missing from the Air Client jar");
			JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			Catalog c = new Catalog();
			c.defaultMenuKey = root.get("defaultMenuKey").getAsInt();
			for (JsonElement v : root.getAsJsonArray("supportedVersions")) c.supportedVersions.add(v.getAsString());
			for (JsonElement e : root.getAsJsonArray("categories")) {
				Category cat = new Category();
				cat.id = e.getAsJsonObject().get("id").getAsString();
				cat.name = e.getAsJsonObject().get("name").getAsString();
				c.categories.add(cat);
			}
			for (JsonElement e : root.getAsJsonArray("modules")) {
				JsonObject o = e.getAsJsonObject();
				ModuleDef m = new ModuleDef();
				m.id = o.get("id").getAsString();
				m.name = o.get("name").getAsString();
				m.category = o.get("category").getAsString();
				m.description = o.get("description").getAsString();
				if (o.has("defaultKey")) m.defaultKey = o.get("defaultKey").getAsInt();
				m.holdKey = o.has("holdKey") && o.get("holdKey").getAsBoolean();
				m.defaultEnabled = o.has("defaultEnabled") && o.get("defaultEnabled").getAsBoolean();
				if (o.has("hud")) {
					m.hud = true;
					m.hudX = o.getAsJsonObject("hud").get("x").getAsFloat();
					m.hudY = o.getAsJsonObject("hud").get("y").getAsFloat();
				}
				JsonArray settings = o.getAsJsonArray("settings");
				for (JsonElement se : settings) {
					JsonObject so = se.getAsJsonObject();
					SettingDef s = new SettingDef();
					s.id = so.get("id").getAsString();
					s.name = so.get("name").getAsString();
					s.type = so.get("type").getAsString();
					s.def = coerce(s, so.get("default"));
					if (so.has("min")) s.min = so.get("min").getAsDouble();
					if (so.has("max")) s.max = so.get("max").getAsDouble();
					if (so.has("step")) s.step = so.get("step").getAsDouble();
					if (so.has("options")) {
						List<String> opts = new ArrayList<>();
						for (JsonElement oe : so.getAsJsonArray("options")) opts.add(oe.getAsString());
						s.options = opts;
					}
					m.settings.add(s);
					m.byId.put(s.id, s);
				}
				c.modules.put(m.id, m);
			}
			return c;
		} catch (java.io.IOException e) {
			throw new IllegalStateException("Could not read modules.json", e);
		}
	}

	/** Converts a JSON value into the runtime type for a setting, or null when it does not fit. */
	public static Object coerce(SettingDef s, JsonElement e) {
		if (e == null || !e.isJsonPrimitive()) return null;
		try {
			switch (s.type) {
				case "bool":
					return e.getAsJsonPrimitive().isBoolean() ? e.getAsBoolean() : null;
				case "number": {
					double v = e.getAsDouble();
					if (s.max > s.min) v = Math.max(s.min, Math.min(s.max, v));
					return v;
				}
				case "color":
					return Colors.parse(e.getAsString(), 0xFFFFFFFF);
				case "enum": {
					String v = e.getAsString();
					return s.options.isEmpty() || s.options.contains(v) ? v : null;
				}
				default:
					return e.getAsString();
			}
		} catch (RuntimeException ex) {
			return null;
		}
	}
}
