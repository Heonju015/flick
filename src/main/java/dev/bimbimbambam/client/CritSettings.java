package dev.bimbimbambam.client;

/**
 * Criticals module: before each attack, send a tiny airborne up-then-down movement so the server
 * sees {@code fallDistance > 0 && !onGround} and counts the hit as a critical, even when you are
 * standing on the ground. Packet-based and server-visible; an anticheat can flag it.
 */
public final class CritSettings {
    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;

    void sanitize() {
    }
}
