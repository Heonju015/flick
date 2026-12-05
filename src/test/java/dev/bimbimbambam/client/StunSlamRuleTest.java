package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import org.junit.jupiter.api.Test;

class StunSlamRuleTest {
    @Test
    void onlyModeSkipsTargetsWithoutRaisedShield() {
        assertTrue(StunSlamRule.skipsHit(true, true, false, true));
        assertFalse(StunSlamRule.skipsHit(true, true, true, true));
    }

    @Test
    void onlyModeSkipsWhenNoAxe() {
        assertTrue(StunSlamRule.skipsHit(true, true, true, false));
    }

    @Test
    void onlyModeNeedsStunSlamEnabled() {
        assertFalse(StunSlamRule.skipsHit(false, true, false, false));
        assertFalse(StunSlamRule.stunSlams(false, true, true, true, () -> true));
    }

    @Test
    void normalModeNeverSkips() {
        assertFalse(StunSlamRule.skipsHit(true, false, false, false));
    }

    @Test
    void onlyModeIgnoresChance() {
        assertTrue(StunSlamRule.stunSlams(true, true, true, true, () -> fail("chance must not be rolled")));
    }

    @Test
    void normalModeUsesChance() {
        assertTrue(StunSlamRule.stunSlams(true, false, true, true, () -> true));
        assertFalse(StunSlamRule.stunSlams(true, false, true, true, () -> false));
    }

    @Test
    void noStunSlamWithoutRaisedShieldOrAxe() {
        assertFalse(StunSlamRule.stunSlams(true, false, false, true, () -> fail("not rolled")));
        assertFalse(StunSlamRule.stunSlams(true, false, true, false, () -> fail("not rolled")));
    }
}
