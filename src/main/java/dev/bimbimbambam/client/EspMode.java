package dev.bimbimbambam.client;

/** How ESP draws players. */
public enum EspMode {
    /** Wireframe cube around the hitbox. */
    BOX_3D("bimbimbambam.gui.esp.mode.3d"),
    /** Screen-space box, health bar and name. */
    BOX_2D("bimbimbambam.gui.esp.mode.2d"),
    /** Stick-figure skeleton inside the player. */
    SKELETON("bimbimbambam.gui.esp.mode.skeleton"),
    /** Vanilla glow outline (as in Spectator mode). */
    OUTLINE("bimbimbambam.gui.esp.mode.outline");

    private final String translationKey;

    EspMode(String translationKey) {
        this.translationKey = translationKey;
    }

    public String translationKey() {
        return translationKey;
    }
}
