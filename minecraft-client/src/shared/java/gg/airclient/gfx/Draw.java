package gg.airclient.gfx;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * Version-neutral 2D drawing surface. Each supported Minecraft version provides
 * one implementation in its compat layer; everything else in Air Client draws
 * through this interface only.
 */
public interface Draw {
	int width();

	int height();

	void fill(int x1, int y1, int x2, int y2, int argb);

	void gradient(int x1, int y1, int x2, int y2, int top, int bottom);

	void text(String s, int x, int y, int argb, boolean shadow);

	int textWidth(String s);

	/** Text in a font from a resource id such as "airclient:lyrics_inter"; null or empty = the game font. */
	default void text(String s, String font, int x, int y, int argb, boolean shadow) {
		text(s, x, y, argb, shadow);
	}

	default int textWidth(String s, String font) {
		return textWidth(s);
	}

	void item(ItemStack stack, int x, int y);

	void itemOverlay(ItemStack stack, int x, int y);

	/** A sprite from the GUI atlas (e.g. mob effect icons). */
	void sprite(Identifier sprite, int x, int y, int w, int h);

	/** A whole registered texture stretched to the rectangle. */
	void texture(Identifier texture, int x, int y, int w, int h);

	void push();

	void pop();

	void translate(float x, float y);

	void scale(float sx, float sy);

	void rotate(float radians);

	void scissor(int x1, int y1, int x2, int y2);

	void endScissor();

	default void rect(int x, int y, int w, int h, int argb) {
		fill(x, y, x + w, y + h, argb);
	}

	default void outline(int x, int y, int w, int h, int argb) {
		fill(x, y, x + w, y + 1, argb);
		fill(x, y + h - 1, x + w, y + h, argb);
		fill(x, y + 1, x + 1, y + h - 1, argb);
		fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
	}

	/** The surface this one wraps (itself unless it is a wrapper such as UiFont). */
	default Draw unwrap() {
		return this;
	}

	default void centered(String s, int cx, int y, int argb, boolean shadow) {
		text(s, cx - textWidth(s) / 2, y, argb, shadow);
	}
}
