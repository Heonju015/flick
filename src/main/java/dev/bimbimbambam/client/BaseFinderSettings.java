package dev.bimbimbambam.client;

/** Base Finder: flags loaded chunks with many player-placed storage / work blocks. */
public final class BaseFinderSettings {
    public static final int MIN_THRESHOLD = 1;
    public static final int MAX_THRESHOLD = 50;

    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;
    /** Matching blocks in one chunk needed to flag it. */
    public int threshold = 5;
    /** Chat message with coordinates when a chunk is first flagged. */
    public boolean notify = true;
    /** Outline flagged chunks in the world. */
    public boolean render = true;
    /** RGB, from {@link BackTrackSettings#COLOR_PRESETS}. */
    public int color = 0xFFAA00;

    void sanitize() {
        threshold = clampThreshold(threshold);
        color &= 0xFFFFFF;
    }

    public static int clampThreshold(int n) {
        return Math.max(MIN_THRESHOLD, Math.min(MAX_THRESHOLD, n));
    }
}
