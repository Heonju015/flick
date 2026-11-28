package dev.bimbimbambam.client;

import org.lwjgl.glfw.GLFW;

/** Settings of the Flick (drag-hit) module. Nested under "flick" in the config file. */
public final class FlickSettings {
    public static final int MIN_WEB_RADIUS = 2;
    public static final int MAX_WEB_RADIUS = 10;

    public boolean enabled = true;
    public HitMode mode = HitMode.WEB;
    public int dragHitKey = GLFW.GLFW_KEY_R;
    public int toggleModeKey = GLFW.GLFW_KEY_G;
    /** Turns the whole module on/off in game. Unbound by default. */
    public int moduleKey = ModSettings.UNBOUND;
    /** Cube radius around the target searched for cobwebs. 10 → 21³ = 9261 lookups, once per hit. */
    public int webSearchRadius = 6;

    void sanitize() {
        if (mode == null) mode = HitMode.WEB;
        webSearchRadius = clampRadius(webSearchRadius);
    }

    public static int clampRadius(int radius) {
        return Math.max(MIN_WEB_RADIUS, Math.min(MAX_WEB_RADIUS, radius));
    }
}
