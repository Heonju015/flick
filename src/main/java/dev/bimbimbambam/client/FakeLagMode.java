package dev.bimbimbambam.client;

/** How FakeLag decides when to hold outgoing packets. */
public enum FakeLagMode {
    /** Always hold every packet for the configured delay. */
    LATENCY("bimbimbambam.gui.lag.mode.latency"),
    /** Hold only while an enemy player is within combat range; send normally otherwise. */
    DYNAMIC("bimbimbambam.gui.lag.mode.dynamic"),
    /**
     * Hold only while your real position is closer to the nearest enemy than the position the server
     * last received, so the server keeps you at the farther spot; release as soon as you back off.
     */
    REPEL("bimbimbambam.gui.lag.mode.repel");

    private final String translationKey;

    FakeLagMode(String translationKey) {
        this.translationKey = translationKey;
    }

    public String translationKey() {
        return translationKey;
    }
}
