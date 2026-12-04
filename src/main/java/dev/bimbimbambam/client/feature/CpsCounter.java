package dev.bimbimbambam.client.feature;

/** Clicks within the last second, kept in a fixed ring buffer (no allocation per click). */
public final class CpsCounter {
    private static final long WINDOW_MS = 1000;
    private final long[] times = new long[64];
    private int head, size;

    public synchronized void click(long nowMs) {
        times[head] = nowMs;
        head = (head + 1) % times.length;
        if (size < times.length) size++;
    }

    public synchronized int get(long nowMs) {
        int count = 0;
        for (int i = 0; i < size; i++) {
            long t = times[Math.floorMod(head - 1 - i, times.length)];
            if (nowMs - t >= WINDOW_MS) break; // newest first: everything after is older
            count++;
        }
        return count;
    }
}
