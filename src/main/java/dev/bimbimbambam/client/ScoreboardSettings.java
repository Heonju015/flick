package dev.bimbimbambam.client;

/** Scoreboard: move / resize the sidebar scoreboard (HUD editor). */
public final class ScoreboardSettings extends ModuleSettings {
    public static final double DEFAULT_X = 1.0, DEFAULT_Y = 0.5;

    public double hudX = DEFAULT_X;
    public double hudY = DEFAULT_Y;
    public double hudScale = 1.0;

    @Override
    protected void sanitize() {
        hudX = snap(hudX, 0, 1, 0);
        hudY = snap(hudY, 0, 1, 0);
        hudScale = snap(hudScale, 0.5, 2.0, 0.05);
    }
}
