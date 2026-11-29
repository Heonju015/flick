package dev.bimbimbambam.client;

/**
 * View Model: first-person held-item offset and scale, plus a fixed swing speed. Nested under
 * "viewmodel" in the config file. Offsets are stored in hundredths of a block and scale in percent so
 * the integer stepper/slider widgets can edit them directly.
 */
public final class ViewModelSettings {
    public static final int MIN_OFFSET = -100; // -1.00 block
    public static final int MAX_OFFSET = 100;  //  1.00 block
    public static final int OFFSET_STEP = 5;
    public static final int MIN_SCALE = 50;    // 0.50x
    public static final int MAX_SCALE = 200;   // 2.00x
    public static final int SCALE_STEP = 5;
    /** Swing duration in ticks; vanilla is 6. Lower is faster. */
    public static final int MIN_SWING = 1;
    public static final int MAX_SWING = 12;

    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;
    /** Apply the offset and scale to the first-person item. */
    public boolean position = true;
    public int offX;
    public int offY;
    public int offZ;
    public int scale = 100;
    /** Override the local player's swing duration with {@link #swingTicks}. */
    public boolean swing = false;
    public int swingTicks = 6;

    void sanitize() {
        offX = clampOffset(offX);
        offY = clampOffset(offY);
        offZ = clampOffset(offZ);
        scale = clampScale(scale);
        swingTicks = clampSwing(swingTicks);
    }

    public static int clampOffset(int v) {
        int c = Math.max(MIN_OFFSET, Math.min(MAX_OFFSET, v));
        return Math.round(c / (float) OFFSET_STEP) * OFFSET_STEP;
    }

    public static int clampScale(int v) {
        int c = Math.max(MIN_SCALE, Math.min(MAX_SCALE, v));
        return Math.round(c / (float) SCALE_STEP) * SCALE_STEP;
    }

    public static int clampSwing(int v) {
        return Math.max(MIN_SWING, Math.min(MAX_SWING, v));
    }
}
