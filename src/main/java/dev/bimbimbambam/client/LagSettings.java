package dev.bimbimbambam.client;

/** Settings of the Lag (outgoing packet delay) module. Nested under "lag" in the config file. */
public final class LagSettings {
    public static final int MIN_DELAY_MS = 50;
    /** Kept well under the server's keep-alive timeout (15 s on vanilla) so delaying never kicks by itself. */
    public static final int MAX_DELAY_MS = 2000;
    public static final int DELAY_STEP_MS = 50;

    /**
     * Off by default, and forced off on every game start (see {@link #sanitize}): joining a server
     * with a delay already running is easy to forget and looks like a broken connection.
     */
    public boolean enabled = false;
    /** With the module on, delay outgoing packets. Off = freeze players without constant lag. */
    public boolean delayOutgoing = true;
    /**
     * Attacks skip the delay: everything held is sent first (in order, so the server has your
     * current position), then the attack goes out at once. The server checks reach against the
     * position it last received from you, so without this a delayed attack is judged from an
     * old position and arrives late.
     */
    public boolean flushOnAttack = true;
    /** How long each outgoing packet is held before it is sent. */
    public int delayMs = 200;
    /**
     * While enabled, other players are pinned in place on this client (visual + hitbox only).
     * The BackTrack module's current target is left to BackTrack.
     */
    public boolean freezePlayers = true;
    /** Toggles {@link #enabled} in game. Unbound by default. */
    public int toggleKey = ModSettings.UNBOUND;

    void sanitize() {
        enabled = false;
        delayMs = clampDelay(delayMs);
    }

    /** Clamps to [MIN, MAX] and snaps to the nearest step. */
    public static int clampDelay(int ms) {
        int clamped = Math.max(MIN_DELAY_MS, Math.min(MAX_DELAY_MS, ms));
        return Math.round(clamped / (float) DELAY_STEP_MS) * DELAY_STEP_MS;
    }
}
