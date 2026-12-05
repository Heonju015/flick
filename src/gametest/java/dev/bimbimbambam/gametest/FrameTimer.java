package dev.bimbimbambam.gametest;

/** Sum of client frame times since {@link #reset}; render thread only. */
public final class FrameTimer {
    private static long startNs, totalNs;
    private static int frames;

    private FrameTimer() { }

    public static void start() {
        startNs = System.nanoTime();
    }

    public static void end() {
        totalNs += System.nanoTime() - startNs;
        frames++;
    }

    public static void reset() {
        totalNs = 0;
        frames = 0;
    }

    /** Mean frame time in ms since the last reset. */
    public static double meanMs() {
        return frames == 0 ? 0 : totalNs / 1e6 / frames;
    }

    public static int frames() {
        return frames;
    }
}
