package gg.airclient.track;

/** Frame-time history for the performance modules. */
public final class Frames {
	public static final int CAP = 2400;
	public static final float[] ms = new float[CAP];
	public static final long[] at = new long[CAP];
	public static int head;
	public static int count;
	private static long last;
	public static float dt = 1f / 60f;

	private Frames() {
	}

	/** Call once per rendered frame. */
	public static void frame() {
		long now = System.nanoTime();
		if (last != 0) {
			float m = (now - last) / 1_000_000f;
			dt = Math.min(0.1f, m / 1000f);
			ms[head] = m;
			at[head] = System.currentTimeMillis();
			head = (head + 1) % CAP;
			count = Math.min(CAP, count + 1);
		}
		last = now;
	}

	/** Average FPS over the last `seconds`. */
	public static float avgFps(float seconds) {
		long cut = System.currentTimeMillis() - (long) (seconds * 1000);
		float sum = 0;
		int n = 0;
		for (int i = 0; i < count; i++) {
			int idx = (head - 1 - i + CAP) % CAP;
			if (at[idx] < cut) break;
			sum += ms[idx];
			n++;
		}
		return n == 0 || sum <= 0 ? 0 : 1000f * n / sum;
	}

	/** FPS of the slowest 1% of frames over the last `seconds`. */
	public static float low1(float seconds) {
		long cut = System.currentTimeMillis() - (long) (seconds * 1000);
		float[] tmp = new float[count];
		int n = 0;
		for (int i = 0; i < count; i++) {
			int idx = (head - 1 - i + CAP) % CAP;
			if (at[idx] < cut) break;
			tmp[n++] = ms[idx];
		}
		if (n == 0) return 0;
		java.util.Arrays.sort(tmp, 0, n);
		int from = Math.max(0, n - Math.max(1, n / 100));
		float sum = 0;
		for (int i = from; i < n; i++) sum += tmp[i];
		float avg = sum / (n - from);
		return avg <= 0 ? 0 : 1000f / avg;
	}
}
