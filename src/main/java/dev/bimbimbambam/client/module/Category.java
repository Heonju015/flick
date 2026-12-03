package dev.bimbimbambam.client.module;

/** Sidebar group a module is listed under; declaration order is display order. */
public enum Category {
    COMBAT(0xFFA6C9),   // sakura pink
    MOVEMENT(0xC4A8FF), // lavender
    RENDER(0x9CC9FF),   // baby blue
    MISC(0xA8EBD6);     // mint

    /** Accent dot drawn beside the group header (RGB). */
    /** Set by the colour theme. */
    public int color;

    Category(int color) {
        this.color = color;
    }

    public String translationKey() {
        return "bimbimbambam.gui.category." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
