package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BaseScoreTest {
    private static BaseScore.Tally tally(String... blockEntities) {
        BaseScore.Tally t = new BaseScore.Tally();
        for (String id : blockEntities) t.add(BaseScore.blockEntityWeight(id), 64);
        return t;
    }

    @Test
    void weights() {
        assertEquals(BaseScore.CERTAIN, BaseScore.blockEntityWeight("minecraft:shulker_box"));
        assertEquals(BaseScore.STRONG, BaseScore.blockEntityWeight("minecraft:hopper"));
        assertEquals(BaseScore.WEAK, BaseScore.blockEntityWeight("minecraft:chest"));
        assertEquals(BaseScore.MARKER, BaseScore.blockEntityWeight("minecraft:bell"));
        assertEquals(BaseScore.NONE, BaseScore.blockEntityWeight("minecraft:campfire"));
        assertEquals(BaseScore.CERTAIN, BaseScore.blockWeight("minecraft:white_concrete"));
        assertEquals(BaseScore.CERTAIN, BaseScore.blockWeight("minecraft:lime_concrete_powder"));
        assertEquals(BaseScore.STRONG, BaseScore.blockWeight("minecraft:nether_portal"));
        assertEquals(BaseScore.MARKER, BaseScore.blockWeight("minecraft:reinforced_deepslate"));
        assertEquals(BaseScore.NONE, BaseScore.blockWeight("minecraft:stone"));
    }

    @Test
    void singleShulkerFlagsOnItsOwn() {
        BaseScore.Tally t = tally("minecraft:shulker_box");
        int own = BaseScore.score(t, false);
        assertTrue(BaseScore.flagged(t, own, own, 50));
    }

    @Test
    void shulkerStillCountsInsideVillage() {
        BaseScore.Tally t = tally("minecraft:shulker_box", "minecraft:bell");
        int own = BaseScore.score(t, true);
        assertTrue(BaseScore.flagged(t, own, own, 5));
    }

    @Test
    void villageHouseIsIgnored() {
        BaseScore.Tally t = tally("minecraft:bed", "minecraft:bed", "minecraft:chest", "minecraft:blast_furnace",
                "minecraft:smoker", "minecraft:barrel");
        int own = BaseScore.score(t, true);
        assertEquals(0, own);
        assertFalse(BaseScore.flagged(t, own, own, 5));
    }

    @Test
    void dungeonChestsStayBelowThreshold() {
        BaseScore.Tally t = tally("minecraft:chest", "minecraft:chest");
        int own = BaseScore.score(t, false);
        assertFalse(BaseScore.flagged(t, own, own, 5));
    }

    @Test
    void baseSplitOverChunkBordersAddsUp() {
        BaseScore.Tally a = tally("minecraft:chest", "minecraft:chest", "minecraft:furnace");
        BaseScore.Tally b = tally("minecraft:chest", "minecraft:barrel", "minecraft:hopper");
        int sa = BaseScore.score(a, false), sb = BaseScore.score(b, false);
        assertFalse(BaseScore.flagged(a, sa, sa, 8));
        assertTrue(BaseScore.flagged(a, sa, sa + sb, 8));
    }

    @Test
    void emptyChunkNextToBaseIsNotFlagged() {
        BaseScore.Tally empty = new BaseScore.Tally();
        assertFalse(BaseScore.flagged(empty, 0, 40, 5));
    }

    @Test
    void playerSpawnerIsCertain() {
        BaseScore.Tally t = new BaseScore.Tally();
        t.spawners = 1;
        int own = BaseScore.score(t, false);
        assertTrue(BaseScore.flagged(t, own, own, 50));
    }

    @Test
    void peakKeepsDataTheServerHidLater() {
        BaseScore.Tally seenUpClose = tally("minecraft:shulker_box", "minecraft:chest");
        seenUpClose.span(-40);
        BaseScore.Tally resentHidden = tally("minecraft:chest");
        resentHidden.keepPeak(seenUpClose);
        assertEquals(1, resentHidden.certain);
        assertEquals(-40, resentHidden.minY);
        assertTrue(resentHidden.certain());
    }
}
