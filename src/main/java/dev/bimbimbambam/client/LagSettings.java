package dev.bimbimbambam.client;

/** FakeLag module: holds outgoing packets for {@link #delayMs} (+ jitter), optionally freezes other players on screen. */
public final class LagSettings {
    public static final int MIN_DELAY_MS = 50;
    public static final int MAX_DELAY_MS = 2000;
    public static final int DELAY_STEP_MS = 50;
    public static final int MIN_OFFSET_MS = 0;
    public static final int MAX_OFFSET_MS = 500;
    public static final int OFFSET_STEP_MS = 25;

    public boolean enabled = false;
    public FakeLagMode mode = FakeLagMode.LATENCY;
    /** Extra random delay per packet, 0..this many ms: an unstable connection. */
    public int transmissionOffsetMs = 0;
    public boolean delayOutgoing = true;
    /** Flush the queue and send attack packets immediately instead of holding them. */
    public boolean flushOnAttack = true;
    public int delayMs = 200;
    /** Hold packets until FakeLag is turned off (or a flush event) instead of for {@link #delayMs}. */
    public boolean infiniteDelay = true;
    public boolean freezePlayers = true;
    /** Also freeze BackTrack's current target instead of leaving it to BackTrack. */
    public boolean freezeTarget = true;
    public int toggleKey = ModSettings.UNBOUND;

    /** Lag never survives a restart: it always loads disabled. */
    void sanitize() {
        enabled = false;
        delayMs = clampDelay(delayMs);
        if (mode == null) mode = FakeLagMode.LATENCY;
        transmissionOffsetMs = clampOffset(transmissionOffsetMs);
    }

    public static int clampOffset(int ms) {
        int clamped = Math.max(MIN_OFFSET_MS, Math.min(MAX_OFFSET_MS, ms));
        return Math.round(clamped / (float) OFFSET_STEP_MS) * OFFSET_STEP_MS;
    }

    public static int clampDelay(int ms) {
        int clamped = Math.max(MIN_DELAY_MS, Math.min(MAX_DELAY_MS, ms));
        return Math.round(clamped / (float) DELAY_STEP_MS) * DELAY_STEP_MS;
    }
}
