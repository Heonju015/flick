package dev.bimbimbambam.client;

/**
 * CrystalAura. Reach is vanilla's (block interaction range for placing, entity interaction range
 * for hits); there is no reach setting.
 */
public final class CrystalAuraSettings extends ModuleSettings {
    /**
     * COMBO: knockback hit, obsidian 2-3 ahead / 1 to the side, then place and break crystals on it
     * {@link #crystals} times, repeated for as long as the module is on. AUTO: the continuous
     * place/break loop around the nearest player.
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

    /** When a player hits you while CrystalAura is on, throw an ender pearl straight down. */
    public boolean pearlOnHit = true;
    public int pearlCooldownMs = 1000;

    // AUTO mode
    /** Only engage players within this distance (blocks). Not a reach: hits still need vanilla reach. */
    public double targetRange = 8.0;
    /** Crystals and placements closer than this to you are skipped. */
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
        pearlCooldownMs = (int) snap(pearlCooldownMs, 250, 5000, 250);
        targetRange = snap(targetRange, 4, 12, 0.5);
        selfDistance = snap(selfDistance, 0, 6, 0.5);
        maxTargetDistance = snap(maxTargetDistance, 1, 6, 0.5);
        placeDelay = (int) snap(placeDelay, 0, 20, 1);
        breakDelay = (int) snap(breakDelay, 0, 20, 1);
    }
}
