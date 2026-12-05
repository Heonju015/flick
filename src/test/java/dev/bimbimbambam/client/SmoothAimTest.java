package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SmoothAimTest {
    @Test
    void fullSpeedFarFromTarget() {
        float[] d = SmoothAim.step(0f, 0f, 90f, 0f, 360f, 0.01f);
        assertEquals(3.6f, d[0], 1e-4f);
        assertEquals(0f, d[1], 1e-6f);
    }

    @Test
    void neverOvershoots() {
        float[] d = SmoothAim.step(0f, 0f, 0.5f, 0f, 10000f, 0.05f);
        assertEquals(0.5f, d[0], 1e-5f);
    }

    @Test
    void takesShortWayAroundTheWrap() {
        float[] d = SmoothAim.step(170f, 0f, -170f, 0f, 360f, 0.01f);
        assertTrue(d[0] > 0f, "170 -> -170 should turn +20, not -340");
    }

    @Test
    void axesArriveTogether() {
        float[] d = SmoothAim.step(0f, 0f, 60f, 30f, 360f, 0.01f);
        assertEquals(2f, d[0] / d[1], 1e-3f);
    }

    @Test
    void easesNearTargetButStillMoves() {
        float far = SmoothAim.step(0f, 0f, 90f, 0f, 360f, 0.01f)[0];
        float near = SmoothAim.step(0f, 0f, 5f, 0f, 360f, 0.01f)[0];
        assertTrue(near < far);
        assertTrue(near >= 360f * SmoothAim.MIN_SPEED_FRACTION * 0.01f - 1e-5f);
    }

    @Test
    void hitchIsCapped() {
        float[] d = SmoothAim.step(0f, 0f, 180f - 1f, 0f, 360f, 2f);
        assertEquals(360f * SmoothAim.MAX_DT_SECONDS, d[0], 1e-3f);
    }

    @Test
    void convergesWithinASecond() {
        float yaw = 0f, pitch = 0f;
        for (int i = 0; i < 144; i++) {
            float[] d = SmoothAim.step(yaw, pitch, 120f, -40f, 360f, 1f / 144f);
            yaw += d[0];
            pitch += d[1];
        }
        assertEquals(120f, yaw, 0.05f);
        assertEquals(-40f, pitch, 0.05f);
    }
}
