package gg.airclient.gfx;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * A drawing surface that writes all plain text in Air Client's own UI fonts (Inter, and Montserrat
 * SemiBold for text starting with the bold code "§l") instead of the blocky game font. Everything
 * else passes straight through, so existing menu code gets the new look without changes.
 */
public final class UiFont implements Draw {
	public static final String REGULAR = "airclient:ui", BOLD = "airclient:ui_bold";
	private final Draw d;
	/** Self-test: fills and texts drawn through UiFont surfaces (the menu) since the last reset. */
	public static int fills, texts;

	private UiFont(Draw d) {
		this.d = d;
	}

	@Override
	public Draw unwrap() {
		return d.unwrap();
	}

	public static Draw wrap(Draw d) {
		return d instanceof UiFont ? d : new UiFont(d);
	}

	private static boolean bold(String s) {
		return s.startsWith("§l");
	}

	private static String strip(String s) {
		return bold(s) ? s.substring(2) : s;
	}

	@Override
	public void text(String s, int x, int y, int argb, boolean shadow) {
		if (s == null || s.isEmpty()) return;
		texts++;
		d.text(strip(s), bold(s) ? BOLD : REGULAR, x, y, argb, false);
	}

	@Override
	public int textWidth(String s) {
		if (s == null || s.isEmpty()) return 0;
		return d.textWidth(strip(s), bold(s) ? BOLD : REGULAR);
	}

	@Override
	public void text(String s, String font, int x, int y, int argb, boolean shadow) {
		d.text(s, font, x, y, argb, shadow);
	}

	@Override
	public int textWidth(String s, String font) {
		return d.textWidth(s, font);
	}

	@Override
	public int width() {
		return d.width();
	}

	@Override
	public int height() {
		return d.height();
	}

	@Override
	public void fill(int x1, int y1, int x2, int y2, int argb) {
		fills++;
		d.fill(x1, y1, x2, y2, argb);
	}

	@Override
	public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) {
		d.gradient(x1, y1, x2, y2, top, bottom);
	}

	@Override
	public void item(ItemStack stack, int x, int y) {
		d.item(stack, x, y);
	}

	@Override
	public void itemOverlay(ItemStack stack, int x, int y) {
		d.itemOverlay(stack, x, y);
	}

	@Override
	public void sprite(Identifier sprite, int x, int y, int w, int h) {
		d.sprite(sprite, x, y, w, h);
	}

	@Override
	public void texture(Identifier texture, int x, int y, int w, int h) {
		d.texture(texture, x, y, w, h);
	}

	@Override
	public void push() {
		d.push();
	}

	@Override
	public void pop() {
		d.pop();
	}

	@Override
	public void translate(float x, float y) {
		d.translate(x, y);
	}

	@Override
	public void scale(float sx, float sy) {
		d.scale(sx, sy);
	}

	@Override
	public void rotate(float radians) {
		d.rotate(radians);
	}

	@Override
	public void scissor(int x1, int y1, int x2, int y2) {
		d.scissor(x1, y1, x2, y2);
	}

	@Override
	public void endScissor() {
		d.endScissor();
	}
}
