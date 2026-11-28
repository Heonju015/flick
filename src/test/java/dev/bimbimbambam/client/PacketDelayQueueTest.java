package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class PacketDelayQueueTest {
    private static final long MS = 1_000_000L;

    @Test
    void holdsUntilDelayElapses() {
        PacketDelayQueue<String> q = new PacketDelayQueue<>(16);
        q.offer("a", 0, 200 * MS);
        List<String> out = new ArrayList<>();
        assertEquals(0, q.releaseDue(199 * MS, out::add));
        assertEquals(1, q.releaseDue(200 * MS, out::add));
        assertEquals(List.of("a"), out);
    }

    @Test
    void loweredDelayNeverReorders() {
        PacketDelayQueue<String> q = new PacketDelayQueue<>(16);
        q.offer("slow", 0, 500 * MS);
        q.offer("fast", 10 * MS, 50 * MS); // due at 60 ms, but behind "slow"
        List<String> out = new ArrayList<>();
        assertEquals(0, q.releaseDue(100 * MS, out::add));
        assertEquals(2, q.releaseDue(500 * MS, out::add));
        assertEquals(List.of("slow", "fast"), out);
    }

    @Test
    void releaseAllKeepsOrder() {
        PacketDelayQueue<Integer> q = new PacketDelayQueue<>(16);
        for (int i = 0; i < 5; i++) q.offer(i, 0, 1000 * MS);
        List<Integer> out = new ArrayList<>();
        assertEquals(5, q.releaseAll(out::add));
        assertEquals(List.of(0, 1, 2, 3, 4), out);
        assertEquals(0, q.size());
    }

    @Test
    void fullQueueEvictsOldest() {
        PacketDelayQueue<String> q = new PacketDelayQueue<>(2);
        assertNull(q.offer("a", 0, MS));
        assertNull(q.offer("b", 0, MS));
        assertEquals("a", q.offer("c", 0, MS));
        assertEquals(2, q.size());
    }

    @Test
    void nanoTimeWrapAround() {
        PacketDelayQueue<String> q = new PacketDelayQueue<>(4);
        long now = Long.MAX_VALUE - 50 * MS;
        q.offer("a", now, 100 * MS); // release time overflows past Long.MAX_VALUE
        List<String> out = new ArrayList<>();
        assertEquals(0, q.releaseDue(now + 10 * MS, out::add));
        assertEquals(1, q.releaseDue(now + 100 * MS, out::add));
    }

    @Test
    void rejectsZeroCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new PacketDelayQueue<String>(0));
    }
}
