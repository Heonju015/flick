package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class SusChunkSettingsTest {
    @Test
    void windowClampsAndSnaps() {
        assertEquals(SusChunkSettings.MIN_WINDOW, SusChunkSettings.clampWindow(0));
        assertEquals(SusChunkSettings.MAX_WINDOW, SusChunkSettings.clampWindow(99999));
        assertEquals(500, SusChunkSettings.clampWindow(510)); // snapped to the 50-step
    }

    @Test
    void sanitizeRepairs() {
        SusChunkSettings s = new SusChunkSettings();
        s.windowMs = 99999;
        s.color = 0x11223344;
        s.sanitize();
        assertEquals(SusChunkSettings.MAX_WINDOW, s.windowMs);
        assertEquals(0x223344, s.color);
    }
}
