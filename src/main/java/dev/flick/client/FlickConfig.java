package dev.flick.client;

/** Tunables. Not persisted; edit and rebuild. */
public final class FlickConfig {
    private FlickConfig() {}

    /** Cube radius (blocks) around the target searched for cobwebs. 6 → 13x13x13 = 2197 lookups, once per hit. */
    public static final int WEB_SEARCH_RADIUS = 6;

    /**
     * Attack-charge threshold before swinging. Vanilla only applies the sprint
     * knockback bonus when the charge is above 0.9, and that bonus is the
     * yaw-directed part this mod relies on.
     */
    public static final float MIN_ATTACK_CHARGE = 0.92f;

    /** Ticks to wait for the charge before giving up (20 ticks = 1 s). */
    public static final int COOLDOWN_TIMEOUT_TICKS = 20;
}
