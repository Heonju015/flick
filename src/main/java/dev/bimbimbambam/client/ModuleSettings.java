package dev.bimbimbambam.client;

/**
 * Settings of the combat / movement modules: the click-GUI toggle ({@code enabled}, inherited) plus an
 * in-game toggle key. Every module starts disabled with no toggle key. Gson binds superclass fields, so subclasses just
 * add their own plain fields and clamp them in {@link #sanitize()}.
 */
public abstract class ModuleSettings extends dev.bimbimbambam.client.feature.FeatureSettings.ModuleConfig {
    public int toggleKey = ModSettings.UNBOUND;

    /** Repair out-of-range values after loading; called by {@link ModSettings#sanitize()}. */
    protected void sanitize() {
    }

    /** Clamp to [min, max] and snap to the nearest multiple of {@code step} above {@code min}. NaN → min. */
    public static double snap(double value, double min, double max, double step) {
        if (Double.isNaN(value)) return min;
        double clamped = Math.max(min, Math.min(max, value));
        if (step <= 0) return clamped;
        double snapped = min + Math.round((clamped - min) / step) * step;
        // Round off binary noise so 0.1 steps print and compare cleanly.
        snapped = Math.round(snapped * 1e6) / 1e6;
        return Math.max(min, Math.min(max, snapped));
    }
}
