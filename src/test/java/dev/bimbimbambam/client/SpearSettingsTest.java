package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.bimbimbambam.client.SpearSettings.Priority;

class SpearSettingsTest {
    private static final int NONE = -1;

    @Test
    void noSpear() {
        int[] tiers = {NONE, NONE, NONE, NONE, NONE, NONE, NONE, NONE, NONE};
        assertEquals(-1, SpearSettings.pickSlot(tiers, Priority.STRONGEST));
        assertEquals(-1, SpearSettings.pickSlot(tiers, Priority.FIRST_SLOT));
    }

    @Test
    void strongestWinsTiesGoLeft() {
        int[] tiers = {NONE, 1, NONE, 6, NONE, 6, 4, NONE, NONE};
        assertEquals(3, SpearSettings.pickSlot(tiers, Priority.STRONGEST));
    }

    @Test
    void firstSlotIgnoresTier() {
        int[] tiers = {NONE, 1, NONE, 6, NONE, NONE, NONE, NONE, NONE};
        assertEquals(1, SpearSettings.pickSlot(tiers, Priority.FIRST_SLOT));
    }

    @Test
    void unknownSpearStillUsable() {
        int[] tiers = {NONE, NONE, 0, NONE, NONE, NONE, NONE, NONE, NONE};
        assertEquals(2, SpearSettings.pickSlot(tiers, Priority.STRONGEST));
    }
}
