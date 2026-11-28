package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LagBackTrackSettingsTest {
    @Test
    void defaults() {
        ModSettings s = new ModSettings().sanitize();
        assertFalse(s.lag.enabled);
        assertTrue(s.lag.freezePlayers);
        assertTrue(s.lag.delayOutgoing);
        assertTrue(s.lag.flushOnAttack);
        assertFalse(s.backtrack.enabled);
        assertEquals(300, s.backtrack.latencyMs);
        assertEquals(200, s.lag.delayMs);
        assertEquals(ModSettings.UNBOUND, s.lag.toggleKey);
    }

    @Test
    void clampAndSnap() {
        assertEquals(LagSettings.MIN_DELAY_MS, LagSettings.clampDelay(-5));
        assertEquals(LagSettings.MAX_DELAY_MS, LagSettings.clampDelay(99999));
        assertEquals(250, LagSettings.clampDelay(260));
        assertEquals(300, LagSettings.clampDelay(280));
    }

    @Test
    void sanitizeRepairsMissingAndBadValues() {
        ModSettings s = new ModSettings();
        s.lag = null;
        s.sanitize();
        assertEquals(200, s.lag.delayMs);

        s.lag.delayMs = 0;
        s.lag.toggleKey = s.menuKey; // collides with menu: menu wins
        s.sanitize();
        assertEquals(LagSettings.MIN_DELAY_MS, s.lag.delayMs);
        assertEquals(ModSettings.UNBOUND, s.lag.toggleKey);
    }

    @Test
    void backtrackSanitize() {
        ModSettings s = new ModSettings();
        s.backtrack = null;
        s.sanitize();
        assertEquals(300, s.backtrack.latencyMs);

        s.backtrack.latencyMs = 5000;
        s.backtrack.serverPosColor = 0xAB123456;
        s.sanitize();
        assertEquals(BackTrackSettings.MAX_LATENCY_MS, s.backtrack.latencyMs);
        assertEquals(0x123456, s.backtrack.serverPosColor);
    }

    @Test
    void moduleKeysUnboundAndConflictFree() {
        ModSettings s = new ModSettings().sanitize();
        for (KeySlot slot : new KeySlot[] {KeySlot.FLICK_TOGGLE, KeySlot.SPEAR_TOGGLE, KeySlot.LAG_TOGGLE, KeySlot.BACKTRACK_TOGGLE, KeySlot.KNOCKBACK_TOGGLE}) {
            assertEquals(ModSettings.UNBOUND, slot.get(s));
        }
        final int keyK = 75;
        assertEquals(ModSettings.RebindResult.ASSIGNED, s.rebind(KeySlot.SPEAR_TOGGLE, keyK));
        // Same key on another module swaps: Spear goes back to unbound.
        assertEquals(ModSettings.RebindResult.SWAPPED, s.rebind(KeySlot.BACKTRACK_TOGGLE, keyK));
        assertEquals(keyK, s.backtrack.toggleKey);
        assertEquals(ModSettings.UNBOUND, s.spear.toggleKey);
    }

    @Test
    void lagNeverStartsEnabled() {
        ModSettings s = new ModSettings();
        s.lag.enabled = true; // saved as on in the last session
        s.sanitize();
        assertFalse(s.lag.enabled);
    }
}
