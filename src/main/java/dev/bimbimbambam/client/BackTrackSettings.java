package dev.bimbimbambam.client;

/** BackTrack module: holds the hit target at an older position while it moves away. */
public final class BackTrackSettings {
    public static final int MIN_LATENCY_MS = 50;
    public static final int MAX_LATENCY_MS = 1000;
    public static final int LATENCY_STEP_MS = 50;
    /** Swatches offered for the server-position box (RGB). */
    public static final int[] COLOR_PRESETS = {
            0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5555FF, 0xAA55FF, 0xFFFFFF
    };

    public boolean enabled = false;
    public int latencyMs = 300;
    public boolean renderServerPos = true;
    public int serverPosColor = 0xFF5555;
    public int toggleKey = ModSettings.UNBOUND;

    void sanitize() {
        latencyMs = clampLatency(latencyMs);
        serverPosColor &= 0xFFFFFF;
    }

    public static int clampLatency(int ms) {
        int clamped = Math.max(MIN_LATENCY_MS, Math.min(MAX_LATENCY_MS, ms));
        return Math.round(clamped / (float) LATENCY_STEP_MS) * LATENCY_STEP_MS;
    }
}
