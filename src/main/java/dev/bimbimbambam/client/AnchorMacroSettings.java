package dev.bimbimbambam.client;

/** Anchor Macro: after you place a respawn anchor, charge it once with glowstone and blow it with a totem. */
public final class AnchorMacroSettings extends ModuleSettings {
    /**
     * INSTANT: charge, (shield,) blow all go out right after the placement, in the same tick.
     * TICK: one step per tick (plus {@link #stepDelay}), still without waiting for the server.
     */
    public enum Speed { INSTANT, TICK }

    public Speed speed = Speed.INSTANT;
    /** TICK only: extra ticks between steps. */
    public int stepDelay = 0;
    /** Select the slot you held before once the anchor is blown (off: keep the totem in hand). */
    public boolean switchBack = false;

    @Override
    protected void sanitize() {
        if (speed == null) speed = Speed.INSTANT;
        stepDelay = (int) snap(stepDelay, 0, 10, 1);
    }
}
