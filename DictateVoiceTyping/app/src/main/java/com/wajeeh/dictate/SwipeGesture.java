package com.wajeeh.dictate;

/**
 * Finds the keyboard's own swipes from the touch points. No Android classes, so it can be tested on a computer.
 * Two fingers left or right. One finger up. With a screen reader, Android may hand a two finger swipe to the
 * keyboard as ONE touch pointer (a single finger only explores, which arrives as hover, not touch).
 * Swipe down is deliberately not recognised.
 */
final class SwipeGesture {
    static final int NONE = 0, RIGHT = 1, LEFT = 2, UP = 3;

    private final float side, up;
    private final int[] id = new int[2];
    private final float[] x0 = new float[2], y0 = new float[2], x = new float[2], y = new float[2];
    private long start;
    private int fingers;
    private boolean dead = true, reader;

    SwipeGesture(float density) { side = 56 * density; up = 80 * density; }

    void down(int pid, float px, float py, long t, boolean screenReader) {
        start = t; reader = screenReader; dead = false; fingers = 0;
        add(pid, px, py);
    }

    void add(int pid, float px, float py) {
        if (fingers >= 2) { dead = true; return; }
        id[fingers] = pid; x0[fingers] = x[fingers] = px; y0[fingers] = y[fingers] = py;
        fingers++;
    }

    void at(int pid, float px, float py) {
        for (int i = 0; i < fingers; i++) if (id[i] == pid) { x[i] = px; y[i] = py; }
    }

    /** After the points of a move: a two finger swipe, once, when BOTH fingers went the same way. */
    int moved(long t) {
        if (dead || fingers != 2 || t - start > 900) return NONE;
        float a = x[0] - x0[0], b = x[1] - x0[1];
        if (Math.abs(a) < side || Math.abs(b) < side || (a > 0) != (b > 0)) return NONE;
        for (int i = 0; i < 2; i++) if (Math.abs(x[i] - x0[i]) < 1.5f * Math.abs(y[i] - y0[i])) return NONE;
        dead = true;
        return a > 0 ? RIGHT : LEFT;
    }

    /** A finger left before the swipe was complete: this touch is ordinary typing. */
    void cancel() { dead = true; }

    /** The last finger is lifted. */
    int lifted(long t) {
        if (dead || fingers != 1) return NONE;
        dead = true;
        float dx = x[0] - x0[0], dy = y[0] - y0[0];
        if (t - start > 600) return NONE;
        if (-dy >= up && -dy > 1.7f * Math.abs(dx)) return UP;
        if (reader && Math.abs(dx) >= side && Math.abs(dx) > 1.7f * Math.abs(dy)) return dx > 0 ? RIGHT : LEFT;
        return NONE;
    }
}
