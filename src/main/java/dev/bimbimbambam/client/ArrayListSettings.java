package dev.bimbimbambam.client;

/** Module list HUD: the modules that are on, as little rounded pills. Position is set in the HUD editor. */
public final class ArrayListSettings extends ModuleSettings {
    public static final double DEFAULT_X = 1.0, DEFAULT_Y = 0.0;

    public enum Sort { LENGTH, NAME }

    public double hudX = DEFAULT_X;
    public double hudY = DEFAULT_Y;
    public Sort sort = Sort.LENGTH;
    public boolean background = true;
    public boolean dot = true;
    /** Pastel gradient lettering instead of white. */
    public boolean gradient = false;
    /** Bound toggle key on the right of each pill. */
    public boolean showKeys = true;

    @Override
    protected void sanitize() {
        hudX = snap(hudX, 0, 1, 0);
        hudY = snap(hudY, 0, 1, 0);
        if (sort == null) sort = Sort.LENGTH;
    }
}
