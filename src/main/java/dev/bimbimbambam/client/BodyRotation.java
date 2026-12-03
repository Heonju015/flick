package dev.bimbimbambam.client;

/**
 * A body/head rotation kept apart from the camera. While {@link #active()}, the movement packets carry
 * this yaw/pitch instead of the camera's (so the server, and everyone else, sees the body and head
 * turn) and the local third-person model is drawn with it; the camera never moves.
 *
 * <p>Advanced once per client tick, the rate packets go out. Without a goal it turns back to the camera
 * and deactivates once it has caught up, so the handover back to normal packets has no jump.
 * Pure math (degrees) so it can be unit-tested without the game.
 */
public final class BodyRotation {
    /** The one the movement-packet and render mixins read. */
    public static final BodyRotation SHARED = new BodyRotation();
    /** Seconds per client tick. */
    public static final float TICK_SECONDS = 0.05f;
    /** Within this many degrees of the camera on both axes, the rotation hands back to the camera. */
    public static final float RELEASE_DEG = 1.0f;

    private boolean active;
    /** Only the head pitch is ours; yaw (body and head) follows the camera. */
    private boolean headOnly;
    private float yaw, pitch, prevYaw, prevPitch;

    public boolean active() {
        return active;
    }

    public boolean headOnly() {
        return active && headOnly;
    }

    public float yaw() {
        return yaw;
    }

    public float pitch() {
        return pitch;
    }

    /** Yaw for rendering between the previous and current tick. */
    public float lerpYaw(float tickDelta) {
        return prevYaw + Rotations.wrapDegrees(yaw - prevYaw) * tickDelta;
    }

    public float lerpPitch(float tickDelta) {
        return prevPitch + (pitch - prevPitch) * tickDelta;
    }

    /**
     * One tick: turn toward the goal (or back to the camera when {@code hasGoal} is false).
     *
     * @param speed degrees per second
     */
    public void tick(float camYaw, float camPitch, boolean hasGoal, float goalYaw, float goalPitch, float speed) {
        if (!active) {
            if (!hasGoal) return;
            active = true;
            yaw = prevYaw = camYaw;
            pitch = prevPitch = camPitch;
        }
        if (hasGoal) headOnly = false;
        if (headOnly) yaw = camYaw;
        prevYaw = yaw;
        prevPitch = pitch;
        float gy = hasGoal ? goalYaw : camYaw;
        float gp = clampPitch(hasGoal ? goalPitch : camPitch);
        float[] d = SmoothAim.step(yaw, pitch, gy, gp, speed, TICK_SECONDS);
        yaw += d[0];
        pitch = clampPitch(pitch + d[1]);
        if (!hasGoal && Math.abs(Rotations.wrapDegrees(camYaw - yaw)) < RELEASE_DEG
                && Math.abs(camPitch - pitch) < RELEASE_DEG) {
            active = false;
            headOnly = false;
        }
    }

    /**
     * Jump straight to {@code yaw}/{@code pitch} this tick (no smoothing). Whoever ticks next without a
     * goal turns it back to the camera.
     */
    public void snap(float camYaw, float camPitch, float yaw, float pitch) {
        if (!active) {
            active = true;
            prevYaw = camYaw;
            prevPitch = camPitch;
        } else {
            prevYaw = this.yaw;
            prevPitch = this.pitch;
        }
        this.yaw = camYaw + Rotations.wrapDegrees(yaw - camYaw);
        this.pitch = clampPitch(pitch);
        headOnly = false;
    }

    /** Like {@link #snap} but only the head pitch: the body and head yaw keep following the camera. */
    public void snapHead(float camYaw, float camPitch, float pitch) {
        snap(camYaw, camPitch, camYaw, pitch);
        headOnly = true;
    }

    /** Drop straight back to the camera (no world, player gone). */
    public void reset() {
        active = false;
        headOnly = false;
    }

    private static float clampPitch(float p) {
        return Math.max(-89f, Math.min(89f, p));
    }
}
