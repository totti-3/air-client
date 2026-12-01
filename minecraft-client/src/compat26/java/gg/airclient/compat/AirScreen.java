package gg.airclient.compat;

import gg.airclient.gfx.Draw;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Screen base for 26.x: maps the input and render callbacks of the game to version-neutral hooks. */
public abstract class AirScreen extends Screen {
	private final DrawImpl draw = new DrawImpl();

	protected AirScreen(String title) {
		super(Component.literal(title));
	}

	protected abstract void draw(Draw d, int mouseX, int mouseY, float delta);

	protected boolean mouseDown(double x, double y, int button) {
		return false;
	}

	protected boolean mouseUp(double x, double y, int button) {
		return false;
	}

	protected boolean mouseDrag(double x, double y, int button, double dx, double dy) {
		return false;
	}

	protected boolean scroll(double x, double y, double amount) {
		return false;
	}

	/** @return true when the key was consumed */
	protected boolean key(int key, int modifiers) {
		return false;
	}

	protected boolean typed(String text) {
		return false;
	}

	protected boolean dimWorld() {
		return true;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		draw(draw.with(g), mouseX, mouseY, delta);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (dimWorld()) g.fill(0, 0, this.width, this.height, 0x8C090B10);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		return mouseDown(e.x(), e.y(), Keys.mouse(e.button()));
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		return mouseUp(e.x(), e.y(), Keys.mouse(e.button()));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		return mouseDrag(e.x(), e.y(), Keys.mouse(e.button()), dx, dy);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		return scroll(x, y, vertical);
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (key(Keys.fromNative(e.key()), e.modifiers())) return true;
		return super.keyPressed(e);
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		return typed(e.codepointAsString());
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
