package dev.bimbimbambam.client.module;

/** Sidebar group a module is listed under; declaration order is display order. */
public enum Category {
    COMBAT(0xFF6B81),
    MOVEMENT(0x5AC8FA),
    RENDER(0x5EE3A1),
    MISC(0x868A9E);

    /** Accent dot drawn beside the group header (RGB). */
    public final int color;

    Category(int color) {
        this.color = color;
    }

    public String translationKey() {
        return "bimbimbambam.gui.category." + name().toLowerCase(java.util.Locale.ROOT);
    }
}
