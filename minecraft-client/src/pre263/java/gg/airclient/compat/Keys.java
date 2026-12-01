package gg.airclient.compat;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;

/**
 * Keyboard and mouse codes. Air Client stores keybinds as GLFW key codes on
 * every version; up to 26.2 the game uses the same codes natively.
 */
public final class Keys {
	private Keys() {
	}

	public static boolean down(int glfwKey) {
		return glfwKey > 0 && InputConstants.isKeyDown(Minecraft.getInstance().getWindow(), glfwKey);
	}

	public static String displayName(int glfwKey) {
		return InputConstants.Type.KEYSYM.getOrCreate(glfwKey).getDisplayName().getString();
	}

	/** Native key code of an input event -> GLFW key code. */
	public static int fromNative(int key) {
		return key;
	}

	/** Native mouse button -> 0 left, 1 right, 2 middle. */
	public static int mouse(int button) {
		return button;
	}
}
