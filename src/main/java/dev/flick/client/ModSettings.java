package dev.flick.client;

import org.lwjgl.glfw.GLFW;

/**
 * User-editable settings, persisted as JSON by {@link SettingsStore}.
 * Plain mutable fields so Gson can bind them; always pass through {@link #sanitize()} after loading.
 */
public final class ModSettings {
    public static final int UNBOUND = GLFW.GLFW_KEY_UNKNOWN; // -1
    public static final int MENU_KEY = GLFW.GLFW_KEY_RIGHT_SHIFT; // fixed, not rebindable
    public static final int MIN_WEB_RADIUS = 2;
    public static final int MAX_WEB_RADIUS = 10;

    public boolean enabled = true;
    public FlickMode mode = FlickMode.WEB;
    public int dragHitKey = GLFW.GLFW_KEY_R;
    public int toggleModeKey = GLFW.GLFW_KEY_G;
    /** Cube radius around the target searched for cobwebs. 10 → 21³ = 9261 lookups, once per hit. */
    public int webSearchRadius = 6;

    /** Repairs values from a hand-edited or partially written file. */
    public ModSettings sanitize() {
        if (mode == null) mode = FlickMode.WEB;
        dragHitKey = sanitizeKey(dragHitKey);
        toggleModeKey = sanitizeKey(toggleModeKey);
        if (dragHitKey != UNBOUND && dragHitKey == toggleModeKey) toggleModeKey = UNBOUND;
        webSearchRadius = Math.max(MIN_WEB_RADIUS, Math.min(MAX_WEB_RADIUS, webSearchRadius));
        return this;
    }

    private static int sanitizeKey(int key) {
        if (key == MENU_KEY) return UNBOUND;
        // GLFW keyboard codes are 32 (space) .. GLFW_KEY_LAST.
        return (key >= GLFW.GLFW_KEY_SPACE && key <= GLFW.GLFW_KEY_LAST) ? key : UNBOUND;
    }
}
