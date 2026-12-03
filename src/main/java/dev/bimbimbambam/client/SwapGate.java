package dev.bimbimbambam.client;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Spaces out hotbar swaps made by different modules: after one module swaps, another must wait a
 * random {@link #MIN_GAP_MS}..{@link #MAX_GAP_MS} ms before it may swap. A module's own consecutive
 * swaps (e.g. Stun Slam's axe then mace) are not delayed. Main thread only.
 */
public final class SwapGate {
    public static final long MIN_GAP_MS = 100;
    public static final long MAX_GAP_MS = 200;

    public enum Source { SPEAR, AUTOMACE, PEARLCATCH, PRINTER }

    /** Shared by the client's modules. */
    public static final SwapGate SHARED = new SwapGate();

    private Source last;
    private long lastMs;
    private long gapMs;

    /** @return true when {@code source} may swap at {@code nowMs} */
    public boolean canSwap(Source source, long nowMs) {
        return last == null || last == source || nowMs - lastMs >= gapMs;
    }

    /** Records a swap by {@code source} with a fresh random gap. */
    public void record(Source source, long nowMs) {
        record(source, nowMs, ThreadLocalRandom.current().nextLong(MIN_GAP_MS, MAX_GAP_MS + 1));
    }

    void record(Source source, long nowMs, long gapMs) {
        this.last = source;
        this.lastMs = nowMs;
        this.gapMs = gapMs;
    }
}
