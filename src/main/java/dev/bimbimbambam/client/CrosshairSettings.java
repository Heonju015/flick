package dev.bimbimbambam.client;

/** Crosshair: replace the vanilla crosshair with a preset or a custom one. */
public final class CrosshairSettings extends ModuleSettings {
    public enum Preset { PVP, CLASSIC, DOT, T_SHAPE, CIRCLE, X, BRACKETS, CHEVRON, HEART, CUSTOM }
    public enum Color { WHITE, THEME, PINK, MINT, SKY, YELLOW, RED, BLACK, RAINBOW }

    public Preset preset = Preset.PVP;
    public Color color = Color.WHITE;
    public int opacity = 100;
    /** GUI pixels per crosshair pixel. */
    public double size = 1.0;
    /** Thin dark border so it shows on bright backgrounds. */
    public boolean outline = false;

    // CUSTOM
    public int length = 4;
    public int thickness = 1;
    public int gap = 2;
    public boolean dot = true;
    /** No top arm. */
    public boolean tStyle = false;

    @Override
    protected void sanitize() {
        if (preset == null) preset = Preset.PVP;
        if (color == null) color = Color.WHITE;
        opacity = (int) snap(opacity, 10, 100, 5);
        size = snap(size, 0.5, 3.0, 0.25);
        length = (int) snap(length, 0, 10, 1);
        thickness = (int) snap(thickness, 1, 4, 1);
        gap = (int) snap(gap, 0, 8, 1);
    }
}
