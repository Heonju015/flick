package dev.bimbimbambam.client;

/** Anchor Macro: after you place a respawn anchor, charge it once with glowstone and blow it with a totem. */
public final class AnchorMacroSettings extends ModuleSettings {
    /** Ticks between steps. */
    public int stepDelay = 0;
    /** Select the slot you held before once the anchor is blown (off: keep the totem in hand). */
    public boolean switchBack = false;

    @Override
    protected void sanitize() {
        stepDelay = (int) snap(stepDelay, 0, 10, 1);
    }
}
