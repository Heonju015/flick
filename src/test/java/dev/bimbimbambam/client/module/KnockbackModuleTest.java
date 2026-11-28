package dev.bimbimbambam.client.module;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class KnockbackModuleTest {
    @Test
    void hitWindow() {
        assertTrue(KnockbackModule.withinHitWindow(1000, 1000));
        assertTrue(KnockbackModule.withinHitWindow(1000 + KnockbackModule.HIT_WINDOW_MS, 1000));
        assertFalse(KnockbackModule.withinHitWindow(1001 + KnockbackModule.HIT_WINDOW_MS, 1000));
        assertFalse(KnockbackModule.withinHitWindow(999, 1000));                 // clock went backwards
        assertFalse(KnockbackModule.withinHitWindow(1000, Long.MIN_VALUE / 2));  // never hurt
    }
}
