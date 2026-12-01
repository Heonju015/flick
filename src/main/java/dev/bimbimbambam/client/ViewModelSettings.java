package dev.bimbimbambam.client;

/**
 * View Model: per-hand first-person item offset, rotation and scale, plus a fixed swing speed. Nested under
 * "viewmodel". Offsets are hundredths of a block, scale is percent, so the integer slider widgets edit
 * them directly. The right and left hand keep independent {@link HandOffset}s so each can be tuned on its
 * own (the hand shown on each side follows the player's main-hand option).
 */
public final class ViewModelSettings {
    public static final int MIN_OFFSET = -100; // -1.00 block
    public static final int MAX_OFFSET = 100;  //  1.00 block
    public static final int OFFSET_STEP = 5;
    public static final int MIN_SCALE = 50;    // 0.50x
    public static final int MAX_SCALE = 200;   // 2.00x
    public static final int SCALE_STEP = 5;
    /** Item rotation per axis, degrees. */
    public static final int MIN_ROTATION = -180;
    public static final int MAX_ROTATION = 180;
    public static final int ROTATION_STEP = 5;
    /** Swing duration in ticks; vanilla is 6. Lower is faster. */
    public static final int MIN_SWING = 1;
    public static final int MAX_SWING = 12;

    /** Offset, rotation and scale for one hand. */
    public static final class HandOffset {
        public int offX;
        public int offY;
        public int offZ;
        /** Degrees about the item's own X (tilt), Y (turn) and Z (roll) axes, at the hand. */
        public int rotX;
        public int rotY;
        public int rotZ;
        public int scale = 100;

        void sanitize() {
            offX = clampOffset(offX);
            offY = clampOffset(offY);
            offZ = clampOffset(offZ);
            rotX = clampRotation(rotX);
            rotY = clampRotation(rotY);
            rotZ = clampRotation(rotZ);
            scale = clampScale(scale);
        }
    }

    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;
    /** Apply the offset and scale to the first-person item. */
    public boolean position = true;
    public HandOffset right = new HandOffset();
    public HandOffset left = new HandOffset();
    /** Override the local player's swing duration with {@link #swingTicks}. */
    public boolean swing = false;
    public int swingTicks = 6;

    void sanitize() {
        if (right == null) right = new HandOffset();
        if (left == null) left = new HandOffset();
        right.sanitize();
        left.sanitize();
        swingTicks = clampSwing(swingTicks);
    }

    public static int clampOffset(int v) {
        int c = Math.max(MIN_OFFSET, Math.min(MAX_OFFSET, v));
        return Math.round(c / (float) OFFSET_STEP) * OFFSET_STEP;
    }

    public static int clampRotation(int v) {
        int c = Math.max(MIN_ROTATION, Math.min(MAX_ROTATION, v));
        return Math.round(c / (float) ROTATION_STEP) * ROTATION_STEP;
    }

    public static int clampScale(int v) {
        int c = Math.max(MIN_SCALE, Math.min(MAX_SCALE, v));
        return Math.round(c / (float) SCALE_STEP) * SCALE_STEP;
    }

    public static int clampSwing(int v) {
        return Math.max(MIN_SWING, Math.min(MAX_SWING, v));
    }
}
