package dev.bimbimbambam.client;

/**
 * Hit Select: drops your own left-click attacks that would be wasted or hand the trade away,
 * so you keep sprint and only land the hits that count.
 */
public final class HitSelectSettings extends ModuleSettings {
    /**
     * PAUSE: skip while the target is still in its hurt animation (the server ignores most of
     * that damage anyway). FIRST_HIT: also skip until the target has hit you or turns away, so you
     * take the first hit and trade on your knockback instead of theirs.
     */
    public enum Mode { PAUSE, FIRST_HIT }

    public Mode mode = Mode.PAUSE;
    /** Skip unless the attack cooldown is at least this charged. 0 disables the check. */
    public double minCooldown = 0.9;

    @Override
    protected void sanitize() {
        if (mode == null) mode = Mode.PAUSE;
        minCooldown = snap(minCooldown, 0.0, 1.0, 0.05);
    }
}
