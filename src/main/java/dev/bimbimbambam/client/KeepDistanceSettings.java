package dev.bimbimbambam.client;

/**
 * Keep Distance module: automatically move the player to hold a set gap from the nearest target,
 * backing off when too close and closing in when too far. This adjusts your own position (normal
 * movement), it does not change your attack reach.
 */
public final class KeepDistanceSettings extends ModuleSettings {
    public static final double MIN_DISTANCE = 2.0;
    public static final double MAX_DISTANCE = 6.0;
    public static final double DISTANCE_STEP = 0.5;
    /** Gap in blocks to hold from the nearest target. */
    public double distance = 3.0;

    @Override

    protected void sanitize() {
        distance = clampDistance(distance);
    }

    public static double clampDistance(double blocks) {
        double clamped = Math.max(MIN_DISTANCE, Math.min(MAX_DISTANCE, blocks));
        return Math.round(clamped / DISTANCE_STEP) * DISTANCE_STEP;
    }
}
