package dev.bimbimbambam.client.feature;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.minecraft.util.math.Box;

class OcclusionCullingTest {
    /** Opaque blocks at the given positions, air elsewhere. */
    private static OcclusionCulling.Opacity blocks(int[]... positions) {
        Set<Long> set = new HashSet<>();
        for (int[] p : positions) set.add(key(p[0], p[1], p[2]));
        return (x, y, z) -> set.contains(key(x, y, z));
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x1FFFFF) | (((long) y & 0x1FFFFF) << 21) | (((long) z & 0x1FFFFF) << 42);
    }

    /** A solid wall at z = wallZ, spanning x and y in [-r, r]. */
    private static OcclusionCulling.Opacity wall(int wallZ, int r) {
        return (x, y, z) -> z == wallZ && Math.abs(x) <= r && Math.abs(y) <= r;
    }

    private static final Box MOB = new Box(-0.3, 0, 9.7, 0.3, 1.8, 10.3); // a 0.6 x 1.8 mob at z = 10

    @Test
    void openAirIsVisible() {
        assertTrue(OcclusionCulling.test(blocks(), MOB, 0.5, 1.6, 0.5));
    }

    @Test
    void solidWallHides() {
        assertFalse(OcclusionCulling.test(wall(5, 20), MOB, 0.5, 1.6, 0.5));
    }

    @Test
    void partialCoverDoesNotHide() {
        // A pillar covering only the left part of the view: the right-hand corners stay in sight.
        assertTrue(OcclusionCulling.test(blocks(new int[] {-1, 0, 5}, new int[] {-1, 1, 5}, new int[] {-1, 2, 5}),
                MOB, 0.5, 1.6, 0.5));
    }

    @Test
    void pillarThatCoversTheWholeTargetHides() {
        // 1 block wide at 4.5 blocks covers more of the view than a 0.6-wide mob at 9.5 blocks.
        assertFalse(OcclusionCulling.test(blocks(new int[] {0, 0, 5}, new int[] {0, 1, 5}), MOB, 0.5, 1.6, 0.5));
    }

    @Test
    void holeInWallShowsTarget() {
        OcclusionCulling.Opacity w = wall(5, 20);
        OcclusionCulling.Opacity holed = (x, y, z) -> !(x == 0 && y == 1 && z == 5) && w.at(x, y, z);
        assertTrue(OcclusionCulling.test(holed, MOB, 0.5, 1.6, 0.5));
    }

    @Test
    void targetsOwnAndCameraOwnBlockAreIgnored() {
        // Opaque blocks at the camera's and the target's own positions do not block the ray.
        assertTrue(OcclusionCulling.clear(blocks(new int[] {0, 1, 0}, new int[] {0, 1, 10}), 0.5, 1.5, 0.5, 0.5, 1.5, 10.5));
    }

    @Test
    void diagonalRayIsBlockedOnlyByBlocksItCrosses() {
        // Ray from (0.5, 0.5, 0.5) to (5.5, 0.5, 5.5): passes through (k, 0, k) diagonally.
        assertFalse(OcclusionCulling.clear(blocks(new int[] {3, 0, 3}), 0.5, 0.5, 0.5, 5.5, 0.5, 5.5));
        assertTrue(OcclusionCulling.clear(blocks(new int[] {3, 0, 0}), 0.5, 0.5, 0.5, 5.5, 0.5, 5.5));
    }

    @Test
    void negativeCoordinates() {
        Box box = new Box(-10.3, -64, -10.3, -9.7, -62.2, -9.7);
        assertFalse(OcclusionCulling.test(wall(-5, 80), box, -0.5, -62.4, -0.5));
        assertTrue(OcclusionCulling.test(wall(-50, 80), box, -0.5, -62.4, -0.5));
    }
}
