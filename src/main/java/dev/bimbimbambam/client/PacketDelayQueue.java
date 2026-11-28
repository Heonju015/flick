package dev.bimbimbambam.client;

import java.util.ArrayDeque;
import java.util.function.Consumer;

/**
 * FIFO of items held until a release time. Order is strict: an item is released only once
 * everything ahead of it is released, so lowering the delay never reorders packets (later
 * items just wait behind earlier ones). Not thread-safe; the owner synchronizes.
 *
 * Times are caller-supplied nanoseconds ({@link System#nanoTime()} in game) so tests can drive it.
 */
public final class PacketDelayQueue<T> {
    private record Entry<T>(T item, long releaseAtNanos) {}

    private final ArrayDeque<Entry<T>> entries = new ArrayDeque<>();
    private final int capacity;

    public PacketDelayQueue(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity must be >= 1, got " + capacity);
        this.capacity = capacity;
    }

    /**
     * Queues {@code item} for release at {@code nowNanos + delayNanos}.
     *
     * @return the oldest item, evicted to make room when the queue was full (the caller must
     *         send it right away to keep order), or null
     */
    public T offer(T item, long nowNanos, long delayNanos) {
        T evicted = entries.size() >= capacity ? entries.pollFirst().item() : null;
        entries.addLast(new Entry<>(item, nowNanos + Math.max(0L, delayNanos)));
        return evicted;
    }

    /** Releases, in order, every item at the head whose time has come. @return number released */
    public int releaseDue(long nowNanos, Consumer<T> sink) {
        int released = 0;
        while (!entries.isEmpty() && entries.peekFirst().releaseAtNanos() - nowNanos <= 0) {
            sink.accept(entries.pollFirst().item());
            released++;
        }
        return released;
    }

    /** Releases everything, in order. @return number released */
    public int releaseAll(Consumer<T> sink) {
        int released = entries.size();
        while (!entries.isEmpty()) sink.accept(entries.pollFirst().item());
        return released;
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
