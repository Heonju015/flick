package dev.bimbimbambam.client;

/** BackTrack: delays incoming server packets so your target stays where it was while it backs off. */
public final class BackTrackSettings extends ModuleSettings {
    /** Swatches offered for outline colors (RGB); also used by ESP. */
    public static final int[] COLOR_PRESETS = {
            0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5555FF, 0xAA55FF, 0xFFFFFF
    };

    public enum Target { LAST_HIT, NEAREST }

    /** Names line up with {@link #COLOR_PRESETS}. */
    public enum Color {
        RED, ORANGE, YELLOW, GREEN, CYAN, BLUE, PURPLE, WHITE;

        public int rgb() {
            return COLOR_PRESETS[ordinal()];
        }
    }

    public int delayMs = 300;
    /** Only hold while the target's real position is within this distance of you (blocks). */
    public double range = 6.0;
    public Target target = Target.LAST_HIT;
    /** LAST_HIT: keep the target this long after your last hit on it. */
    public int combatMs = 1500;
    /** Release as soon as the target's real position is closer to you than the one you see. */
    public boolean onlyRetreating = true;
    /** Release everything the moment the server reports damage or knockback on you. */
    public boolean flushOnHurt = true;
    public boolean renderRealPos = true;
    public Color color = Color.RED;

    @Override
    protected void sanitize() {
        delayMs = (int) snap(delayMs, 50, 1000, 25);
        range = snap(range, 3, 8, 0.5);
        combatMs = (int) snap(combatMs, 500, 5000, 250);
        if (target == null) target = Target.LAST_HIT;
        if (color == null) color = Color.RED;
    }
}
