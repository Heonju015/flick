package dev.bimbimbambam.client;

/**
 * Pure yaw math. No Minecraft types so it can be unit-tested without the game.
 *
 * Minecraft yaw convention: 0 = facing +Z (south), 90 = facing -X (west).
 * Look vector = (-sin(yaw), cos(yaw)) on the XZ plane.
 */
public final class Rotations {
    private Rotations() {}

    /** Yaw (degrees, -180..180] that faces from (fromX, fromZ) toward (toX, toZ). */
    public static float yawToward(double fromX, double fromZ, double toX, double toZ) {
        double dx = toX - fromX;
        double dz = toZ - fromZ;
        if (dx * dx + dz * dz < 1.0e-12) {
            throw new IllegalArgumentException("Points coincide; direction is undefined");
        }
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    /** Wraps degrees into [-180, 180). */
    public static float wrapDegrees(float degrees) {
        float d = degrees % 360.0f;
        if (d >= 180.0f) d -= 360.0f;
        if (d < -180.0f) d += 360.0f;
        return d;
    }

    /**
     * Returns the angle equivalent to {@code target} that is closest to {@code current}.
     * Minecraft yaw is unbounded; snapping to a raw -180..180 value from e.g. 725
     * would make the camera interpolate through several full turns.
     */
    public static float nearestEquivalent(float current, float target) {
        return current + wrapDegrees(target - current);
    }
}
