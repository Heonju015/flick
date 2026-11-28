package dev.bimbimbambam.client;

/** Settings of the Knockback module. Nested under "knockback" in the config file. */
public final class KnockbackSettings {
    public boolean enabled = false;
    /** Toggles {@link #enabled} in game. Unbound by default. */
    public int toggleKey = ModSettings.UNBOUND;

    void sanitize() {
    }
}
