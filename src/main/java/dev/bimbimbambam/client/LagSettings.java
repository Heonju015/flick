package dev.bimbimbambam.client;

/** FakeLag module: holds outgoing packets for {@link #delayMs} (+ jitter), optionally freezes other players on screen. */
public final class LagSettings {
    public static final int MIN_DELAY_MS = 50;
    public static final int MAX_DELAY_MS = 2000;
    public static final int DELAY_STEP_MS = 50;
    public static final int MIN_OFFSET_MS = 0;
    public static final int MAX_OFFSET_MS = 500;
    public static final int OFFSET_STEP_MS = 25;
    /** Blink-style auto send: flush everything once this many packets are held. 0 = off. */
    public static final int MAX_AUTO_SEND = 500;
    public static final int AUTO_SEND_STEP = 10;
    public static final int SERVER_POS_COLOR = 0x55FFFF;
    /** Freeze refresh interval bounds (ms). 0 = hold the first pin forever. */
    public static final int MIN_REFRESH_MS = 0;
    public static final int MAX_REFRESH_MS = 10000;
    public static final int REFRESH_STEP_MS = 500;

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
    /** Re-pin frozen players to their real server position every this many ms; 0 = hold forever. Local only. */
    public int freezeRefreshMs = 2000;
    public int toggleKey = ModSettings.UNBOUND;
    /** Hold only movement packets; everything else (attacks, clicks, chat) is sent right away. */
    public boolean movementOnly = false;
    /** Held packet count that triggers a full flush; 0 = never. */
    public int autoSendThreshold = 0;
    /** Outline where the server last saw you while packets are held. */
    public boolean showServerPos = false;

    /** Lag never survives a restart: it always loads disabled. */
    void sanitize() {
        enabled = false;
        delayMs = clampDelay(delayMs);
        if (mode == null) mode = FakeLagMode.LATENCY;
        transmissionOffsetMs = clampOffset(transmissionOffsetMs);
        autoSendThreshold = clampAutoSend(autoSendThreshold);
        freezeRefreshMs = clampRefresh(freezeRefreshMs);
    }

    public static int clampRefresh(int ms) {
        int clamped = Math.max(MIN_REFRESH_MS, Math.min(MAX_REFRESH_MS, ms));
        return Math.round(clamped / (float) REFRESH_STEP_MS) * REFRESH_STEP_MS;
    }

    public static int clampAutoSend(int count) {
        int clamped = Math.max(0, Math.min(MAX_AUTO_SEND, count));
        return Math.round(clamped / (float) AUTO_SEND_STEP) * AUTO_SEND_STEP;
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
