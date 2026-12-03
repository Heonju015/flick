package dev.bimbimbambam.client;

/**
 * Aura: attacks the best target in range automatically when the attack cooldown is charged.
 * Vanilla 1.21.11 servers accept hits up to interaction range + 3.0 blocks (eye to hitbox,
 * {@code PlayerInteractEntityC2SPacket.canInteractWithEntityIn(..., 3.0)}), so {@link #MAX_RANGE}
 * is 6.0; anything past the vanilla 3.0 is a reach signal for an anticheat.
 */
public final class AuraSettings extends ModuleSettings {
    public static final double MIN_RANGE = 2.0, MAX_RANGE = 6.0, RANGE_STEP = 0.1;

    public enum Rotate { NONE, SMOOTH, SNAP }
    public enum Priority { DISTANCE, ANGLE, HEALTH }

    public double range = 3.0;
    /** Full cone width in degrees a target must be inside, measured from your current view. */
    public double fov = 120.0;
    /** Attack once the cooldown bar reaches this fraction. */
    public double cooldown = 0.95;
    public Rotate rotate = Rotate.SMOOTH;
    /** Degrees per second for {@link Rotate#SMOOTH}. */
    public double rotateSpeed = 540.0;
    public Priority priority = Priority.DISTANCE;
    public boolean players = true;
    public boolean mobs = false;
    public boolean skipTeammates = true;
    public boolean weaponOnly = true;

    @Override
    protected void sanitize() {
        range = snap(range, MIN_RANGE, MAX_RANGE, RANGE_STEP);
        fov = snap(fov, 30, 360, 10);
        cooldown = snap(cooldown, 0.5, 1.0, 0.05);
        rotateSpeed = snap(rotateSpeed, 90, 1800, 30);
        if (rotate == null) rotate = Rotate.SMOOTH;
        if (priority == null) priority = Priority.DISTANCE;
    }
}
