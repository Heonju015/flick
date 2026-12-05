package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BodyRotationTest {
    @Test
    void idleWithoutGoal() {
        BodyRotation r = new BodyRotation();
        r.tick(10f, 5f, false, 0f, 0f, 540f);
        assertFalse(r.active());
    }

    @Test
    void startsAtCameraAndTurnsTowardGoal() {
        BodyRotation r = new BodyRotation();
        r.tick(0f, 0f, true, 90f, 0f, 360f);
        assertTrue(r.active());
        assertEquals(360f * BodyRotation.TICK_SECONDS, r.yaw(), 1e-4f); // first tick: one full-speed step
        assertEquals(0f, r.lerpYaw(0f), 1e-4f);
    }

    @Test
    void cameraIsIgnoredWhileThereIsAGoal() {
        BodyRotation r = new BodyRotation();
        for (int i = 0; i < 40; i++) r.tick(i * 7f, 0f, true, 90f, 30f, 540f);
        assertEquals(90f, r.yaw(), 0.05f);
        assertEquals(30f, r.pitch(), 0.05f);
    }

    @Test
    void turnsBackThenHandsOverToCamera() {
        BodyRotation r = new BodyRotation();
        for (int i = 0; i < 40; i++) r.tick(0f, 0f, true, 120f, -20f, 540f);
        r.tick(0f, 0f, false, 0f, 0f, 540f);
        assertTrue(r.active(), "one tick is not enough to come back from 120 degrees");
        for (int i = 0; i < 40 && r.active(); i++) r.tick(0f, 0f, false, 0f, 0f, 540f);
        assertFalse(r.active());
    }

    @Test
    void pitchIsClamped() {
        BodyRotation r = new BodyRotation();
        for (int i = 0; i < 40; i++) r.tick(0f, 0f, true, 0f, 120f, 1080f);
        assertEquals(89f, r.pitch(), 1e-4f);
    }

    @Test
    void resetDeactivates() {
        BodyRotation r = new BodyRotation();
        r.tick(0f, 0f, true, 45f, 0f, 540f);
        r.reset();
        assertFalse(r.active());
    }
}
