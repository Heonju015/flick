package dev.bimbimbambam.client;

/**
 * Self-calibration for Pearl Catch. After a missed catch the module reports the wind charge's average vertical
 * offset from the pearl's line of flight while a catch was possible (pearl age 2-9); this nudges the wind
 * charge's aim the other way. Servers differ (version, software, plugins), so the aim is learned per
 * server instead of fixed.
 */
public final class PearlCatchTuner {
    public static final float MIN_DROP = -4f;
    public static final float MAX_DROP = 14f;

    private PearlCatchTuner() {}

    /**
     * @param drop degrees the wind charge was aimed below the pearl
     * @param relY wind charge box centre's vertical offset from the pearl's line of flight (blocks); > 0: above
     * @return the drop to use next time
     */
    public static float adjust(float drop, double relY) {
        float step = (float) Math.max(1.0, Math.min(3.0, Math.round(Math.abs(relY) / 0.15)));
        float next = relY > 0 ? drop + step : drop - step;
        return clamp(next);
    }

    public static float clamp(float drop) {
        return Math.max(MIN_DROP, Math.min(MAX_DROP, drop));
    }
}
