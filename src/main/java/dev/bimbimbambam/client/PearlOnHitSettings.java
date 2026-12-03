package dev.bimbimbambam.client;

/** Pearl on Hit: when someone hits you, throw an ender pearl at the ground. */
public final class PearlOnHitSettings extends ModuleSettings {
    /** Only react to hits from players (not mobs, arrows from skeletons, fall damage...). */
    public boolean playersOnly = true;
    /** Throw pitch in degrees; 90 = straight down at your feet. */
    public double pitch = 90;
    /** Minimum time between throws. */
    public int cooldownMs = 1000;
    /** Only throw while your health (incl. absorption) is at or below this; 0 = always. */
    public double healthBelow = 0;
    /** Re-select the slot you were holding after the throw. */
    public boolean switchBack = true;

    @Override
    protected void sanitize() {
        pitch = snap(pitch, 30, 90, 5);
        cooldownMs = (int) snap(cooldownMs, 250, 5000, 250);
        healthBelow = snap(healthBelow, 0, 40, 1);
    }
}
