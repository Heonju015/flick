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
    void lagSanitizeForcesOffAndClamps() {
        ModSettings s = new ModSettings();
        s.lag.enabled = true;
        s.lag.mode = null;
        s.lag.delayMs = 5000;
        s.lag.jitterMs = -4;
        s.lag.maxHeld = 9999;
        s.sanitize();
        assertFalse(s.lag.enabled);
        assertEquals(FakeLagMode.LATENCY, s.lag.mode);
        assertEquals(1000, s.lag.delayMs);
        assertEquals(0, s.lag.jitterMs);
        assertEquals(500, s.lag.maxHeld);
    }

    @Test
    void backTrackSanitizeClampsAndDefaults() {
        BackTrackSettings b = new BackTrackSettings();
        assertFalse(b.enabled);
        b.delayMs = 1;
        b.range = 99;
        b.target = null;
        b.color = null;
        b.sanitize();
        assertEquals(50, b.delayMs);
        assertEquals(8.0, b.range);
        assertEquals(BackTrackSettings.Target.LAST_HIT, b.target);
        assertEquals(BackTrackSettings.Color.RED, b.color);
        assertEquals(BackTrackSettings.COLOR_PRESETS.length, BackTrackSettings.Color.values().length);

        ModSettings missing = new ModSettings();
        missing.lag = null;
        missing.backtrack = null;
        missing.playerfreeze = null;
        missing.sanitize();
        assertNotNull(missing.lag);
        assertNotNull(missing.backtrack);
        assertNotNull(missing.playerfreeze);
    }
}
