package dev.bimbimbambam.client;

/**
 * Rate-limited rotation toward a target angle, eased near the end so the view settles instead of
 * stopping dead. Pure math (degrees, seconds) so it can be unit-tested without the game.
 *
 * <p>Yaw and pitch move along one combined direction, so both axes arrive together rather than one
 * finishing first and the view sliding sideways at the end.
 */
public final class SmoothAim {
    /** Below this many degrees of error the speed ramps down linearly. */
    public static final float EASE_DEG = 25.0f;
    /** Lowest fraction of the full speed used while easing, so the view still converges. */
    public static final float MIN_SPEED_FRACTION = 0.2f;
    /** Longest frame step honoured; a hitch never turns into a snap. */
    public static final float MAX_DT_SECONDS = 0.05f;

    private SmoothAim() {}

    /**
     * Yaw/pitch change for one frame.
     *
     * @param speed full rotation speed in degrees per second
     * @param dt    seconds since the previous frame
     * @return {dYaw, dPitch}; adding it never overshoots the target
     */
    public static float[] step(float yaw, float pitch, float targetYaw, float targetPitch, float speed, float dt) {
        float dYaw = Rotations.wrapDegrees(targetYaw - yaw);
        float dPitch = targetPitch - pitch;
        float dist = (float) Math.sqrt(dYaw * dYaw + dPitch * dPitch);
        if (dist < 1.0e-3f || speed <= 0f || !(dt > 0f)) return new float[] {0f, 0f};
        float fraction = Math.max(MIN_SPEED_FRACTION, Math.min(1f, dist / EASE_DEG));
        float move = Math.min(dist, speed * fraction * Math.min(dt, MAX_DT_SECONDS));
        float scale = move / dist;
        return new float[] {dYaw * scale, dPitch * scale};
    }
}
