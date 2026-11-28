package dev.bimbimbambam.client;

/** Settings of the BackTrack module. Nested under "backtrack" in the config file. */
public final class BackTrackSettings {
    public static final int MIN_LATENCY_MS = 50;
    public static final int MAX_LATENCY_MS = 1000;
    public static final int LATENCY_STEP_MS = 50;
    /** Choices offered by the color row (0xRRGGBB). Any RGB value works when set in the file. */
    public static final int[] COLOR_PRESETS = {0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5555FF, 0xAA55FF, 0xFFFFFF};

    public boolean enabled = false;
    /** How far behind (ms) the target's shown position may be. */
    public int latencyMs = 300;
    /** Draw the target's latest server position as a box while it is delayed. */
    public boolean renderServerPos = true;
    /** 0xRRGGBB of that box. */
    public int serverPosColor = 0xFF5555;
    /** Toggles {@link #enabled} in game. Unbound by default. */
    public int toggleKey = ModSettings.UNBOUND;

    void sanitize() {
        latencyMs = clampLatency(latencyMs);
        serverPosColor &= 0xFFFFFF;
    }

    /** Clamps to [MIN, MAX] and snaps to the nearest step. */
    public static int clampLatency(int ms) {
        int clamped = Math.max(MIN_LATENCY_MS, Math.min(MAX_LATENCY_MS, ms));
        return Math.round(clamped / (float) LATENCY_STEP_MS) * LATENCY_STEP_MS;
    }
}
