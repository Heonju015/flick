package dev.bimbimbambam.client;

/** CrystalAura: places end crystals next to a target and breaks them. */
public final class CrystalAuraSettings extends ModuleSettings {
    /** Only engage players within this distance (blocks). */
    public double targetRange = 8.0;
    /** Max eye distance to the block a crystal is placed on / the crystal hit. */
    public double placeRange = 4.5;
    /** Crystals and placements closer than this to you are skipped so you don't blow yourself up. */
    public double selfDistance = 3.0;
    /** Placements farther than this from the target are not considered. */
    public double maxTargetDistance = 3.0;
    public int placeDelay = 2;
    public int breakDelay = 1;
    public boolean autoSwitch = true;
    public boolean place = true;
    public boolean breakCrystals = true;

    @Override
    protected void sanitize() {
        targetRange = snap(targetRange, 4, 12, 0.5);
        placeRange = snap(placeRange, 2, 6, 0.1);
        selfDistance = snap(selfDistance, 0, 6, 0.5);
        maxTargetDistance = snap(maxTargetDistance, 1, 6, 0.5);
        placeDelay = (int) snap(placeDelay, 0, 20, 1);
        breakDelay = (int) snap(breakDelay, 0, 20, 1);
    }
}
