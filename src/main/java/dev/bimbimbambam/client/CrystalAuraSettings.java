package dev.bimbimbambam.client;

/** CrystalAura: places end crystals next to a target and breaks them. */
public final class CrystalAuraSettings extends ModuleSettings {
    /**
     * COMBO: one sequence per activation: knockback hit, obsidian 2-3 ahead / 1 to the side, then
     * place and break crystals on it {@link #crystals} times. AUTO: the continuous place/break loop.
     */
    public enum Mode { COMBO, AUTO }
    public enum Weapon { SWORD, TOTEM, CURRENT }
    public enum Side { AUTO, RIGHT, LEFT }

    public Mode mode = Mode.COMBO;
    /** What the knockback hit is made with. */
    public Weapon weapon = Weapon.SWORD;
    /** Blocks ahead of you (facing direction) the obsidian goes; the other of 2/3 is the fallback. */
    public int forward = 3;
    public Side side = Side.AUTO;
    /** Crystals placed and broken on the obsidian per combo. */
    public int crystals = 3;
    /** Ticks between combo steps. */
    public int stepDelay = 1;
    /** Turn CrystalAura off when the combo finishes, so the module key runs one combo per press. */
    public boolean disableAfter = true;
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
        if (mode == null) mode = Mode.COMBO;
        if (weapon == null) weapon = Weapon.SWORD;
        if (side == null) side = Side.AUTO;
        forward = (int) snap(forward, 2, 3, 1);
        crystals = (int) snap(crystals, 1, 5, 1);
        stepDelay = (int) snap(stepDelay, 0, 10, 1);
        targetRange = snap(targetRange, 4, 12, 0.5);
        placeRange = snap(placeRange, 2, 6, 0.1);
        selfDistance = snap(selfDistance, 0, 6, 0.5);
        maxTargetDistance = snap(maxTargetDistance, 1, 6, 0.5);
        placeDelay = (int) snap(placeDelay, 0, 20, 1);
        breakDelay = (int) snap(breakDelay, 0, 20, 1);
    }
}
