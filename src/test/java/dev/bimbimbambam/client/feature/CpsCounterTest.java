package dev.bimbimbambam.client.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CpsCounterTest {
    @Test
    void countsLastSecondOnly() {
        CpsCounter c = new CpsCounter();
        c.click(0);
        c.click(500);
        c.click(900);
        assertEquals(3, c.get(950));
        assertEquals(2, c.get(1000)); // the click at 0 is exactly 1000 ms old: out
        assertEquals(0, c.get(5000));
    }

    @Test
    void ringBufferOverflowKeepsNewest() {
        CpsCounter c = new CpsCounter();
        for (int i = 0; i < 200; i++) c.click(10_000 + i);
        assertEquals(64, c.get(10_200)); // capped by the buffer, never stale entries
    }
}
