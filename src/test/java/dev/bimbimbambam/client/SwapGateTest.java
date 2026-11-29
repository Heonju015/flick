package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import dev.bimbimbambam.client.SwapGate.Source;

class SwapGateTest {
    @Test
    void otherSourceWaitsForGap() {
        SwapGate gate = new SwapGate();
        assertTrue(gate.canSwap(Source.AUTOMACE, 0));
        gate.record(Source.SPEAR, 1000, 150);
        assertFalse(gate.canSwap(Source.AUTOMACE, 1149));
        assertTrue(gate.canSwap(Source.AUTOMACE, 1150));
    }

    @Test
    void sameSourceIsNotDelayed() {
        SwapGate gate = new SwapGate();
        gate.record(Source.AUTOMACE, 1000, 200);
        assertTrue(gate.canSwap(Source.AUTOMACE, 1001));
        assertFalse(gate.canSwap(Source.SPEAR, 1001));
    }

    @Test
    void randomGapStaysInRange() {
        SwapGate gate = new SwapGate();
        for (int i = 0; i < 200; i++) {
            gate.record(Source.SPEAR, 0);
            assertFalse(gate.canSwap(Source.AUTOMACE, SwapGate.MIN_GAP_MS - 1));
            assertTrue(gate.canSwap(Source.AUTOMACE, SwapGate.MAX_GAP_MS));
        }
    }
}
