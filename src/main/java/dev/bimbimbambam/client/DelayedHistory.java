package dev.bimbimbambam.client;

import java.util.ArrayDeque;

/**
 * Timestamped samples of one value, answering "what was it {@code latency} ago?".
 * Keeps only what that question needs: samples newer than the cutoff plus the newest one at or
 * before it. Times are caller-supplied milliseconds so tests can drive it. Not thread-safe.
 */
public final class DelayedHistory<T> {
    private record Sample<T>(long timeMs, T value) {}

    private final ArrayDeque<Sample<T>> samples = new ArrayDeque<>();

    public void add(long nowMs, T value) {
        samples.addLast(new Sample<>(nowMs, value));
    }

    /**
     * The newest sample taken at or before {@code nowMs - latencyMs}; while the history is younger
     * than the latency, the oldest sample (so the delay builds up instead of jumping back).
     *
     * @return null only when empty
     */
    public T delayed(long nowMs, long latencyMs) {
        long cutoff = nowMs - latencyMs;
        // Drop samples that a newer sample, also at or before the cutoff, makes irrelevant.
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
