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
    /** Matching blocks (plus entities when {@link #entities} is on) in one chunk needed to flag it. */
    public int threshold = 5;
    /**
     * Blocks and entities below this Y are ignored. Default -64 scans the whole deepslate layer;
     * raise it on servers that send fake or no data below y0. Named {@code scanFromY} (was
     * {@code minY}, default 0) so configs saved by 1.0.39/1.0.40 pick up the new default.
     */
    public int scanFromY = MIN_Y_LOW;
    /** Chat message with coordinates when a chunk is first flagged. */
    public boolean notify = true;
    /** Outline flagged chunks in the world. */
    public boolean render = true;
    /** RGB, from {@link BackTrackSettings#COLOR_PRESETS}. */
    public int color = 0xFFAA00;
    /** Keep flagged chunks after they leave view distance (until disconnect), for elytra runs. */
    public boolean remember = true;
    /** Also count item frames and armor stands, for bases without storage. */
    public boolean entities = true;
    /** Flag chunks with a mob spawner that looks player-placed; generated ones are skipped. */
    public boolean spawners = true;
    /** HUD line with the nearest flagged chunk: distance and direction arrow. */
    public boolean hud = true;
    /** Append each new find to {@code config/bimbimbambam-bases.txt}. */
    public boolean log = true;

    void sanitize() {
        threshold = clampThreshold(threshold);
        scanFromY = clampMinY(scanFromY);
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
