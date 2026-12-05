package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class RotationsTest {
    private static final float EPS = 1.0e-4f;

    @Test
    void cardinalDirectionsMatchMinecraftYaw() {
        assertEquals(0f, Rotations.yawToward(0, 0, 0, 5), EPS);     // +Z south
        assertEquals(90f, Rotations.yawToward(0, 0, -5, 0), EPS);   // -X west
        assertEquals(-90f, Rotations.yawToward(0, 0, 5, 0), EPS);   // +X east
        assertEquals(180f, Math.abs(Rotations.yawToward(0, 0, 0, -5)), EPS); // -Z north
    }

    @Test
    void yawLookVectorPointsAtDestination() {
        float yaw = Rotations.yawToward(2, 3, 7, -1);
        double rad = Math.toRadians(yaw);
        double lx = -Math.sin(rad), lz = Math.cos(rad);
        double dx = 5, dz = -4, len = Math.hypot(dx, dz);
        assertEquals(dx / len, lx, 1e-6);
        assertEquals(dz / len, lz, 1e-6);
    }

    @Test
    void nearestEquivalentAvoidsFullTurns() {
        assertEquals(720f + 10f, Rotations.nearestEquivalent(725f, 10f), EPS);
        assertEquals(-360f + 170f, Rotations.nearestEquivalent(-190f, 170f), EPS);
        assertEquals(185f, Rotations.nearestEquivalent(170f, -175f), EPS);
    }

    @Test
    void coincidentPointsRejected() {
        assertThrows(IllegalArgumentException.class, () -> Rotations.yawToward(1, 1, 1, 1));
    }
}
