package dev.bimbimbambam.client;

/** Settings of the Lag (outgoing packet delay) module. Nested under "lag" in the config file. */
public final class LagSettings {
    public static final int MIN_DELAY_MS = 50;
    /** Kept well under the server's keep-alive timeout (15 s on vanilla) so delaying never kicks by itself. */
    public static final int MAX_DELAY_MS = 2000;
    public static final int DELAY_STEP_MS = 50;
    public static final int MIN_BACKTRACK_MS = 50;
    public static final int MAX_BACKTRACK_MS = 1000;
    /** Choices offered by the color row (0xRRGGBB). Any RGB value works when set in the file. */
    public static final int[] COLOR_PRESETS = {0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5555FF, 0xAA55FF, 0xFFFFFF};

    /** Off by default: a delay that is on by surprise feels like a broken connection. */
    public boolean enabled = false;
    /** With the module on, delay outgoing packets. Off = use BackTrack/freeze without constant lag. */
    public boolean delayOutgoing = true;
    /** How long each outgoing packet is held before it is sent. */
    public int delayMs = 200;
    /** While enabled, other players are pinned in place on this client (visual + hitbox only). */
    public boolean freezePlayers = true;
    /**
     * BackTrack: delay the position of the player you attack while it moves away.
     * Mutually exclusive with {@link #freezePlayers} (freezing would hide it).
     */
    public boolean backtrack = false;
    /** How far behind (ms) the BackTrack target's shown position may be. */
    public int backtrackLatencyMs = 300;
    /** Draw the BackTrack target's latest server position as a box. */
    public boolean renderServerPos = true;
    /** 0xRRGGBB of that box. */
    public int serverPosColor = 0xFF5555;
    /** Toggles {@link #enabled} in game. Unbound by default; the GUI card toggles too. */
    public int toggleKey = ModSettings.UNBOUND;

    void sanitize() {
        delayMs = clampDelay(delayMs);
        backtrackLatencyMs = clampBacktrack(backtrackLatencyMs);
        serverPosColor &= 0xFFFFFF;
        if (backtrack && freezePlayers) freezePlayers = false;
    }

    /** Clamps to [MIN_BACKTRACK, MAX_BACKTRACK] and snaps to the nearest step. */
    public static int clampBacktrack(int ms) {
        int clamped = Math.max(MIN_BACKTRACK_MS, Math.min(MAX_BACKTRACK_MS, ms));
        return Math.round(clamped / (float) DELAY_STEP_MS) * DELAY_STEP_MS;
    }

    /** Clamps to [MIN, MAX] and snaps to the nearest step. */
    public static int clampDelay(int ms) {
        int clamped = Math.max(MIN_DELAY_MS, Math.min(MAX_DELAY_MS, ms));
        return Math.round(clamped / (float) DELAY_STEP_MS) * DELAY_STEP_MS;
    }
}
