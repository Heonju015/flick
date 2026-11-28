package dev.bimbimbambam.client;

/**
 * Reach module: raise the local player's entity attack range so the crosshair targets players up to
 * {@link #distance} blocks. Vanilla survival reach is 3.0; the server validates reach with its own
 * limit (around 3.0), so values much past that are rejected server-side.
 */
public final class ReachSettings {
    public static final double MIN_DISTANCE = 3.0;
    public static final double MAX_DISTANCE = 6.0;
    public static final double DISTANCE_STEP = 0.1;

    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;
    public double distance = 3.0;

    void sanitize() {
        distance = clampDistance(distance);
    }

    public static double clampDistance(double blocks) {
        double clamped = Math.max(MIN_DISTANCE, Math.min(MAX_DISTANCE, blocks));
        return Math.round(clamped / DISTANCE_STEP) * DISTANCE_STEP;
    }
}
