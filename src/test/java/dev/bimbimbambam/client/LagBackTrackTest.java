package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class LagBackTrackTest {
    @Test
    void queueReleasesInOrderAtDeadline() {
        PacketDelayQueue<String> q = new PacketDelayQueue<>(8);
        q.offer("a", 0, 100);
        q.offer("b", 10, 100);
        List<String> out = new ArrayList<>();
        assertEquals(0, q.releaseDue(99, out::add));
        assertEquals(1, q.releaseDue(100, out::add));
        assertEquals(1, q.releaseDue(110, out::add));
        assertEquals(List.of("a", "b"), out);
        assertTrue(q.isEmpty());
    }

    @Test
    void queueEvictsOldestWhenFull() {
        PacketDelayQueue<Integer> q = new PacketDelayQueue<>(2);
        assertNull(q.offer(1, 0, 50));
        assertNull(q.offer(2, 0, 50));
        assertEquals(1, q.offer(3, 0, 50));
        List<Integer> out = new ArrayList<>();
        assertEquals(2, q.releaseAll(out::add));
        assertEquals(List.of(2, 3), out);
        assertThrows(IllegalArgumentException.class, () -> new PacketDelayQueue<>(0));
    }

    @Test
    void historyReturnsNewestSampleOldEnough() {
        DelayedHistory<String> h = new DelayedHistory<>();
        assertNull(h.delayed(0, 100));
        h.add(0, "p0");
        h.add(50, "p50");
        h.add(100, "p100");
        h.add(150, "p150");
        assertEquals("p50", h.delayed(150, 100));
        assertEquals("p100", h.delayed(200, 100));
        // Nothing old enough yet: the oldest remaining sample is returned.
        assertEquals("p100", h.delayed(120, 100));
    }

    @Test
    void clampsSnapToStep() {
        assertEquals(50, LagSettings.clampDelay(0));
        assertEquals(2000, LagSettings.clampDelay(9999));
        assertEquals(250, LagSettings.clampDelay(240));
        assertEquals(50, BackTrackSettings.clampLatency(-5));
        assertEquals(1000, BackTrackSettings.clampLatency(1400));
        assertEquals(0, LagSettings.clampOffset(-10));
        assertEquals(500, LagSettings.clampOffset(900));
        assertEquals(125, LagSettings.clampOffset(130));
    }

    @Test
    void sanitizeRepairsMissingMode() {
        ModSettings s = new ModSettings();
        s.lag.mode = null;
        s.lag.transmissionOffsetMs = 9999;
        s.sanitize();
        assertEquals(FakeLagMode.LATENCY, s.lag.mode);
        assertEquals(500, s.lag.transmissionOffsetMs);
    }

    @Test
    void sanitizeForcesLagOffAndMasksColor() {
        ModSettings s = new ModSettings();
        s.lag.enabled = true;
        s.lag.delayMs = 5000;
        s.backtrack.serverPosColor = 0xAB123456;
        s.backtrack.latencyMs = 1;
        s.sanitize();
        assertFalse(s.lag.enabled);
        assertEquals(2000, s.lag.delayMs);
        assertEquals(0x123456, s.backtrack.serverPosColor);
        assertEquals(50, s.backtrack.latencyMs);

        ModSettings missing = new ModSettings();
        missing.lag = null;
        missing.backtrack = null;
        missing.sanitize();
        assertNotNull(missing.lag);
        assertNotNull(missing.backtrack);
    }

    @Test
    void autoSendThresholdClampsToSteps() {
        assertEquals(0, LagSettings.clampAutoSend(-5));
        assertEquals(0, LagSettings.clampAutoSend(4));
        assertEquals(10, LagSettings.clampAutoSend(6));
        assertEquals(LagSettings.MAX_AUTO_SEND, LagSettings.clampAutoSend(99999));
        LagSettings s = new LagSettings();
        s.autoSendThreshold = 1234;
        s.sanitize();
        assertEquals(LagSettings.MAX_AUTO_SEND, s.autoSendThreshold);
        assertFalse(s.movementOnly);
        assertFalse(s.showServerPos);
    }
}
