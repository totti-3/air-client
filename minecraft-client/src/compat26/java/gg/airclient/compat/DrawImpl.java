package gg.airclient.compat;

import gg.airclient.gfx.Draw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** {@link Draw} on Minecraft 26.x. */
public final class DrawImpl implements Draw {
	GuiGraphicsExtractor g;
	// looked up on use: the font does not exist yet when the mod initialises
	private Font font;

	private Font font() {
		if (font == null) font = Minecraft.getInstance().font;
		return font;
	}

	public DrawImpl with(GuiGraphicsExtractor g) {
		this.g = g;
		return this;
	}

	@Override
	public int width() {
		return g.guiWidth();
	}

	@Override
	public int height() {
		return g.guiHeight();
	}

	@Override
	public void fill(int x1, int y1, int x2, int y2, int argb) {
		g.fill(x1, y1, x2, y2, argb);
	}

	@Override
	public void gradient(int x1, int y1, int x2, int y2, int top, int bottom) {
		g.fillGradient(x1, y1, x2, y2, top, bottom);
	}

	@Override
	public void text(String s, int x, int y, int argb, boolean shadow) {
		if ((argb >>> 24) < 4) return;
		g.text(font(), s, x, y, argb, shadow);
	}

	@Override
	public int textWidth(String s) {
		return font().width(s);
	}

	private static net.minecraft.network.chat.Component styled(String s, String fontId) {
		net.minecraft.network.chat.MutableComponent c = net.minecraft.network.chat.Component.literal(s);
		if (fontId == null || fontId.isEmpty()) return c;
		Identifier id = Identifier.tryParse(fontId);
		return id == null ? c : c.withStyle(st -> st.withFont(new net.minecraft.network.chat.FontDescription.Resource(id)));
	}

	@Override
	public void text(String s, String fontId, int x, int y, int argb, boolean shadow) {
		if ((argb >>> 24) < 4) return;
		g.text(font(), styled(s, fontId), x, y, argb, shadow);
	}

	@Override
	public int textWidth(String s, String fontId) {
		return font().width(styled(s, fontId));
	}

	@Override
	public void item(ItemStack stack, int x, int y) {
		g.item(stack, x, y);
	}

	@Override
	public void itemOverlay(ItemStack stack, int x, int y) {
		g.itemDecorations(font(), stack, x, y);
	}

	@Override
	public void sprite(Identifier sprite, int x, int y, int w, int h) {
		g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h);
	}

	@Override
	public void texture(Identifier texture, int x, int y, int w, int h) {
		g.blit(texture, x, y, x + w, y + h, 0f, 1f, 0f, 1f);
	}

	@Override
	public void push() {
		g.pose().pushMatrix();
	}

	@Override
	public void pop() {
		g.pose().popMatrix();
	}

	@Override
	public void translate(float x, float y) {
		g.pose().translate(x, y);
	}

	@Override
	public void scale(float sx, float sy) {
		g.pose().scale(sx, sy);
	}

	@Override
	public void rotate(float radians) {
		g.pose().rotate(radians);
	}

	@Override
	public void scissor(int x1, int y1, int x2, int y2) {
		g.enableScissor(x1, y1, x2, y2);
	}

	@Override
	public void endScissor() {
		g.disableScissor();
	}
}
