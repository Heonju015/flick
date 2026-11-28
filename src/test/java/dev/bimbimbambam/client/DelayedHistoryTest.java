package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class DelayedHistoryTest {
    @Test
    void emptyIsNull() {
        assertNull(new DelayedHistory<String>().delayed(1000, 300));
    }

    @Test
    void returnsValueFromLatencyAgo() {
        DelayedHistory<Integer> h = new DelayedHistory<>();
        for (int t = 0; t <= 1000; t += 50) h.add(t, t);
        assertEquals(700, h.delayed(1000, 300));
        assertEquals(750, h.delayed(1050, 300)); // older samples were pruned, still correct
    }

    @Test
    void youngHistoryHoldsOldest() {
        DelayedHistory<Integer> h = new DelayedHistory<>();
        h.add(0, 0);
        h.add(50, 50);
        assertEquals(0, h.delayed(100, 300));
    }

    @Test
    void betweenSamplesUsesOlderOne() {
        DelayedHistory<Integer> h = new DelayedHistory<>();
        h.add(0, 0);
        h.add(100, 100);
        h.add(200, 200);
        assertEquals(100, h.delayed(450, 300)); // cutoff 150
    }
}
