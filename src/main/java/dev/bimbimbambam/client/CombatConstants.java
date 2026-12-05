package dev.bimbimbambam.client;

/** Fixed constants tied to vanilla mechanics. User-facing settings live in {@link ModSettings}. */
public final class CombatConstants {
    private CombatConstants() {}

    /**
     * Attack-charge threshold before swinging. Vanilla only applies the sprint
     * knockback bonus when the charge is above 0.9, and that bonus is the
     * yaw-directed part this mod relies on.
     */
    public static final float MIN_ATTACK_CHARGE = 0.92f;

    /** Ticks to wait for the charge before giving up (20 ticks = 1 s). */
    public static final int COOLDOWN_TIMEOUT_TICKS = 20;
}
