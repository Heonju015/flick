package dev.bimbimbambam.client;

/** BackTrack module: holds the hit target at an older position while it moves away. */
public final class BackTrackSettings {
    public static final int MIN_LATENCY_MS = 50;
    public static final int MAX_LATENCY_MS = 1000;
    public static final int LATENCY_STEP_MS = 50;
    /**
     * Client targeting range in tenths of a block. This only decides whether the client sends the attack:
     * vanilla 1.21.11 servers apply it only when the eye-to-hitbox distance at their positions is at most
     * attack range 3.0 + 3.0 tolerance (6.0). Beyond that the hit is sent but discarded server-side; it
     * still lands when the frozen model is far but the target's real position is within 6.
     */
    public static final int MIN_REACH_TENTHS = 30;
    public static final int MAX_REACH_TENTHS = 500;
    public static final int REACH_STEP_TENTHS = 5;
    /** Server-side attack limit with default range, for the UI. */
    public static final int SERVER_LIMIT_TENTHS = 60;
    /** Swatches offered for the server-position box (RGB). */
    public static final int[] COLOR_PRESETS = {
            0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5555FF, 0xAA55FF, 0xFFFFFF
    };

    public boolean enabled = false;
    public int latencyMs = 300;
    public boolean renderServerPos = true;
    public int serverPosColor = 0xFF5555;
    public int reachTenths = MAX_REACH_TENTHS;
    public int toggleKey = ModSettings.UNBOUND;

    void sanitize() {
        latencyMs = clampLatency(latencyMs);
        serverPosColor &= 0xFFFFFF;
        reachTenths = clampReach(reachTenths);
    }

    public static int clampReach(int tenths) {
        return Math.max(MIN_REACH_TENTHS, Math.min(MAX_REACH_TENTHS, tenths));
    }

    public static int clampLatency(int ms) {
        int clamped = Math.max(MIN_LATENCY_MS, Math.min(MAX_LATENCY_MS, ms));
        return Math.round(clamped / (float) LATENCY_STEP_MS) * LATENCY_STEP_MS;
    }
}
