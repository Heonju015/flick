package dev.bimbimbambam.client;

/** PieRay: boxes and lists the block entities the client has received. Nested under "pieray". */
public final class PieRaySettings {
    public static final int MIN_RADIUS = 16;
    public static final int MAX_RADIUS = 256;
    public static final int RADIUS_STEP = 16;

    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;
    /** Horizontal and vertical reach in blocks. */
    public int radius = 128;
    /** Box each hit on screen (through walls). */
    public boolean boxes = true;
    /** Type list and counts on the HUD. */
    public boolean hud = true;
    /** Only show hits below y0. */
    public boolean belowY0Only = false;

    void sanitize() {
        radius = clampRadius(radius);
    }

    public static int clampRadius(int r) {
        int clamped = Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, r));
        return Math.round(clamped / (float) RADIUS_STEP) * RADIUS_STEP;
    }
}
