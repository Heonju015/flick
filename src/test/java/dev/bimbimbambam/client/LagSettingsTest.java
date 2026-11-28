package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LagSettingsTest {
    @Test
    void defaults() {
        ModSettings s = new ModSettings().sanitize();
        assertFalse(s.lag.enabled);
        assertTrue(s.lag.freezePlayers);
        assertTrue(s.lag.delayOutgoing);
        assertFalse(s.lag.backtrack);
        assertEquals(300, s.lag.backtrackLatencyMs);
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
        s.lag.backtrack = true;
        s.lag.freezePlayers = true;      // can't combine: freeze yields
        s.lag.backtrackLatencyMs = 5000;
        s.lag.serverPosColor = 0xAB123456;
        s.sanitize();
        assertFalse(s.lag.freezePlayers);
        assertEquals(LagSettings.MAX_BACKTRACK_MS, s.lag.backtrackLatencyMs);
        assertEquals(0x123456, s.lag.serverPosColor);
    }
}
