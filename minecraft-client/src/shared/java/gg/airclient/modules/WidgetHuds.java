package gg.airclient.modules;

import com.mojang.blaze3d.platform.NativeImage;
import gg.airclient.AirClient;
import gg.airclient.compat.Compat;
import gg.airclient.core.HudModule;
import gg.airclient.gfx.Colors;
import gg.airclient.gfx.Draw;
import gg.airclient.gfx.Ui;
import gg.airclient.track.Clicks;
import gg.airclient.track.Combat;
import gg.airclient.track.Frames;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** HUD elements with custom drawing. */
public final class WidgetHuds {
	private WidgetHuds() {
	}

	public static final class Cps extends HudModule {
		private String text = "";

		@Override
		protected void measure(Draw d, int[] size) {
			int l = Clicks.cps(0), r = Clicks.cps(1);
			boolean sl = bool("left"), sr = bool("right");
			String both = sl && sr ? l + " | " + r : sl ? String.valueOf(l) : String.valueOf(r);
			text = switch (str("format")) {
				case "L | R" -> both;
				case "CPS: L" -> "CPS: " + both;
				default -> both + " CPS";
			};
			size[0] = labelWidth(d, text);
			size[1] = 8;
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			long since = System.currentTimeMillis() - Math.max(Clicks.lastPress[0], Clicks.lastPress[1]);
			if (bool("pulse") && since < 140) {
				float t = since / 140f;
				int pad = i("padding");
				Ui.round(d, -pad, -pad, w + pad * 2, h + pad * 2, i("radius"), Colors.alpha(color("accentColor"), 0.35f * (1f - t) * opacity));
			}
			label(d, text, 0, 0);
		}
	}

	public static final class Keystrokes extends HudModule {
		private final float[] anim = new float[9];

		private int key() {
			return switch (str("layout")) {
				case "compact" -> 16;
				case "wide" -> 22;
				default -> 19;
			};
		}

		@Override
		protected void measure(Draw d, int[] size) {
			int k = key(), gap = 2;
			int rows = 2 + (bool("mouse") ? 1 : 0);
			int h = rows * k + (rows - 1) * gap;
			if (bool("space")) h += gap + Math.max(9, k / 2);
			if (bool("sprint")) h += gap + Math.max(9, k / 2);
			size[0] = k * 3 + gap * 2;
			size[1] = h;
		}

		private void keyBox(Draw d, int idx, int x, int y, int w, int h, String name, boolean down, String sub) {
			float fade = Math.max(1f, f("fadeMs")) / 1000f;
			anim[idx] = down ? 1f : Math.max(0f, anim[idx] - Frames.dt / fade);
			int bg = Colors.lerp(color("bgColor"), color("pressedColor"), anim[idx]);
			int fg = Colors.lerp(textColor(), color("pressedText"), anim[idx]);
			Ui.round(d, x, y, w, h, Math.min(i("radius"), 4), Colors.alpha(bg, opacity));
			if (bool("border")) Ui.roundOutline(d, x, y, w, h, Math.min(i("radius"), 4), Colors.alpha(color("borderColor"), opacity));
			if (sub != null && h >= 16) {
				d.centered(styled(name), x + w / 2, y + h / 2 - 8, Colors.alpha(fg, opacity), false);
				d.push();
				d.translate(x + w / 2f, y + h / 2f + 2);
				d.scale(0.6f, 0.6f);
				d.centered(sub, 0, 0, Colors.alpha(fg, opacity * 0.8f), false);
				d.pop();
			} else {
				d.centered(styled(name), x + w / 2, y + (h - 8) / 2, Colors.alpha(fg, opacity), bool("shadow") && anim[idx] < 0.5f);
			}
		}

		private static String shortName(KeyMapping k) {
			String s = k.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
			return s.length() > 3 ? s.substring(0, 3) : s;
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			int k = key(), gap = 2, y = 0;
			var o = mc.options;
			keyBox(d, 0, k + gap, y, k, k, shortName(o.keyUp), o.keyUp.isDown(), null);
			y += k + gap;
			keyBox(d, 1, 0, y, k, k, shortName(o.keyLeft), o.keyLeft.isDown(), null);
			keyBox(d, 2, k + gap, y, k, k, shortName(o.keyDown), o.keyDown.isDown(), null);
			keyBox(d, 3, (k + gap) * 2, y, k, k, shortName(o.keyRight), o.keyRight.isDown(), null);
			y += k + gap;
			if (bool("mouse")) {
				int half = (w - gap) / 2;
				boolean cps = bool("mouseCps");
				keyBox(d, 4, 0, y, half, k, "LMB", Clicks.down[0], cps ? Clicks.cps(0) + " CPS" : null);
				keyBox(d, 5, half + gap, y, w - half - gap, k, "RMB", Clicks.down[1], cps ? Clicks.cps(1) + " CPS" : null);
				y += k + gap;
			}
			int bar = Math.max(9, k / 2);
			if (bool("space")) {
				float fade = Math.max(1f, f("fadeMs")) / 1000f;
				anim[6] = o.keyJump.isDown() ? 1f : Math.max(0f, anim[6] - Frames.dt / fade);
				Ui.round(d, 0, y, w, bar, Math.min(i("radius"), 4), Colors.alpha(Colors.lerp(color("bgColor"), color("pressedColor"), anim[6]), opacity));
				Ui.round(d, w / 4, y + bar / 2 - 1, w / 2, 2, 1, Colors.alpha(Colors.lerp(textColor(), color("pressedText"), anim[6]), opacity));
				y += bar + gap;
			}
			if (bool("sprint")) {
				boolean sprinting = mc.player != null && mc.player.isSprinting();
				keyBox(d, 7, 0, y, w, bar, sprinting ? "SPRINTING" : "SPRINT", sprinting, null);
			}
		}

		@Override
		protected boolean ownBackground() {
			return true;
		}
	}

	/** Base for "icon + number" counters. */
	public abstract static class ItemHud extends HudModule {
		protected ItemStack icon = ItemStack.EMPTY;
		protected String text = "";
		protected int tint;
		protected boolean visible = true;

		protected abstract void compute();

		@Override
		protected boolean hasContent() {
			tint = 0;
			visible = true;
			if (mc.player == null) return false;
			compute();
			return visible;
		}

		@Override
		protected void measure(Draw d, int[] size) {
			if (text.isEmpty()) text = "0";
			boolean showIcon = bool("icon") && !icon.isEmpty();
			size[0] = (showIcon ? 18 : 0) + labelWidth(d, text);
			size[1] = showIcon ? 16 : 8;
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			boolean showIcon = bool("icon") && !icon.isEmpty();
			if (showIcon) d.item(icon, 0, 0);
			if (tint != 0) label(d, text, showIcon ? 18 : 0, showIcon ? 4 : 0, tint);
			else label(d, text, showIcon ? 18 : 0, showIcon ? 4 : 0);
		}
	}

	public static final class ArrowCounter extends ItemHud {
		// created on first use: item stacks cannot exist before the registries are bound
		private ItemStack lazy;

		private ItemStack icon() {
			if (lazy == null) lazy = new ItemStack(Items.ARROW);
			return lazy;
		}

		@Override
		protected void compute() {
			icon = icon();
			text = String.valueOf(Game.count(s -> s.is(Items.ARROW) || s.is(Items.SPECTRAL_ARROW) || s.is(Items.TIPPED_ARROW)));
			if (bool("onlyWithBow")) {
				ItemStack m = mc.player.getMainHandItem(), o = mc.player.getOffhandItem();
				visible = m.is(Items.BOW) || m.is(Items.CROSSBOW) || o.is(Items.BOW) || o.is(Items.CROSSBOW);
			}
		}
	}

	public static final class TotemCounter extends ItemHud {
		// created on first use: item stacks cannot exist before the registries are bound
		private ItemStack lazy;

		private ItemStack icon() {
			if (lazy == null) lazy = new ItemStack(Items.TOTEM_OF_UNDYING);
			return lazy;
		}

		@Override
		protected void compute() {
			icon = icon();
			int n = Game.count(s -> s.is(Items.TOTEM_OF_UNDYING));
			text = String.valueOf(n);
			if (n == 0) {
				tint = Colors.DANGER;
				visible = !bool("hideAtZero");
			}
		}
	}

	public static final class FireworkCounter extends ItemHud {
		// created on first use: item stacks cannot exist before the registries are bound
		private ItemStack lazy;

		private ItemStack icon() {
			if (lazy == null) lazy = new ItemStack(Items.FIREWORK_ROCKET);
			return lazy;
		}

		@Override
		protected void compute() {
			icon = icon();
			text = String.valueOf(Game.count(s -> s.is(Items.FIREWORK_ROCKET)));
			if (bool("onlyWithElytra")) visible = mc.player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA);
		}
	}

	public static final class BlockCounter extends ItemHud {
		// created on first use: item stacks cannot exist before the registries are bound
		private ItemStack lazy;

		private ItemStack fallback() {
			if (lazy == null) lazy = new ItemStack(Items.STONE);
			return lazy;
		}

		@Override
		protected void compute() {
			ItemStack held = mc.player.getMainHandItem();
			if (!(held.getItem() instanceof BlockItem)) held = mc.player.getOffhandItem();
			boolean holding = held.getItem() instanceof BlockItem;
			int n;
			if (str("count").equals("all blocks")) {
				n = Game.count(s -> s.getItem() instanceof BlockItem);
				icon = holding ? held : fallback();
			} else {
				final ItemStack h = held;
				n = holding ? Game.count(s -> s.is(h.getItem())) : 0;
				icon = holding ? held : fallback();
				visible = holding;
			}
			text = str("format").replace("{n}", String.valueOf(n));
			if (n <= i("warnBelow")) tint = n == 0 ? Colors.DANGER : 0xFFFFD166;
		}
	}

	public static final class Durability extends ItemHud {
		@Override
		protected void compute() {
			ItemStack held = mc.player.getMainHandItem();
			if (!held.isDamageableItem()) {
				visible = false;
				icon = ItemStack.EMPTY;
				text = "";
				return;
			}
			icon = held;
			int max = held.getMaxDamage(), left = max - held.getDamageValue();
			float pct = max == 0 ? 1f : left / (float) max;
			text = str("format").equals("percent") ? Math.round(pct * 100) + "%" : left + "/" + max;
			if (pct * 100 <= num("warnBelow")) tint = Colors.DANGER;
		}

		@Override
		protected void measure(Draw d, int[] size) {
			if (text.isEmpty()) text = "100%";
			super.measure(d, size);
		}
	}

	public static final class ItemCounter extends ItemHud {
		@Override
		protected void compute() {
			ItemStack held = mc.player.getMainHandItem();
			if (held.isEmpty()) {
				visible = false;
				icon = ItemStack.EMPTY;
				text = "";
				return;
			}
			icon = held;
			text = String.valueOf(Game.count(s -> s.is(held.getItem())));
		}
	}

	public static final class ArmorStatus extends HudModule {
		private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		private final List<ItemStack> items = new ArrayList<>();
		private final List<String> labels = new ArrayList<>();
		private int labelW;

		private String label(ItemStack s) {
			String out = "";
			if (s.isDamageableItem()) {
				int max = s.getMaxDamage(), left = max - s.getDamageValue();
				out = switch (str("durability")) {
					case "percent" -> Math.round(100f * left / Math.max(1, max)) + "%";
					case "value" -> String.valueOf(left);
					default -> "";
				};
			} else if (s.getCount() > 1) {
				out = "x" + s.getCount();
			}
			if (bool("names")) out = out.isEmpty() ? s.getHoverName().getString() : s.getHoverName().getString() + " " + out;
			return out;
		}

		private static int durabilityColor(ItemStack s) {
			if (!s.isDamageableItem()) return 0xFFFFFFFF;
			float pct = 1f - s.getDamageValue() / (float) Math.max(1, s.getMaxDamage());
			return pct > 0.6f ? Colors.OK : pct > 0.25f ? 0xFFFFD166 : Colors.DANGER;
		}

		@Override
		protected boolean hasContent() {
			items.clear();
			labels.clear();
			if (mc.player == null) return false;
			for (EquipmentSlot slot : ARMOR) {
				ItemStack s = mc.player.getItemBySlot(slot);
				if (!s.isEmpty()) items.add(s);
			}
			if (bool("heldItems")) {
				if (!mc.player.getMainHandItem().isEmpty()) items.add(mc.player.getMainHandItem());
				if (!mc.player.getOffhandItem().isEmpty()) items.add(mc.player.getOffhandItem());
			}
			return !items.isEmpty();
		}

		@Override
		protected void measure(Draw d, int[] size) {
			if (items.isEmpty()) {
				items.add(new ItemStack(Items.DIAMOND_HELMET));
				items.add(new ItemStack(Items.DIAMOND_CHESTPLATE));
			}
			labelW = 0;
			labels.clear();
			for (ItemStack s : items) {
				String l = label(s);
				labels.add(l);
				labelW = Math.max(labelW, labelWidth(d, l));
			}
			boolean bar = str("durability").equals("bar");
			if (str("layout").equals("horizontal")) {
				int cell = Math.max(18, labelW + 2);
				size[0] = items.size() * cell;
				size[1] = 16 + (labelW > 0 ? 10 : 0) + (bar ? 4 : 0);
			} else {
				size[0] = 16 + (labelW > 0 ? labelW + 3 : 0) + (bar ? 30 : 0);
				size[1] = items.size() * 17 - 1;
			}
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			boolean horizontal = str("layout").equals("horizontal");
			boolean bar = str("durability").equals("bar");
			int cell = Math.max(18, labelW + 2);
			for (int idx = 0; idx < items.size(); idx++) {
				ItemStack s = items.get(idx);
				int col = bool("durabilityColors") ? durabilityColor(s) : textColor();
				float pct = s.isDamageableItem() ? 1f - s.getDamageValue() / (float) Math.max(1, s.getMaxDamage()) : 1f;
				if (horizontal) {
					int x = idx * cell;
					d.item(s, x + (cell - 16) / 2, 0);
					int y = 17;
					if (bar && s.isDamageableItem()) {
						Ui.hbar(d, x + 1, y, cell - 2, 2, pct, Colors.alpha(0x60000000, opacity), Colors.alpha(col, opacity));
						y += 4;
					}
					if (!labels.get(idx).isEmpty()) label(d, labels.get(idx), x + (cell - labelWidth(d, labels.get(idx))) / 2, y, col);
				} else {
					int y = idx * 17;
					d.item(s, 0, y);
					int x = 19;
					if (!labels.get(idx).isEmpty()) label(d, labels.get(idx), x, y + 4, col);
					if (bar && s.isDamageableItem()) Ui.hbar(d, w - 28, y + 7, 28, 2, pct, Colors.alpha(0x60000000, opacity), Colors.alpha(col, opacity));
				}
			}
		}
	}

	public static final class PotionEffects extends HudModule {
		private final List<MobEffectInstance> effects = new ArrayList<>();

		private static String duration(MobEffectInstance e) {
			if (e.isInfiniteDuration()) return "∞";
			int s = e.getDuration() / 20;
			return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
		}

		private static String name(MobEffectInstance e) {
			String n = e.getEffect().value().getDisplayName().getString();
			int amp = e.getAmplifier();
			return amp > 0 && amp < 10 ? n + " " + new String[]{"", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"}[amp] : n;
		}

		@Override
		protected boolean hasContent() {
			effects.clear();
			if (mc.player == null) return false;
			effects.addAll(mc.player.getActiveEffects());
			switch (str("order")) {
				case "duration" -> effects.sort(Comparator.comparingInt(e -> e.isInfiniteDuration() ? Integer.MAX_VALUE : e.getDuration()));
				case "name" -> effects.sort(Comparator.comparing(PotionEffects::name));
				default -> {
				}
			}
			return !effects.isEmpty();
		}

		@Override
		protected void measure(Draw d, int[] size) {
			boolean icons = bool("icons"), names = bool("names");
			if (effects.isEmpty()) {
				size[0] = (icons ? 20 : 0) + labelWidth(d, names ? "Speed II" : "1:30");
				size[1] = names ? 18 : 10;
				return;
			}
			int w = 0;
			for (MobEffectInstance e : effects) w = Math.max(w, names ? Math.max(labelWidth(d, name(e)), labelWidth(d, duration(e))) : labelWidth(d, duration(e)));
			int row = names || icons ? 20 : 10;
			size[0] = (icons ? 20 : 0) + w;
			size[1] = effects.size() * row - 2;
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			boolean icons = bool("icons"), names = bool("names");
			if (effects.isEmpty()) {
				label(d, names ? "Speed II" : "1:30", icons ? 20 : 0, 0);
				if (names) label(d, "1:30", icons ? 20 : 0, 10, color("accentColor"));
				return;
			}
			int row = names || icons ? 20 : 10;
			int y = 0;
			for (MobEffectInstance e : effects) {
				boolean expiring = !e.isInfiniteDuration() && e.getDuration() < 200;
				boolean blinkOff = bool("blink") && expiring && (System.currentTimeMillis() / 250) % 2 == 0;
				if (icons) d.sprite(Compat.effectSprite(e.getEffect()), 0, y, 18, 18);
				int x = icons ? 20 : 0;
				int timeColor = expiring ? Colors.DANGER : color("accentColor");
				if (names) {
					label(d, name(e), x, y);
					if (!blinkOff) label(d, duration(e), x, y + 10, timeColor);
				} else if (!blinkOff) {
					label(d, duration(e), x, y + (icons ? 5 : 0), timeColor);
				}
				y += row;
			}
		}
	}

	public static final class TargetHud extends HudModule {
		private LivingEntity target;
		private float shown = 1f;
		private float trail = 1f;

		@Override
		protected boolean hasContent() {
			LivingEntity t = Combat.target;
			boolean fresh = t != null && !t.isRemoved() && System.currentTimeMillis() - Combat.targetAt < (long) (num("holdSeconds") * 1000);
			if (!fresh && mc.crosshairPickEntity instanceof LivingEntity le && Combat.target == le) fresh = true;
			target = fresh ? t : null;
			return target != null;
		}

		@Override
		protected void measure(Draw d, int[] size) {
			size[0] = 120;
			size[1] = 30;
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			LivingEntity t = target;
			String name = t != null ? t.getName().getString() : mc.player != null ? mc.player.getName().getString() : "Target";
			float hp = t != null ? t.getHealth() : 14f;
			float max = t != null ? Math.max(1f, t.getMaxHealth()) : 20f;
			float frac = Math.max(0f, Math.min(1f, hp / max));
			if (bool("animateBar")) {
				shown = Ui.approach(shown, frac, 14f, Frames.dt);
				trail = trail < shown ? shown : Ui.approach(trail, shown, 3.5f, Frames.dt);
			} else {
				shown = frac;
				trail = frac;
			}
			int x = 0;
			if (bool("showHead")) {
				AbstractClientPlayer face = t instanceof AbstractClientPlayer p ? p : t == null ? mc.player : null;
				if (face != null) {
					Compat.face(d, face.getSkin(), 0, 0, 30);
					x = 34;
				}
			}
			label(d, Ui.trim(d, name, w - x), x, 0);
			StringBuilder info = new StringBuilder(String.format(Locale.ROOT, "%.1f HP", hp));
			if (bool("showArmor") && t != null && t.getArmorValue() > 0) info.append("  ").append(t.getArmorValue()).append(" armor");
			if (bool("showDistance") && t != null && mc.player != null) info.append(String.format(Locale.ROOT, "  %.1fm", mc.player.distanceTo(t)));
			label(d, info.toString(), x, 10, Colors.MUTED);
			int bw = w - x, by = 22;
			int fg = Colors.lerp(color("barLowColor"), color("barColor"), Math.min(1f, frac * 1.6f));
			Ui.round(d, x, by, bw, 6, 3, Colors.alpha(0x70000000, opacity));
			if (trail > shown) Ui.round(d, x, by, Math.max(2, Math.round(bw * trail)), 6, 3, Colors.alpha(0xB0FFFFFF, opacity));
			if (shown > 0.01f) Ui.round(d, x, by, Math.max(2, Math.round(bw * shown)), 6, 3, Colors.alpha(fg, opacity));
			float absorb = t != null ? t.getAbsorptionAmount() : 0f;
			if (absorb > 0f) Ui.round(d, x, by - 2, Math.round(bw * Math.min(1f, absorb / max)), 2, 1, Colors.alpha(0xFFFFD166, opacity));
		}
	}

	public static final class InventoryHud extends HudModule {
		@Override
		protected boolean hasContent() {
			if (mc.player == null) return false;
			if (!bool("hideEmpty")) return true;
			for (int s = 9; s < 36; s++) if (!mc.player.getInventory().getItem(s).isEmpty()) return true;
			return false;
		}

		@Override
		protected void measure(Draw d, int[] size) {
			size[0] = 9 * 18 - 2;
			size[1] = 3 * 18 - 2;
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			int slot = Colors.alpha(0xFFFFFFFF, f("slotAlpha") * 0.25f * opacity);
			for (int r = 0; r < 3; r++) {
				for (int c = 0; c < 9; c++) {
					int x = c * 18, y = r * 18;
					Ui.round(d, x, y, 16, 16, 2, slot);
					if (mc.player == null) continue;
					ItemStack s = mc.player.getInventory().getItem(9 + r * 9 + c);
					if (s.isEmpty()) continue;
					d.item(s, x, y);
					d.itemOverlay(s, x, y);
				}
			}
		}
	}

	public static final class Compass extends HudModule {
		private static final String[] MARKS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

		@Override
		protected void measure(Draw d, int[] size) {
			size[0] = i("width");
			size[1] = 14;
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			float yaw = Game.yaw360();
			float pxPerDeg = w / 180f;
			int accent = Colors.alpha(color("accentColor"), opacity);
			for (int deg = 0; deg < 360; deg += 15) {
				float diff = ((deg - yaw + 540f) % 360f) - 180f;
				if (Math.abs(diff) > 90f) continue;
				int x = Math.round(w / 2f + diff * pxPerDeg);
				float edge = 1f - Math.abs(diff) / 90f;
				float a = Math.min(1f, edge * 2.2f) * opacity;
				if (deg % 45 == 0) {
					String m = MARKS[deg / 45];
					boolean cardinal = deg % 90 == 0;
					int tw = d.textWidth(m);
					if (x - tw / 2 >= 0 && x + tw / 2 <= w) d.text(styled(m), x - tw / 2, 0, Colors.alpha(cardinal ? color("accentColor") : textColor(), a), bool("shadow"));
				} else if (bool("degrees") && x >= 0 && x < w) {
					d.fill(x, 3, x + 1, 7, Colors.alpha(textColor(), a * 0.5f));
				}
			}
			d.fill(w / 2, 10, w / 2 + 1, 14, accent);
			d.fill(w / 2 - 1, 13, w / 2 + 2, 14, accent);
		}
	}

	public static final class CustomImage extends HudModule {
		private static final Identifier TEX = Identifier.fromNamespaceAndPath("airclient", "custom_image");
		private String loadedFile;
		private boolean ok;
		private long lastTry;

		private void load() {
			String file = str("file").trim();
			long now = System.currentTimeMillis();
			if (file.equals(loadedFile) && (ok || now - lastTry < 3000)) return;
			loadedFile = file;
			lastTry = now;
			ok = false;
			if (file.isEmpty() || file.contains("..") || file.contains("/") || file.contains("\\")) return;
			Path p = AirClient.config().dir().resolve("images").resolve(file);
			try {
				Files.createDirectories(p.getParent());
				if (!Files.isRegularFile(p)) return;
				try (InputStream in = Files.newInputStream(p)) {
					NativeImage img = NativeImage.read(in);
					mc.getTextureManager().register(TEX, new DynamicTexture(() -> "airclient custom image", img));
					ok = true;
				}
			} catch (java.io.IOException | RuntimeException e) {
				System.err.println("[AirClient] custom image " + file + " could not be loaded: " + e.getMessage());
			}
		}

		@Override
		protected void onSettingsChanged() {
			loadedFile = null;
		}

		@Override
		protected boolean hasContent() {
			load();
			return ok;
		}

		@Override
		protected void measure(Draw d, int[] size) {
			size[0] = i("width");
			size[1] = i("height");
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			if (ok) {
				d.texture(TEX, 0, 0, w, h);
			} else {
				d.outline(0, 0, w, h, Colors.alpha(Colors.MUTED, opacity));
				String hint = "images/" + str("file");
				d.push();
				d.translate(w / 2f, h / 2f - 2);
				d.scale(0.6f, 0.6f);
				d.centered(hint, 0, 0, Colors.alpha(Colors.MUTED, opacity), false);
				d.pop();
			}
		}
	}

	public static final class PerformanceMonitor extends HudModule {
		@Override
		protected void measure(Draw d, int[] size) {
			size[0] = 116;
			size[1] = 44;
		}

		@Override
		protected void draw(Draw d, int w, int h) {
			float secs = f("seconds");
			float avg = Frames.avgFps(secs);
			label(d, String.format(Locale.ROOT, "%.0f FPS", Frames.avgFps(1f)), 0, 0, color("accentColor"));
			String right = bool("lows") ? String.format(Locale.ROOT, "1%%: %.0f", Frames.low1(secs)) : String.format(Locale.ROOT, "avg %.0f", avg);
			label(d, right, w - labelWidth(d, right), 0, Colors.MUTED);
			int gy = 11, gh = h - gy;
			d.fill(0, gy, w, gy + gh, Colors.alpha(0x40000000, opacity));
			long now = System.currentTimeMillis();
			long span = (long) (secs * 1000);
			// worst frame time per column, so spikes stay visible
			float[] cols = new float[w];
			float peak = 20f;
			for (int k = 0; k < Frames.count; k++) {
				int idx = (Frames.head - 1 - k + Frames.CAP) % Frames.CAP;
				long age = now - Frames.at[idx];
				if (age > span) break;
				int c = w - 1 - (int) (age * w / span);
				if (c < 0 || c >= w) continue;
				cols[c] = Math.max(cols[c], Frames.ms[idx]);
				peak = Math.max(peak, Frames.ms[idx]);
			}
			peak = Math.min(peak, 100f);
			int good = Colors.alpha(color("accentColor"), opacity * 0.85f);
			for (int c = 0; c < w; c++) {
				if (cols[c] <= 0) continue;
				int bar = Math.max(1, Math.round(Math.min(1f, cols[c] / peak) * gh));
				int col = cols[c] > 33.3f ? Colors.alpha(Colors.DANGER, opacity) : cols[c] > 16.7f ? Colors.alpha(0xFFFFD166, opacity) : good;
				d.fill(c, gy + gh - bar, c + 1, gy + gh, col);
			}
			// 60 FPS reference line
			int ref = Math.round(Math.min(1f, 16.7f / peak) * gh);
			d.fill(0, gy + gh - ref, w, gy + gh - ref + 1, Colors.alpha(0x50FFFFFF, opacity));
		}
	}
}
