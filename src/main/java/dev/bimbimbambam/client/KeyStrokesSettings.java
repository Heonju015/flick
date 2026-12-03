package dev.bimbimbambam.client;

/** Key Strokes HUD: W A S D, LMB / RMB with clicks per second, and space bar. */
public final class KeyStrokesSettings extends ModuleSettings {
    /** Top-left corner as a percentage of the scaled screen. */
    public double x = 2;
    public double y = 30;
    public double scale = 1.0;
    public boolean showCps = true;
    public boolean showSpace = true;

    @Override
    protected void sanitize() {
        x = snap(x, 0, 100, 0);
        y = snap(y, 0, 100, 0);
        scale = snap(scale, 0.5, 2.0, 0.05);
    }
}
