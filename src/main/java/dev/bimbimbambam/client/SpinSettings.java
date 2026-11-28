package dev.bimbimbambam.client;

/**
 * Spin module: rotate the player's yaw a fixed amount every tick so you spin in place. The yaw goes
 * out with your normal movement packet, so the server and other players see the spin too.
 */
public final class SpinSettings {
    public static final int MIN_SPEED = 5;
    public static final int MAX_SPEED = 90;
    public static final int SPEED_STEP = 5;

    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;
    /** Degrees added to yaw each tick. */
    public int speed = 30;

    void sanitize() {
        speed = clampSpeed(speed);
    }

    public static int clampSpeed(int degrees) {
        int clamped = Math.max(MIN_SPEED, Math.min(MAX_SPEED, degrees));
        return Math.round(clamped / (float) SPEED_STEP) * SPEED_STEP;
    }
}
