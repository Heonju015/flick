package dev.bimbimbambam.client;

import org.lwjgl.glfw.GLFW;

/**
 * User-editable settings, persisted as JSON by {@link SettingsStore}.
 * Plain mutable fields so Gson can bind them; always pass through {@link #sanitize()} after loading.
 */
public final class ModSettings {
    public static final int UNBOUND = GLFW.GLFW_KEY_UNKNOWN; // -1
    public static final int DEFAULT_MENU_KEY = GLFW.GLFW_KEY_RIGHT_SHIFT;
    public static final int MIN_WEB_RADIUS = 2;
    public static final int MAX_WEB_RADIUS = 10;

    public boolean enabled = true;
    public HitMode mode = HitMode.WEB;
    /** Opens the settings screen. Never unbound, otherwise the menu would be unreachable. */
    public int menuKey = DEFAULT_MENU_KEY;
    public int dragHitKey = GLFW.GLFW_KEY_R;
    public int toggleModeKey = GLFW.GLFW_KEY_G;
    /** Cube radius around the target searched for cobwebs. 10 → 21³ = 9261 lookups, once per hit. */
    public int webSearchRadius = 6;

    /** Repairs values from a hand-edited or partially written file. Menu key wins any conflict. */
    public ModSettings sanitize() {
        if (mode == null) mode = HitMode.WEB;

        menuKey = isAssignable(menuKey) ? menuKey : DEFAULT_MENU_KEY;
        dragHitKey = isAssignable(dragHitKey) ? dragHitKey : UNBOUND;
        toggleModeKey = isAssignable(toggleModeKey) ? toggleModeKey : UNBOUND;

        if (dragHitKey == menuKey) dragHitKey = UNBOUND;
        if (toggleModeKey == menuKey) toggleModeKey = UNBOUND;
        if (dragHitKey != UNBOUND && dragHitKey == toggleModeKey) toggleModeKey = UNBOUND;

        webSearchRadius = Math.max(MIN_WEB_RADIUS, Math.min(MAX_WEB_RADIUS, webSearchRadius));
        return this;
    }

    /**
     * Keyboard keys a binding may use: GLFW codes 32 (space) .. GLFW_KEY_LAST, except Escape,
     * which the settings screen reserves for cancel/close.
     */
    public static boolean isAssignable(int key) {
        return key >= GLFW.GLFW_KEY_SPACE && key <= GLFW.GLFW_KEY_LAST && key != GLFW.GLFW_KEY_ESCAPE;
    }
}
