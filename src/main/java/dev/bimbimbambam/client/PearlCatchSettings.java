package dev.bimbimbambam.client;

import java.util.HashMap;
import java.util.Map;

/**
 * Pearl Catch module settings: one key throws an ender pearl diagonally at {@link #angle} degrees up in
 * the facing direction and a wind charge into its path ({@link #mode}), so the pearl lands on it mid-air.
 *
 * <p>account-risk: two scripted item throws with silent aim; on an anticheat server it can flag. Use an alt.
 */
public final class PearlCatchSettings {
    /** Flatter than this a standing catch missed in testing. */
    public static final int MIN_ANGLE = 20;
    /** Steeper than this the same-tick catch missed while falling (measured), so the throw stays diagonal. */
    public static final int MAX_ANGLE = 70;
    public static final int ANGLE_STEP = 5;
    /** The wind charge only catches up once the pearl has slowed, so catches start around 10 blocks out. */
    public static final int MIN_DISTANCE = 10;
    public static final int MAX_DISTANCE = 40;

    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;
    /** Pressed once: throw the pearl and catch it. */
    public int catchKey = ModSettings.UNBOUND;
    public PearlCatchMode mode = PearlCatchMode.INSTANT;
    /** Pearl throw angle above horizontal, degrees. */
    public int angle = 45;
    /** FAR mode: preferred distance from you to the catch point, blocks; the nearest feasible catch is used. */
    public int distance = 12;
    /** Learn the wind charge aim per server from misses ({@link PearlCatchTuner}). */
    public boolean autoTune = true;
    /** Learned wind charge drop (degrees below the pearl) per server address; "local" for singleplayer. */
    public Map<String, Float> drops = new HashMap<>();

    void sanitize() {
        if (mode == null) mode = PearlCatchMode.INSTANT;
        angle = clampAngle(angle);
        distance = clampDistance(distance);
        if (drops == null) drops = new HashMap<>();
        drops.values().removeIf(v -> v == null || v.isNaN());
        drops.replaceAll((k, v) -> PearlCatchTuner.clamp(v));
    }

    /** Wind charge drop to use on {@code server}: the learned one, or {@code fallback}. */
    public float dropFor(String server, float fallback) {
        Float d = drops == null ? null : drops.get(server);
        return d == null ? fallback : d;
    }

    public static int clampAngle(int v) {
        int c = Math.max(MIN_ANGLE, Math.min(MAX_ANGLE, v));
        return Math.round(c / (float) ANGLE_STEP) * ANGLE_STEP;
    }

    public static int clampDistance(int v) {
        return Math.max(MIN_DISTANCE, Math.min(MAX_DISTANCE, v));
    }
}
