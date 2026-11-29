package dev.bimbimbambam.client;

/** Base Finder: flags loaded chunks with many player-placed storage / work blocks. */
public final class BaseFinderSettings {
    public static final int MIN_THRESHOLD = 1;
    public static final int MAX_THRESHOLD = 50;
    public static final int MIN_Y_LOW = -64;
    public static final int MIN_Y_HIGH = 320;
    public static final int MIN_Y_STEP = 8;

    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;
    /** Matching blocks in one chunk needed to flag it. */
    public int threshold = 5;
    /**
     * Block entities below this Y are ignored. Default 0 for servers that don't send the world below
     * y0 (whatever they send there can't count toward or shape a base).
     */
    public int minY = 0;
    /** Chat message with coordinates when a chunk is first flagged. */
    public boolean notify = true;
    /** Outline flagged chunks in the world. */
    public boolean render = true;
    /** RGB, from {@link BackTrackSettings#COLOR_PRESETS}. */
    public int color = 0xFFAA00;

    void sanitize() {
        threshold = clampThreshold(threshold);
        minY = clampMinY(minY);
        color &= 0xFFFFFF;
    }

    public static int clampMinY(int y) {
        int clamped = Math.max(MIN_Y_LOW, Math.min(MIN_Y_HIGH, y));
        return Math.round(clamped / (float) MIN_Y_STEP) * MIN_Y_STEP;
    }

    public static int clampThreshold(int n) {
        return Math.max(MIN_THRESHOLD, Math.min(MAX_THRESHOLD, n));
    }
}
