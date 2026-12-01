package gg.airclient.modules;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import gg.airclient.AirClient;
import gg.airclient.core.Module;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.ClientAsset;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

/** Name Changer, Skin Changer, Menu Sounds and Enchant Glint: things only you see or hear. */
public final class Personal {
	private Personal() {
	}

	private static final Minecraft mc = Minecraft.getInstance();

	// ───────── Name Changer ─────────
	public static final class NameChanger extends Module {
	}

	private static NameChanger names() {
		return AirClient.modules() == null ? null : AirClient.modules().get(NameChanger.class);
	}

	private static String ownName() {
		return mc.player != null ? mc.player.getGameProfile().name() : mc.getUser().getName();
	}

	/**
	 * Rebuilds a text with every occurrence of your name replaced, keeping the style (colours, click and
	 * hover actions) of each piece. Returns the original when nothing matched.
	 */
	public static Component rename(Component text, String where) {
		NameChanger m = names();
		if (text == null || m == null || !m.enabled() || !m.bool(where)) return text;
		String own = ownName(), shown = m.str("name");
		if (own == null || own.isEmpty() || shown.isEmpty() || own.equals(shown) || !text.getString().contains(own)) return text;
		MutableComponent out = Component.empty();
		text.visit((style, piece) -> {
			out.append(Component.literal(piece.replace(own, shown)).withStyle(style));
			return Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	/** Tab list: only your own entry. */
	public static Component renameTab(PlayerInfo info, Component shown) {
		if (mc.player == null || !info.getProfile().id().equals(mc.player.getUUID())) return shown;
		return rename(shown == null ? Component.literal(info.getProfile().name()) : shown, "tab");
	}

	// ───────── Skin Changer ─────────
	public static final class SkinChanger extends Module {
		private static final Identifier TEX = Identifier.fromNamespaceAndPath("airclient", "textures/skin/changed.png");
		private String loadedKey;
		private volatile String status = "";
		private ClientAsset.Texture body;
		private PlayerModelType model;
		private long lastTry;

		public String status() {
			return status;
		}

		public boolean loaded() {
			return body != null;
		}

		private String key() {
			return str("source") + ":" + (str("source").equals("username") ? str("username").trim() : str("file").trim());
		}

		@Override
		protected void onDisable() {
			loadedKey = null;
			body = null;
		}

		@Override
		protected void onSettingsChanged() {
			lastTry = 0;
		}

		private static Path folder() {
			return FabricLoader.getInstance().getConfigDir().resolve("airclient").resolve("skins");
		}

		private void install(NativeImage img, PlayerModelType type, String key) {
			mc.execute(() -> {
				NativeImage image = img;
				if (image.getWidth() == 64 && image.getHeight() == 32) image = legacy(image);
				if (image.getWidth() != 64 || image.getHeight() != 64) {
					status = "the skin must be 64x64 or 64x32 pixels (it is " + image.getWidth() + "x" + image.getHeight() + ")";
					image.close();
					return;
				}
				final NativeImage ready = image;
				mc.getTextureManager().register(TEX, new DynamicTexture(() -> "airclient changed skin", ready));
				body = new ClientAsset.ResourceTexture(TEX, TEX);
				model = type;
				loadedKey = key;
				status = "loaded";
			});
		}

		/** Old 64x32 skins: the lower half gets the left arm and leg, mirrored from the right ones (as the game does). */
		private static NativeImage legacy(NativeImage old) {
			NativeImage img = new NativeImage(64, 64, true);
			img.copyFrom(old);
			old.close();
			img.fillRect(0, 32, 64, 32, 0);
			img.copyRect(4, 16, 16, 32, 4, 4, true, false);
			img.copyRect(8, 16, 16, 32, 4, 4, true, false);
			img.copyRect(0, 20, 24, 32, 4, 12, true, false);
			img.copyRect(4, 20, 16, 32, 4, 12, true, false);
			img.copyRect(8, 20, 8, 32, 4, 12, true, false);
			img.copyRect(12, 20, 16, 32, 4, 12, true, false);
			img.copyRect(44, 16, -8, 32, 4, 4, true, false);
			img.copyRect(48, 16, -8, 32, 4, 4, true, false);
			img.copyRect(40, 20, 0, 32, 4, 12, true, false);
			img.copyRect(44, 20, -8, 32, 4, 12, true, false);
			img.copyRect(48, 20, -16, 32, 4, 12, true, false);
			img.copyRect(52, 20, -8, 32, 4, 12, true, false);
			return img;
		}

		private void load() {
			String key = key();
			long now = System.currentTimeMillis();
			if (key.equals(loadedKey) || now - lastTry < 5000) return;
			lastTry = now;
			body = null;
			loadedKey = null;
			if (str("source").equals("username")) {
				String name = str("username").trim();
				if (!name.matches("[A-Za-z0-9_]{3,16}")) {
					status = "enter a valid Minecraft username";
					return;
				}
				status = "looking up " + name;
				Thread t = new Thread(() -> fetch(name, key), "Air Client skin lookup");
				t.setDaemon(true);
				t.start();
				return;
			}
			Path file = folder().resolve(str("file").trim()).normalize();
			try {
				Files.createDirectories(folder());
				if (!file.startsWith(folder()) || !Files.isRegularFile(file)) {
					status = "put the PNG into config/airclient/skins";
					return;
				}
				try (InputStream in = Files.newInputStream(file)) {
					install(NativeImage.read(in), null, key);
				}
			} catch (Exception e) {
				status = "could not read the PNG: " + e.getMessage();
			}
		}

		/** Mojang's public profile API: name -> id -> textures. Only the typed username is sent. */
		private void fetch(String name, String key) {
			try {
				HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
				HttpResponse<String> idRes = http.send(HttpRequest.newBuilder(URI.create("https://api.mojang.com/users/profiles/minecraft/" + name)).timeout(Duration.ofSeconds(10)).build(),
						HttpResponse.BodyHandlers.ofString());
				if (idRes.statusCode() != 200) {
					status = "no player called " + name;
					return;
				}
				String id = JsonParser.parseString(idRes.body()).getAsJsonObject().get("id").getAsString();
				HttpResponse<String> prof = http.send(HttpRequest.newBuilder(URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + id)).timeout(Duration.ofSeconds(10)).build(),
						HttpResponse.BodyHandlers.ofString());
				JsonObject textures = null;
				for (var el : JsonParser.parseString(prof.body()).getAsJsonObject().getAsJsonArray("properties")) {
					JsonObject o = el.getAsJsonObject();
					if (o.get("name").getAsString().equals("textures"))
						textures = JsonParser.parseString(new String(Base64.getDecoder().decode(o.get("value").getAsString()), StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("textures");
				}
				if (textures == null || !textures.has("SKIN")) {
					status = name + " has no custom skin";
					return;
				}
				JsonObject skin = textures.getAsJsonObject("SKIN");
				String url = skin.get("url").getAsString();
				if (!url.startsWith("http://textures.minecraft.net/") && !url.startsWith("https://textures.minecraft.net/")) {
					status = "unexpected skin address";
					return;
				}
				boolean slim = skin.has("metadata") && skin.getAsJsonObject("metadata").has("model") && skin.getAsJsonObject("metadata").get("model").getAsString().equals("slim");
				HttpResponse<byte[]> png = http.send(HttpRequest.newBuilder(URI.create(url.replace("http://", "https://"))).timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofByteArray());
				install(NativeImage.read(png.body()), slim ? PlayerModelType.SLIM : PlayerModelType.WIDE, key);
			} catch (Exception e) {
				status = "lookup failed: " + e.getMessage();
			}
		}

		/** The skin to show for the local player, or null to keep the real one. */
		PlayerSkin apply(PlayerSkin skin) {
			load();
			if (body == null) return null;
			PlayerModelType type = switch (str("model")) {
				case "slim" -> PlayerModelType.SLIM;
				case "wide" -> PlayerModelType.WIDE;
				default -> model != null ? model : skin.model();
			};
			return new PlayerSkin(body, skin.cape(), skin.elytra(), type, skin.secure());
		}
	}

	/** Cape first, then the changed skin; null keeps what the game had. */
	public static PlayerSkin skin(AbstractClientPlayer player, PlayerSkin skin) {
		PlayerSkin withCape = Capes.apply(player, skin);
		PlayerSkin base = withCape != null ? withCape : skin;
		if (AirClient.modules() != null && skin != null && player == mc.player) {
			SkinChanger m = AirClient.modules().get(SkinChanger.class);
			if (m.enabled()) {
				PlayerSkin changed = m.apply(base);
				if (changed != null) return changed;
			}
		}
		return withCape;
	}

	// ───────── Menu Sounds ─────────
	public static final class MenuSounds extends Module {
		public int played;

		private void play(SoundEvent sound, float pitch) {
			played++;
			mc.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, f("volume")));
		}

		void event(String what) {
			String set = str("style");
			switch (set) {
				case "bell" -> {
					SoundEvent bell = SoundEvents.NOTE_BLOCK_BELL.value();
					switch (what) {
						case "open" -> play(bell, 1.2f);
						case "close" -> play(bell, 0.9f);
						case "on" -> play(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.5f);
						default -> play(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0f);
					}
				}
				case "click" -> play(SoundEvents.UI_BUTTON_CLICK.value(), switch (what) {
					case "open" -> 1.2f;
					case "close" -> 0.9f;
					case "on" -> 1.4f;
					default -> 1.0f;
				});
				default -> {
					switch (what) {
						case "open" -> play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.3f);
						case "close" -> play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.9f);
						case "on" -> play(SoundEvents.NOTE_BLOCK_PLING.value(), 1.6f);
						default -> play(SoundEvents.NOTE_BLOCK_PLING.value(), 1.1f);
					}
				}
			}
		}
	}

	/** open, close, on, off */
	public static void menuSound(String what) {
		if (AirClient.modules() == null) return;
		MenuSounds m = AirClient.modules().get(MenuSounds.class);
		if (m.enabled()) m.event(what);
	}

	// ───────── Enchant Glint ─────────
	public static final class EnchantGlint extends Module {
		public static final List<String> COLORS = List.of("purple", "red", "blue", "green", "gold", "white", "rainbow");
		private Double speedBefore, strengthBefore;

		public static List<String> packIds() {
			return COLORS.stream().map(c -> "glint_" + c).toList();
		}

		private void select() {
			String color = str("color");
			String want = enabled() && COLORS.contains(color) ? "airclient:glint_" + color : null;
			var repo = mc.getResourcePackRepository();
			repo.reload();
			boolean changed = false;
			for (String id : packIds()) {
				String full = "airclient:" + id;
				if (!full.equals(want) && repo.getSelectedIds().contains(full)) changed |= repo.removePack(full);
			}
			if (want != null && !repo.getSelectedIds().contains(want)) {
				if (repo.getAvailableIds().contains(want)) changed |= repo.addPack(want);
				else System.err.println("[AirClient] glint pack " + want + " is not available");
			}
			// no reload while the game is closing: it races with the shutdown of the font engine
			if (changed && !gg.airclient.AirClient.stopping()) mc.options.updateResourcePacks(repo);
		}

		private void options() {
			mc.options.glintSpeed().set(num("speed"));
			mc.options.glintStrength().set(num("strength"));
		}

		@Override
		protected void onEnable() {
			speedBefore = mc.options.glintSpeed().get();
			strengthBefore = mc.options.glintStrength().get();
			options();
			select();
		}

		@Override
		protected void onSettingsChanged() {
			if (!enabled()) return;
			options();
			select();
		}

		@Override
		protected void onDisable() {
			if (speedBefore != null) mc.options.glintSpeed().set(speedBefore);
			if (strengthBefore != null) mc.options.glintStrength().set(strengthBefore);
			speedBefore = strengthBefore = null;
			select();
		}

		public boolean packActive() {
			return mc.getResourcePackRepository().getSelectedIds().contains("airclient:glint_" + str("color"));
		}
	}
}
