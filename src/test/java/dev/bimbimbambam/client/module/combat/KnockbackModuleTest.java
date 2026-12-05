package dev.bimbimbambam.client.module.combat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class KnockbackModuleTest {
    @Test
    void hitWindow() {
        assertTrue(KnockbackModule.withinHitWindow(1000, 1000));
        assertTrue(KnockbackModule.withinHitWindow(1250, 1000));
        assertFalse(KnockbackModule.withinHitWindow(1251, 1000));
        assertFalse(KnockbackModule.withinHitWindow(999, 1000));
    }
}
