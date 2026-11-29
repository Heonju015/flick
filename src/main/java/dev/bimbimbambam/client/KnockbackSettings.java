package dev.bimbimbambam.client;

/** Knockback module: drops velocity packets that follow a hit on you. */
public final class KnockbackSettings {
    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;

    void sanitize() {
    }
}
