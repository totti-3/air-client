package gg.airclient.compat;

import com.mojang.blaze3d.platform.InputConstants;

/**
 * Keyboard and mouse codes. Air Client stores keybinds as GLFW key codes on
 * every version; Minecraft 26.3 switched to USB HID scancodes and 1-based
 * mouse buttons, so both directions are translated here.
 */
public final class Keys {
	private static final int[] TO_NATIVE = new int[400];
	private static final int[] TO_GLFW = new int[512];

	private static void map(int glfw, int scancode) {
		TO_NATIVE[glfw] = scancode;
		TO_GLFW[scancode] = glfw;
	}

	static {
		for (int i = 0; i < 26; i++) map(65 + i, 4 + i); // A-Z
		for (int i = 1; i <= 9; i++) map(48 + i, 29 + i); // 1-9
		map(48, 39); // 0
		map(257, 40); // enter
		map(256, 41); // escape
		map(259, 42); // backspace
		map(258, 43); // tab
		map(32, 44); // space
		map(45, 45); // -
		map(61, 46); // =
		map(91, 47); // [
		map(93, 48); // ]
		map(92, 49); // backslash
		map(59, 51); // ;
		map(39, 52); // apostrophe
		map(96, 53); // grave
		map(44, 54); // ,
		map(46, 55); // .
		map(47, 56); // /
		map(280, 57); // caps lock
		for (int i = 0; i < 12; i++) map(290 + i, 58 + i); // F1-F12
		map(283, 70); // print screen
		map(281, 71); // scroll lock
		map(284, 72); // pause
		map(260, 73); // insert
		map(268, 74); // home
		map(266, 75); // page up
		map(261, 76); // delete
		map(269, 77); // end
		map(267, 78); // page down
		map(262, 79); // right
		map(263, 80); // left
		map(264, 81); // down
		map(265, 82); // up
		map(282, 83); // num lock
		map(331, 84); // keypad /
		map(332, 85); // keypad *
		map(333, 86); // keypad -
		map(334, 87); // keypad +
		map(335, 88); // keypad enter
		for (int i = 1; i <= 9; i++) map(320 + i, 88 + i); // keypad 1-9
		map(320, 98); // keypad 0
		map(330, 99); // keypad .
		map(341, 224); // left ctrl
		map(340, 225); // left shift
		map(342, 226); // left alt
		map(343, 227); // left super
		map(345, 228); // right ctrl
		map(344, 229); // right shift
		map(346, 230); // right alt
		map(347, 231); // right super
	}

	private Keys() {
	}

	private static int toNative(int glfwKey) {
		return glfwKey > 0 && glfwKey < TO_NATIVE.length ? TO_NATIVE[glfwKey] : 0;
	}

	public static boolean down(int glfwKey) {
		int n = toNative(glfwKey);
		return n > 0 && InputConstants.isKeyDown(n);
	}

	public static String displayName(int glfwKey) {
		int n = toNative(glfwKey);
		return n > 0 ? InputConstants.Type.KEYBOARD.getOrCreate(n).getDisplayName().getString() : "Key " + glfwKey;
	}

	/** Native key code of an input event -> GLFW key code (0 when the key has no GLFW equivalent). */
	public static int fromNative(int key) {
		return key > 0 && key < TO_GLFW.length ? TO_GLFW[key] : 0;
	}

	/** Native mouse button -> 0 left, 1 right, 2 middle. */
	public static int mouse(int button) {
		return switch (button) {
			case 1 -> 0;
			case 3 -> 1;
			case 2 -> 2;
			default -> button;
		};
	}
}
