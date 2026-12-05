package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PearlCatchTunerTest {
    @Test
    void chargeAboveAimsLower() {
        assertEquals(5f, PearlCatchTuner.adjust(4f, 0.1));
        assertEquals(7f, PearlCatchTuner.adjust(4f, 0.45));
        assertEquals(7f, PearlCatchTuner.adjust(4f, 2.0)); // step capped at 3
    }

    @Test
    void chargeBelowAimsHigher() {
        assertEquals(3f, PearlCatchTuner.adjust(4f, -0.05));
        assertEquals(2f, PearlCatchTuner.adjust(4f, -0.3));
    }

    @Test
    void staysInRange() {
        assertEquals(PearlCatchTuner.MAX_DROP, PearlCatchTuner.adjust(PearlCatchTuner.MAX_DROP, 1));
        assertEquals(PearlCatchTuner.MIN_DROP, PearlCatchTuner.adjust(PearlCatchTuner.MIN_DROP, -1));
    }

    @Test
    void settingsKeepADropPerServer() {
        PearlCatchSettings s = new PearlCatchSettings();
        assertEquals(4f, s.dropFor("a.example", 4f));
        s.drops.put("a.example", 99f);
        s.drops.put("b.example", null);
        s.sanitize();
        assertEquals(PearlCatchTuner.MAX_DROP, s.dropFor("a.example", 4f));
        assertEquals(4f, s.dropFor("b.example", 4f));
    }
}
