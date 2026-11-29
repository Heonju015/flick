package dev.bimbimbambam.client;

import java.util.ArrayDeque;
import java.util.function.Consumer;

/**
 * FIFO of items each released at its own deadline. Bounded: offering past capacity evicts the oldest
 * item and returns it so the caller can send it right away instead of dropping it. Not thread-safe.
 */
public final class PacketDelayQueue<T> {
    private record Entry<T>(T item, long releaseAtNanos) {}

    private final ArrayDeque<Entry<T>> entries = new ArrayDeque<>();
    private final int capacity;

    public PacketDelayQueue(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity must be >= 1, got " + capacity);
        this.capacity = capacity;
    }

    /** @return the evicted oldest item when the queue was full, otherwise null */
    public T offer(T item, long nowNanos, long delayNanos) {
        T evicted = entries.size() >= capacity ? entries.pollFirst().item() : null;
        entries.addLast(new Entry<>(item, nowNanos + Math.max(0L, delayNanos)));
        return evicted;
    }

    /** Hands every item whose deadline has passed to {@code sink}, in order. @return how many */
    public int releaseDue(long nowNanos, Consumer<T> sink) {
        int released = 0;
        while (!entries.isEmpty() && entries.peekFirst().releaseAtNanos() - nowNanos <= 0) {
            sink.accept(entries.pollFirst().item());
            released++;
        }
        return released;
    }

    public int releaseAll(Consumer<T> sink) {
        int count = entries.size();
        while (!entries.isEmpty()) sink.accept(entries.pollFirst().item());
        return count;
    }

    public void clear() {
        entries.clear();
    }

    public int size() {
        return entries.size();
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }
}
