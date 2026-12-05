package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class PearlCatchSettingsTest {
    @Test
    void defaultsAreOffAndInstant() {
        PearlCatchSettings s = new PearlCatchSettings();
        assertFalse(s.enabled);
        assertEquals(PearlCatchMode.INSTANT, s.mode);
    }

    @Test
    void sanitizeRepairsValues() {
        PearlCatchSettings s = new PearlCatchSettings();
        s.mode = null;
        s.angle = 999;
        s.distance = 1;
        s.sanitize();
        assertEquals(PearlCatchMode.INSTANT, s.mode);
        assertEquals(PearlCatchSettings.MAX_ANGLE, s.angle);
        assertEquals(PearlCatchSettings.MIN_DISTANCE, s.distance);
        assertEquals(45, PearlCatchSettings.clampAngle(44));
    }
}
