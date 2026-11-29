package dev.bimbimbambam.client;

/** BackTrack module: holds the hit target at an older position while it moves away. */
public final class BackTrackSettings {
    public static final int MIN_LATENCY_MS = 50;
    public static final int MAX_LATENCY_MS = 1000;
    public static final int LATENCY_STEP_MS = 50;
    /** Vape-style tick BackTrack: how many past ticks of hitboxes can be hit. 0 = off. */
    public static final int MAX_TICKS = 20;
    /** Swatches offered for the server-position box (RGB). */
    public static final int[] COLOR_PRESETS = {
            0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5555FF, 0xAA55FF, 0xFFFFFF
    };

    public boolean enabled = false;
    public int latencyMs = 300;
    public boolean renderServerPos = true;
    public int serverPosColor = 0xFF5555;
    public int toggleKey = ModSettings.UNBOUND;
    /** Past ticks whose hitboxes still take your hits; 0 disables tick BackTrack. */
    public int ticks = 0;
    /** Outline the stored past-tick hitboxes. */
    public boolean renderTicks = true;

    void sanitize() {
        latencyMs = clampLatency(latencyMs);
        serverPosColor &= 0xFFFFFF;
        ticks = clampTicks(ticks);
    }

    public static int clampTicks(int t) {
        return Math.max(0, Math.min(MAX_TICKS, t));
    }

    public static int clampLatency(int ms) {
        int clamped = Math.max(MIN_LATENCY_MS, Math.min(MAX_LATENCY_MS, ms));
        return Math.round(clamped / (float) LATENCY_STEP_MS) * LATENCY_STEP_MS;
    }
}
