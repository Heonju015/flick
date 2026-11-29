package dev.bimbimbambam.client;

/**
 * Sus Chunk finder: flags chunks that receive a block or section update shortly after they load, which on
 * many servers means the server just generated them (a "new" / suspicious chunk). Nested under "suschunk".
 */
public final class SusChunkSettings {
    public static final int MIN_WINDOW = 50;
    public static final int MAX_WINDOW = 2000;
    public static final int WINDOW_STEP = 50;

    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;
    /** An update this many ms (or less) after a chunk loads counts as a generation update. */
    public int windowMs = 500;
    public boolean notify = true;
    public boolean render = true;
    public boolean hud = true;
    /** Keep flagged chunks after they leave view distance (until disconnect). */
    public boolean remember = true;
    /** RGB, from {@link BackTrackSettings#COLOR_PRESETS}. */
    public int color = 0x55FFFF;

    void sanitize() {
        windowMs = clampWindow(windowMs);
        color &= 0xFFFFFF;
    }

    public static int clampWindow(int ms) {
        int c = Math.max(MIN_WINDOW, Math.min(MAX_WINDOW, ms));
        return Math.round(c / (float) WINDOW_STEP) * WINDOW_STEP;
    }
}
