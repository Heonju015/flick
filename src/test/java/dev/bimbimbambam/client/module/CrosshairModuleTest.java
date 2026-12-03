package dev.bimbimbambam.client.module;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CrosshairModuleTest {
    @Test
    void crossIsSquareAndSymmetric() {
        boolean[][] g = CrosshairModule.cross(4, 1, 2, true, false);
        assertEquals(13, g.length);
        assertEquals(13, g[0].length);
        assertTrue(g[6][6]);          // centre dot
        assertFalse(g[6][5]);         // gap next to the centre
        assertTrue(g[6][0]);          // left arm end
        assertTrue(g[0][6]);          // top arm end
        assertTrue(g[12][6]);         // bottom arm end
    }

    @Test
    void tStyleDropsTheTopArm() {
        boolean[][] g = CrosshairModule.cross(4, 1, 2, false, true);
        assertFalse(g[0][6]);
        assertTrue(g[12][6]);
        assertFalse(g[6][6]);         // no dot
    }

    @Test
    void zeroLengthIsJustADot() {
        boolean[][] g = CrosshairModule.cross(0, 2, 3, false, false);
        assertEquals(8, g.length);
        assertTrue(g[3][3] && g[4][4]);
    }
}
