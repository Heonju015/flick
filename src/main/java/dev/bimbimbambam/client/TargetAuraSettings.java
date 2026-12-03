package dev.bimbimbambam.client;

/** Target Aura: an effect around the last thing you hit. */
public final class TargetAuraSettings extends ModuleSettings {
    public enum Style { RING, HALO, ORBIT, HEARTS, SPIRAL, GHOST, ATOM, CRYSTALS, CORNERS, PULSE, SAKURA,
        SOUL, MARKER, PLUMBOB, BUBBLES, SNOW, WINGS, FIREFLY }
    public enum Palette { PASTEL, THEME, PINK, LAVENDER, SKY, MINT, WHITE }

    public Style style = Style.RING;
    public Palette palette = Palette.THEME;
    public double speed = 1.0;
    public double size = 1.0;
    public int timeoutSec = 8;
    /** Line width in pixels. */
    public double thickness = 5.0;
    /** Soft wide pass under every line. */
    public boolean glow = true;

    @Override
    protected void sanitize() {
        if (style == null) style = Style.RING;
        if (palette == null) palette = Palette.THEME;
        speed = snap(speed, 0.25, 3.0, 0.25);
        size = snap(size, 0.5, 2.0, 0.1);
        timeoutSec = (int) snap(timeoutSec, 2, 30, 1);
        thickness = snap(thickness, 1, 12, 0.5);
    }
}
