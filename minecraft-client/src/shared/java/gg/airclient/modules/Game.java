package gg.airclient.modules;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.Locale;
import java.util.function.Predicate;

/** Read-only helpers over game state shared by several modules. */
public final class Game {
	private static final Minecraft mc = Minecraft.getInstance();

	private Game() {
	}

	/** Latency to the server in ms, or -1 when unknown (singleplayer has none). */
	public static int ping() {
		LocalPlayer p = mc.player;
		if (p == null || mc.getConnection() == null || mc.isLocalServer()) return -1;
		PlayerInfo info = mc.getConnection().getPlayerInfo(p.getUUID());
		return info == null ? -1 : info.getLatency();
	}

	public static String pretty(String path) {
		StringBuilder sb = new StringBuilder();
		for (String part : path.split("[_/]")) {
			if (part.isEmpty()) continue;
			if (sb.length() > 0) sb.append(' ');
			sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
		}
		return sb.toString();
	}

	public static String biome() {
		if (mc.player == null || mc.level == null) return "";
		return mc.level.getBiome(mc.player.blockPosition()).unwrapKey().map(k -> pretty(k.identifier().getPath())).orElse("Unknown");
	}

	public static String dimension() {
		return mc.level == null ? "" : pretty(mc.level.dimension().identifier().getPath());
	}

	private static final String[] DIR_FULL = {"South", "South West", "West", "North West", "North", "North East", "East", "South East"};
	private static final String[] DIR_SHORT = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

	public static float yaw360() {
		float y = mc.player == null ? 0 : mc.player.getYRot() % 360f;
		return y < 0 ? y + 360f : y;
	}

	public static String direction(boolean shortName) {
		int idx = Math.round(yaw360() / 45f) & 7;
		return shortName ? DIR_SHORT[idx] : DIR_FULL[idx];
	}

	public static int count(Predicate<ItemStack> filter) {
		if (mc.player == null) return 0;
		Inventory inv = mc.player.getInventory();
		int n = 0;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (!s.isEmpty() && filter.test(s)) n += s.getCount();
		}
		return n;
	}

	public static String time(long millis, boolean withMillis) {
		long s = millis / 1000;
		long h = s / 3600, m = (s / 60) % 60, sec = s % 60;
		String base = h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec) : String.format(Locale.ROOT, "%02d:%02d", m, sec);
		return withMillis ? base + String.format(Locale.ROOT, ".%02d", (millis % 1000) / 10) : base;
	}

	/** The character a key produces on a US layout, or null for non-printing keys. */
	public static String charFor(int glfwKey, boolean shift) {
		if (glfwKey >= 65 && glfwKey <= 90) return String.valueOf((char) (shift ? glfwKey : glfwKey + 32));
		if (glfwKey >= 48 && glfwKey <= 57) return shift ? String.valueOf(")!@#$%^&*(".charAt(glfwKey - 48)) : String.valueOf((char) glfwKey);
		if (glfwKey >= 320 && glfwKey <= 329) return String.valueOf((char) ('0' + glfwKey - 320));
		return switch (glfwKey) {
			case 32 -> " ";
			case 39 -> shift ? "\"" : "'";
			case 44 -> shift ? "<" : ",";
			case 45 -> shift ? "_" : "-";
			case 46 -> shift ? ">" : ".";
			case 47 -> shift ? "?" : "/";
			case 59 -> shift ? ":" : ";";
			case 61 -> shift ? "+" : "=";
			case 91 -> shift ? "{" : "[";
			case 92 -> shift ? "|" : "\\";
			case 93 -> shift ? "}" : "]";
			default -> null;
		};
	}

	public static String keyName(int glfwKey) {
		if (glfwKey <= 0) return "None";
		String named = switch (glfwKey) {
			case 32 -> "Space";
			case 256 -> "Esc";
			case 257 -> "Enter";
			case 258 -> "Tab";
			case 259 -> "Backspace";
			case 260 -> "Insert";
			case 261 -> "Delete";
			case 262 -> "Right";
			case 263 -> "Left";
			case 264 -> "Down";
			case 265 -> "Up";
			case 266 -> "Page Up";
			case 267 -> "Page Down";
			case 268 -> "Home";
			case 269 -> "End";
			case 280 -> "Caps Lock";
			case 340 -> "L-Shift";
			case 341 -> "L-Ctrl";
			case 342 -> "L-Alt";
			case 344 -> "R-Shift";
			case 345 -> "R-Ctrl";
			case 346 -> "R-Alt";
			default -> null;
		};
		if (named != null) return named;
		if (glfwKey >= 290 && glfwKey <= 314) return "F" + (glfwKey - 289);
		if (glfwKey >= 320 && glfwKey <= 329) return "Num " + (glfwKey - 320);
		return gg.airclient.compat.Keys.displayName(glfwKey).toUpperCase(Locale.ROOT);
	}

	/** Plays a vanilla sound by id, non-positional, e.g. "entity.experience_orb.pickup". */
	public static void sound(String id, float volume, float pitch) {
		if (volume <= 0f) return;
		SoundEvent ev = SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(id));
		mc.getSoundManager().play(SimpleSoundInstance.forUI(ev, pitch, volume));
	}

	public static String serverAddress() {
		if (mc.isLocalServer() || mc.getCurrentServer() == null) return "Singleplayer";
		return mc.getCurrentServer().ip;
	}
}
