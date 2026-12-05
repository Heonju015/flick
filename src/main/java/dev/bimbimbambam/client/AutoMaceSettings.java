package dev.bimbimbambam.client;

/**
 * AutoMace module settings: aim at and smash a mace target while falling, pick a mace from the
 * hotbar, optionally cancel the Elytra into the fall and stun-slam shielded players.
 *
 * <p>account-risk: this swaps slots, rotates and attacks for you; on an anticheat server any of it
 * can flag. Use an alt.
 */
public final class AutoMaceSettings {
    public static final double MIN_AIM_RANGE = 3.0;
    public static final double MAX_AIM_RANGE = 8.0;
    public static final double AIM_RANGE_STEP = 0.5;
    public static final int MIN_EXTRA_DELAY = -5;
    public static final int MAX_EXTRA_DELAY = 5;
    public static final int MIN_AIM_SPEED = 90;
    public static final int MAX_AIM_SPEED = 1080;
    public static final int AIM_SPEED_STEP = 30;
    /** AUTO prefers Breach once the target's armor points reach this; Density below it. */
    public static final int BREACH_ARMOR_THRESHOLD = 8; // unverified: tune against the armor you fight

    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;

    // Aim
    public boolean aim = true;
    public boolean silentAim = true;
    public double aimRange = 5.0;
    /** Turn only the body/head (what the server and other players see), and only on the tick a hit
     *  fires: the rotation goes out right before the attack, then eases back to the camera at
     *  {@link #aimSpeed}. The camera stays put. Overrides {@link #silentAim}. */
    public boolean smoothAim = true;
    /** Speed the body/head turns back to the camera after a hit, degrees per second. */
    public int aimSpeed = 540;

    // Attack
    public boolean attack = true;
    /** Ticks added after the normal cooldown for non-smash hits; negative hits early. A real smash
     *  bypasses the cooldown and this value (vanilla behaviour). */
    public int extraDelayTicks = 0;

    // Mace selection
    public boolean smashOnly = true;
    public MaceSelection selection = MaceSelection.AUTO;
    public MaceType maceType = MaceType.DENSITY;
    public int maceTypeKey = ModSettings.UNBOUND;

    // Auto Unequip Elytra
    public boolean autoUnequipElytra = false;
    public boolean reEquipElytra = true;

    // Stun Slam
    public boolean stunSlam = true;
    /** 0..100 chance the axe-then-mace sequence fires on a shielded player. Not used by {@link #stunSlamOnly}. */
    public int stunSlamChance = 100;
    /** Attack only players with a raised shield, always via stun slam; everyone else is left alone. */
    public boolean stunSlamOnly = false;

    // Target filtering
    public boolean ignoreTeammates = true;

    void sanitize() {
        enabled = false; // combat features never auto-on after a restart
        aimRange = clampAimRange(aimRange);
        aimSpeed = clampAimSpeed(aimSpeed);
        extraDelayTicks = Math.max(MIN_EXTRA_DELAY, Math.min(MAX_EXTRA_DELAY, extraDelayTicks));
        stunSlamChance = Math.max(0, Math.min(100, stunSlamChance));
        if (selection == null) selection = MaceSelection.AUTO;
        if (maceType == null) maceType = MaceType.DENSITY;
    }

    public static int clampAimSpeed(int speed) {
        int clamped = Math.max(MIN_AIM_SPEED, Math.min(MAX_AIM_SPEED, speed));
        return Math.round(clamped / (float) AIM_SPEED_STEP) * AIM_SPEED_STEP;
    }

    public static double clampAimRange(double range) {
        double clamped = Math.max(MIN_AIM_RANGE, Math.min(MAX_AIM_RANGE, range));
        return Math.round(clamped / AIM_RANGE_STEP) * AIM_RANGE_STEP;
    }
}
