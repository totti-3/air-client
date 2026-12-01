package gg.airclient.track;

/** Mouse click timestamps for the CPS counter and keystrokes. Fed by the mouse mixin. */
public final class Clicks {
	private static final long[][] times = new long[2][64];
	private static final int[] head = new int[2];
	public static final long[] lastPress = new long[2];
	public static final boolean[] down = new boolean[2];

	private Clicks() {
	}

	public static void onButton(int button, boolean pressed) {
		if (button < 0 || button > 1) return;
		down[button] = pressed;
		if (!pressed) return;
		long now = System.currentTimeMillis();
		times[button][head[button]] = now;
		head[button] = (head[button] + 1) % times[button].length;
		lastPress[button] = now;
	}

	/** Clicks within the last second. */
	public static int cps(int button) {
		long cut = System.currentTimeMillis() - 1000;
		int n = 0;
		for (long t : times[button]) if (t > cut) n++;
		return n;
	}
}
