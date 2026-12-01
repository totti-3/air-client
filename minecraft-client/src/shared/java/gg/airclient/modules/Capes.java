package gg.airclient.modules;

import com.google.gson.JsonObject;
import gg.airclient.AirClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.Set;

/**
 * Free Air Client capes and wings. Purely local: they are drawn on your own player on your own
 * screen, through the vanilla cape and elytra layers.
 */
public final class Capes {
	private static final Set<String> FREE_CAPES = Set.of("breeze", "midnight", "ember", "aurora", "mono");
	private static final Set<String> FREE_WINGS = Set.of("angel", "zephyr", "dragon", "void");
	private static long checked;
	private static ClientAsset.Texture cape;
	private static Identifier wings;

	private Capes() {
	}

	/** Look at the equipped cosmetics again right away (after the in-game editor changed them). */
	public static void refresh() {
		checked = 0;
	}

	private static String equipped(JsonObject state, String slot, String prefix, Set<String> free) {
		if (!state.has("equipped") || !state.getAsJsonObject("equipped").has(slot)) return null;
		String id = state.getAsJsonObject("equipped").get(slot).getAsString();
		String name = id.startsWith(prefix) ? id.substring(prefix.length()) : "";
		// only cosmetics that are free for everyone are ever shown
		return free.contains(name) ? name : null;
	}

	private static void resolve() {
		long now = System.currentTimeMillis();
		if (now - checked < 2000) return;
		checked = now;
		cape = null;
		wings = null;
		if (AirClient.config() == null) return;
		JsonObject state = AirClient.config().cosmetics();
		String c = equipped(state, "cape", "cape-", FREE_CAPES);
		String w = equipped(state, "wings", "wings-", FREE_WINGS);
		if (c != null) cape = new ClientAsset.ResourceTexture(Identifier.fromNamespaceAndPath("airclient", "cape/" + c));
		if (w != null) wings = Identifier.fromNamespaceAndPath("airclient", "textures/wings/" + w + ".png");
	}

	/** True when the local player has wings equipped. */
	public static boolean wingsEquipped() {
		resolve();
		return wings != null;
	}

	/** Texture of the equipped wings, or null. */
	public static Identifier wingsTexture() {
		resolve();
		return wings;
	}

	/** Returns the skin with the equipped cape and wings texture, or null to keep the original. */
	public static PlayerSkin apply(AbstractClientPlayer player, PlayerSkin skin) {
		if (skin == null || player != Minecraft.getInstance().player) return null;
		resolve();
		if (cape == null) return null;
		// a worn elytra takes the cape texture too (the cape textures include the elytra layout)
		return new PlayerSkin(skin.body(), cape, skin.elytra(), skin.model(), skin.secure());
	}
}
