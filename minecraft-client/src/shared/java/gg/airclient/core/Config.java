package gg.airclient.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import gg.airclient.gfx.Colors;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Persistent configuration: profiles under config/airclient/profiles and the
 * active profile in state.json. The launcher edits the very same files, so
 * changes on disk are picked up while the game is running.
 */
public final class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
	private static final String[] DEFAULT_PROFILES = {"bedwars", "practice", "skywars", "uhc", "survival", "minimal", "custom"};

	private final Path dir;
	private final Path profilesDir;
	private final Path stateFile;
	private final Catalog catalog;
	private final ModuleManager modules;

	private String activeId = "custom";
	private JsonObject profile = new JsonObject();
	private long loadedStamp;
	private long stateStamp;
	private boolean dirty;
	private long dirtySince;
	private int menuKey;
	private boolean snap = true;
	private int grid = 4;

	public Config(Path gameConfigDir, Catalog catalog, ModuleManager modules) {
		this.dir = gameConfigDir.resolve("airclient");
		this.profilesDir = dir.resolve("profiles");
		this.stateFile = dir.resolve("state.json");
		this.catalog = catalog;
		this.modules = modules;
		this.menuKey = catalog.defaultMenuKey;
	}

	public Path dir() {
		return dir;
	}

	public int menuKey() {
		return menuKey;
	}

	public void setMenuKey(int key) {
		menuKey = key;
		markDirty();
	}

	public boolean snap() {
		return snap;
	}

	public int grid() {
		return grid;
	}

	public void setSnap(boolean on) {
		snap = on;
		markDirty();
	}

	public String activeId() {
		return activeId;
	}

	public String activeName() {
		return profile.has("name") ? profile.get("name").getAsString() : activeId;
	}

	public void init() {
		try {
			Files.createDirectories(profilesDir);
			boolean empty;
			try (Stream<Path> s = Files.list(profilesDir)) {
				empty = s.noneMatch(p -> p.toString().endsWith(".json"));
			}
			if (empty) {
				for (String id : DEFAULT_PROFILES) {
					try (InputStream in = Config.class.getResourceAsStream("/airclient/profiles/" + id + ".json")) {
						if (in != null) Files.copy(in, profilesDir.resolve(id + ".json"), StandardCopyOption.REPLACE_EXISTING);
					}
				}
			}
		} catch (IOException e) {
			System.err.println("[AirClient] could not prepare config directory: " + e);
		}
		readState();
		migrate();
		loadProfile(activeId);
	}

	/**
	 * One-time repairs of existing profiles. Zoom and Freelook only do something while their key is
	 * held, so "off" in a profile made them look broken; every profile gets them back on once.
	 */
	private void migrate() {
		Path marker = dir.resolve("migrations.txt");
		try {
			String done = Files.exists(marker) ? Files.readString(marker) : "";
			if (done.contains("hold-keys-on")) return;
			for (String id : profileIds()) {
				Path f = file(id);
				JsonObject p = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
				if (!p.has("modules") || !p.get("modules").isJsonObject()) continue;
				boolean changed = false;
				for (String module : new String[]{"zoom", "freelook"}) {
					JsonElement node = p.getAsJsonObject("modules").get(module);
					if (node != null && node.isJsonObject() && node.getAsJsonObject().has("enabled") && !node.getAsJsonObject().get("enabled").getAsBoolean()) {
						node.getAsJsonObject().remove("enabled");
						changed = true;
					}
				}
				if (changed) writeAtomic(f, GSON.toJson(p));
			}
			Files.writeString(marker, done + "hold-keys-on;");
		} catch (IOException | RuntimeException e) {
			System.err.println("[AirClient] profile repair skipped: " + e);
		}
	}

	private final List<String> favorites = new ArrayList<>();
	private final List<String> recent = new ArrayList<>();

	public List<String> favorites() {
		return favorites;
	}

	public List<String> recent() {
		return recent;
	}

	public void toggleFavorite(String id) {
		if (!favorites.remove(id)) favorites.add(id);
		writeState();
	}

	/** Remembers a module the player just opened or toggled, newest first. */
	public void touchRecent(String id) {
		if (!recent.isEmpty() && recent.get(0).equals(id)) return;
		recent.remove(id);
		recent.add(0, id);
		while (recent.size() > 12) recent.remove(recent.size() - 1);
		writeState();
	}

	private static void readList(JsonObject s, String key, List<String> into) {
		into.clear();
		if (s.has(key) && s.get(key).isJsonArray()) for (JsonElement e : s.getAsJsonArray(key)) into.add(e.getAsString());
	}

	private void readState() {
		try {
			if (Files.exists(stateFile)) {
				JsonObject s = JsonParser.parseString(Files.readString(stateFile)).getAsJsonObject();
				if (s.has("activeProfile")) activeId = s.get("activeProfile").getAsString();
				readList(s, "favorites", favorites);
				readList(s, "recent", recent);
				stateStamp = Files.getLastModifiedTime(stateFile).toMillis();
			}
		} catch (IOException | RuntimeException e) {
			System.err.println("[AirClient] state.json unreadable, keeping profile " + activeId + ": " + e);
		}
	}

	private Path file(String id) {
		String safe = id.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]", "-");
		return profilesDir.resolve(safe + ".json");
	}

	public List<String> profileIds() {
		List<String> out = new ArrayList<>();
		try (Stream<Path> s = Files.list(profilesDir)) {
			s.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json")).sorted().forEach(n -> out.add(n.substring(0, n.length() - 5)));
		} catch (IOException ignored) {
			// directory vanished: nothing to list
		}
		return out;
	}

	public String profileName(String id) {
		try {
			JsonObject o = JsonParser.parseString(Files.readString(file(id))).getAsJsonObject();
			return o.has("name") ? o.get("name").getAsString() : id;
		} catch (IOException | RuntimeException e) {
			return id;
		}
	}

	/** Same file names as the launcher: lower case, dashes, never empty. */
	private static String slug(String name) {
		String s = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
		return s.isEmpty() ? "profile" : s;
	}

	private static String cleanName(String name) {
		String s = name.replaceAll("[\\p{Cntrl}]", "").trim();
		return s.length() > 32 ? s.substring(0, 32).trim() : s;
	}

	private String freeId(String name) {
		String base = slug(name), id = base;
		for (int i = 2; Files.exists(file(id)); i++) id = base + "-" + i;
		return id;
	}

	/**
	 * Creates a profile named {@code name} as a copy of {@code fromId} (or of the current settings when
	 * null) and switches to it. Returns the new id, or null if the name is empty or writing failed.
	 */
	public String createProfile(String name, String fromId) {
		String clean = cleanName(name);
		if (clean.isEmpty()) return null;
		flush();
		JsonObject copy;
		try {
			copy = fromId == null || fromId.equals(activeId) ? profile.deepCopy() : JsonParser.parseString(Files.readString(file(fromId))).getAsJsonObject();
		} catch (IOException | RuntimeException e) {
			copy = profile.deepCopy();
		}
		copy.addProperty("name", clean);
		copy.remove("description");
		copy.addProperty("format", 1);
		String id = freeId(clean);
		try {
			writeAtomic(file(id), GSON.toJson(copy));
		} catch (IOException e) {
			System.err.println("[AirClient] could not create profile " + id + ": " + e);
			return null;
		}
		switchProfile(id);
		return id;
	}

	/** Gives a profile a new display name; its file stays where it is. */
	public boolean renameProfile(String id, String name) {
		String clean = cleanName(name);
		if (clean.isEmpty()) return false;
		if (id.equals(activeId)) {
			profile.addProperty("name", clean);
			dirty = true;
			dirtySince = 0;
			flush();
			return true;
		}
		try {
			JsonObject o = JsonParser.parseString(Files.readString(file(id))).getAsJsonObject();
			o.addProperty("name", clean);
			writeAtomic(file(id), GSON.toJson(o));
			return true;
		} catch (IOException | RuntimeException e) {
			System.err.println("[AirClient] could not rename profile " + id + ": " + e);
			return false;
		}
	}

	/** Deletes a profile; the last one can not be deleted. Deleting the active one switches to another. */
	public boolean deleteProfile(String id) {
		List<String> ids = profileIds();
		if (ids.size() <= 1 || !ids.contains(id)) return false;
		try {
			Files.deleteIfExists(file(id));
		} catch (IOException e) {
			System.err.println("[AirClient] could not delete profile " + id + ": " + e);
			return false;
		}
		if (id.equals(activeId)) {
			dirty = false;
			ids.remove(id);
			loadProfile(ids.get(0));
			writeState();
		}
		return true;
	}

	/** Switches to another profile, saving pending edits of the current one first. */
	public void switchProfile(String id) {
		flush();
		loadProfile(id);
		writeState();
	}

	private void writeState() {
		try {
			JsonObject s = Files.exists(stateFile) ? JsonParser.parseString(Files.readString(stateFile)).getAsJsonObject() : new JsonObject();
			s.addProperty("activeProfile", activeId);
			com.google.gson.JsonArray fav = new com.google.gson.JsonArray();
			favorites.forEach(fav::add);
			s.add("favorites", fav);
			com.google.gson.JsonArray rec = new com.google.gson.JsonArray();
			recent.forEach(rec::add);
			s.add("recent", rec);
			writeAtomic(stateFile, GSON.toJson(s));
			stateStamp = Files.getLastModifiedTime(stateFile).toMillis();
		} catch (IOException | RuntimeException e) {
			System.err.println("[AirClient] could not write state.json: " + e);
		}
	}

	private void loadProfile(String id) {
		Path f = file(id);
		JsonObject p = null;
		try {
			if (Files.exists(f)) {
				p = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
				loadedStamp = Files.getLastModifiedTime(f).toMillis();
			}
		} catch (IOException | RuntimeException e) {
			// A broken profile must never take the client down; keep what we have.
			System.err.println("[AirClient] profile " + id + " is unreadable: " + e);
			if (profile.size() > 0) return;
		}
		if (p == null) {
			p = new JsonObject();
			p.addProperty("format", 1);
			p.addProperty("name", id);
			p.add("modules", new JsonObject());
		}
		if (!p.has("modules") || !p.get("modules").isJsonObject()) p.add("modules", new JsonObject());
		activeId = id;
		profile = p;
		apply();
	}

	/** Pushes the profile into the live modules. */
	private void apply() {
		JsonObject mods = profile.getAsJsonObject("modules");
		JsonObject binds = profile.has("keybinds") && profile.get("keybinds").isJsonObject() ? profile.getAsJsonObject("keybinds") : null;
		menuKey = binds != null && binds.has("menu") ? binds.get("menu").getAsInt() : catalog.defaultMenuKey;
		JsonObject hudCfg = profile.has("hud") && profile.get("hud").isJsonObject() ? profile.getAsJsonObject("hud") : null;
		snap = hudCfg == null || !hudCfg.has("snap") || hudCfg.get("snap").getAsBoolean();
		grid = hudCfg != null && hudCfg.has("grid") ? Math.max(1, hudCfg.get("grid").getAsInt()) : 4;

		for (Module m : modules.all()) {
			JsonObject o = mods.has(m.id()) && mods.get(m.id()).isJsonObject() ? mods.getAsJsonObject(m.id()) : new JsonObject();
			JsonObject settings = o.has("settings") && o.get("settings").isJsonObject() ? o.getAsJsonObject("settings") : null;
			m.values.clear();
			for (Catalog.SettingDef s : m.def.settings) {
				Object v = settings != null ? Catalog.coerce(s, settings.get(s.id)) : null;
				m.values.put(s.id, v != null ? v : s.def);
			}
			m.key = o.has("key") && o.get("key").isJsonPrimitive() ? o.get("key").getAsInt() : m.def.defaultKey;
			if (m instanceof HudModule h) {
				JsonObject hud = o.has("hud") && o.get("hud").isJsonObject() ? o.getAsJsonObject("hud") : null;
				h.x = clamp(num(hud, "x", m.def.hudX), 0, 1);
				h.y = clamp(num(hud, "y", m.def.hudY), 0, 1);
				h.scale = clamp(num(hud, "scale", 1f), 0.5f, 3f);
				h.opacity = clamp(num(hud, "opacity", 1f), 0.1f, 1f);
				h.rotation = clamp(num(hud, "rotation", 0f), -180f, 180f);
			}
			m.onSettingsChanged();
			m.applyEnabled(o.has("enabled") && o.get("enabled").isJsonPrimitive() ? o.get("enabled").getAsBoolean() : m.def.defaultEnabled);
		}
	}

	private static float num(JsonObject o, String key, float def) {
		try {
			return o != null && o.has(key) ? o.get(key).getAsFloat() : def;
		} catch (RuntimeException e) {
			return def;
		}
	}

	private static float clamp(float v, float lo, float hi) {
		return Float.isNaN(v) ? lo : Math.max(lo, Math.min(hi, v));
	}

	private JsonObject node(Module m) {
		JsonObject mods = profile.getAsJsonObject("modules");
		if (!mods.has(m.id()) || !mods.get(m.id()).isJsonObject()) mods.add(m.id(), new JsonObject());
		return mods.getAsJsonObject(m.id());
	}

	public void setEnabled(Module m, boolean on) {
		node(m).addProperty("enabled", on);
		m.applyEnabled(on);
		markDirty();
	}

	public void setKey(Module m, int key) {
		node(m).addProperty("key", key);
		m.key = key;
		markDirty();
	}

	public void set(Module m, String settingId, Object value) {
		Catalog.SettingDef s = m.def.byId.get(settingId);
		if (s == null) return;
		JsonObject n = node(m);
		if (!n.has("settings") || !n.get("settings").isJsonObject()) n.add("settings", new JsonObject());
		JsonObject st = n.getAsJsonObject("settings");
		if (value instanceof Boolean b) st.addProperty(settingId, b);
		else if (value instanceof Double d) st.addProperty(settingId, Math.round(d * 1000d) / 1000d);
		else if (value instanceof Integer c && s.type.equals("color")) st.addProperty(settingId, Colors.format(c));
		else st.addProperty(settingId, String.valueOf(value));
		m.values.put(settingId, value);
		m.onSettingsChanged();
		markDirty();
	}

	/** Stores the HUD placement of an element after it was moved or resized. */
	public void saveHud(HudModule h) {
		JsonObject hud = new JsonObject();
		hud.addProperty("x", Math.round(h.x * 10000f) / 10000f);
		hud.addProperty("y", Math.round(h.y * 10000f) / 10000f);
		hud.addProperty("scale", Math.round(h.scale * 100f) / 100f);
		hud.addProperty("opacity", Math.round(h.opacity * 100f) / 100f);
		hud.addProperty("rotation", Math.round(h.rotation));
		node(h).add("hud", hud);
		markDirty();
	}

	/** Restores the catalogue defaults of one module, keeping its enabled state. */
	public void reset(Module m) {
		JsonObject n = node(m);
		n.remove("settings");
		n.remove("hud");
		n.remove("key");
		apply();
		markDirty();
	}

	private void markDirty() {
		if (!dirty) dirtySince = System.currentTimeMillis();
		dirty = true;
	}

	/** Called once per second from the client tick: autosave and pick up external edits. */
	public void heartbeat() {
		if (dirty && System.currentTimeMillis() - dirtySince > 600) flush();
		if (dirty) return;
		try {
			if (Files.exists(stateFile) && Files.getLastModifiedTime(stateFile).toMillis() != stateStamp) {
				String before = activeId;
				readState();
				if (!before.equals(activeId)) {
					loadProfile(activeId);
					return;
				}
			}
			Path f = file(activeId);
			if (Files.exists(f) && Files.getLastModifiedTime(f).toMillis() != loadedStamp) loadProfile(activeId);
		} catch (IOException ignored) {
			// file is mid-write; try again next second
		}
	}

	public void flush() {
		if (!dirty) return;
		dirty = false;
		JsonObject binds = new JsonObject();
		binds.addProperty("menu", menuKey);
		profile.add("keybinds", binds);
		JsonObject hud = new JsonObject();
		hud.addProperty("snap", snap);
		hud.addProperty("grid", grid);
		profile.add("hud", hud);
		profile.addProperty("format", 1);
		try {
			Path f = file(activeId);
			writeAtomic(f, GSON.toJson(profile));
			loadedStamp = Files.getLastModifiedTime(f).toMillis();
		} catch (IOException e) {
			System.err.println("[AirClient] could not save profile " + activeId + ": " + e);
			dirty = true;
			dirtySince = System.currentTimeMillis();
		}
	}

	private static void writeAtomic(Path target, String text) throws IOException {
		Files.createDirectories(target.getParent());
		Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
		Files.writeString(tmp, text, StandardCharsets.UTF_8);
		try {
			Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (IOException e) {
			Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	/** Equipped cosmetics, written by the launcher (config/airclient/cosmetics.json). */
	public JsonObject cosmetics() {
		Path f = dir.resolve("cosmetics.json");
		try {
			// parsed once and again only when the file changed (the launcher edits it too)
			long stamp = Files.exists(f) ? Files.getLastModifiedTime(f).toMillis() : 0;
			if (cosmeticsCache == null || stamp != cosmeticsStamp) {
				cosmeticsStamp = stamp;
				cosmeticsCache = stamp == 0 ? new JsonObject() : JsonParser.parseString(Files.readString(f)).getAsJsonObject();
			}
		} catch (IOException | RuntimeException e) {
			// treated as nothing equipped
			if (cosmeticsCache == null) cosmeticsCache = new JsonObject();
		}
		return cosmeticsCache;
	}

	private JsonObject cosmeticsCache;
	private long cosmeticsStamp = -1;

	/** Writes the equipped cosmetics, favorites and colours (the in-game cosmetic editor). */
	public void saveCosmetics(JsonObject state) {
		Path f = dir.resolve("cosmetics.json");
		try {
			writeAtomic(f, GSON.toJson(state));
			cosmeticsCache = state;
			cosmeticsStamp = Files.getLastModifiedTime(f).toMillis();
		} catch (IOException e) {
			System.err.println("[AirClient] could not save cosmetics: " + e);
		}
	}

	public Map<String, JsonElement> rawModules() {
		return profile.getAsJsonObject("modules").asMap();
	}
}
