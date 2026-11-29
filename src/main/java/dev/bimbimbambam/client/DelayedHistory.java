package dev.bimbimbambam.client;

import java.util.ArrayDeque;

/** Time-stamped samples; {@link #delayed} returns the newest sample at least {@code delayMs} old. */
public final class DelayedHistory<T> {
    private record Sample<T>(long timeMs, T value) {}

    private final ArrayDeque<Sample<T>> samples = new ArrayDeque<>();

    public void add(long timeMs, T value) {
        samples.addLast(new Sample<>(timeMs, value));
    }

    /**
     * Drops samples older than needed, keeping the newest one at or before {@code nowMs - delayMs}.
     * @return that sample's value, the oldest available one if none is old enough, or null when empty
     */
    public T delayed(long nowMs, long delayMs) {
        long cutoff = nowMs - delayMs;
        while (samples.size() >= 2) {
            Sample<T> first = samples.pollFirst();
            if (samples.peekFirst().timeMs() > cutoff) {
                samples.addFirst(first);
                break;
            }
        }
        Sample<T> head = samples.peekFirst();
        return head == null ? null : head.value();
    }

    public void clear() {
        samples.clear();
    }

    public boolean isEmpty() {
        return samples.isEmpty();
    }
}
