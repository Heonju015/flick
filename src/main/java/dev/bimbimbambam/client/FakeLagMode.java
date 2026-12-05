package dev.bimbimbambam.client;

/** When FakeLag holds outgoing packets. Names match older configs. */
public enum FakeLagMode {
    /** Always hold each packet for the delay. */
    LATENCY,
    /** Hold only while an enemy player is within combat range. */
    DYNAMIC,
    /**
     * Hold only while you are closing in on the nearest enemy (or the server still has you farther
     * away than you are), so the server keeps you at the farther spot; release once you back off.
     */
    REPEL,
    /** Hold everything until FakeLag is turned off or a flush event; keep-alives still go out. */
    BLINK
}
