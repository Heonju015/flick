package dev.bimbimbambam.client;

/** Target HUD: card with the last player you hit. Position is set in the HUD editor. */
public final class TargetHudSettings extends ModuleSettings {
    public static final double DEFAULT_X = 0.5, DEFAULT_Y = 0.06;

    public double hudX = DEFAULT_X;
    public double hudY = DEFAULT_Y;
    /** Size set in the HUD editor. */
    public double hudScale = 1.0;
    /** Seconds the card stays after your last hit. */
    public int timeoutSec = 8;
    public boolean showHead = true;
    public boolean showArmor = true;

    @Override
    protected void sanitize() {
        hudX = snap(hudX, 0, 1, 0);
        hudY = snap(hudY, 0, 1, 0);
        hudScale = snap(hudScale, 0.5, 2.0, 0.05);
        timeoutSec = (int) snap(timeoutSec, 2, 30, 1);
    }
}
