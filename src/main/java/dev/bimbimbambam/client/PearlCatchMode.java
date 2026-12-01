package dev.bimbimbambam.client;

/**
 * How Pearl Catch throws the wind charge.
 *
 * <p>INSTANT throws both in the same tick (the server spawns them in the same tick, so their timing cannot
 * drift) with the wind charge {@link #windDrop} degrees below the pearl. The 4 degree drop was picked from
 * integrated-server measurements (client gametest): it caught every throw at 15-75 degree pearl angles while
 * standing, strafing, sprinting, rising, launched upward, and falling slowly, fast, at terminal speed and
 * while moving; 0 degrees missed when falling fast, and steeper than ~75 degrees missed while falling.
 *
 * <p>FAR sends the wind charge a few ticks later, aimed by {@link PearlCatchSolver}; it relies on the
 * server receiving the two throws that many ticks apart, which latency jitter can break.
 */
public enum PearlCatchMode {
    INSTANT("instant", 4f),
    FAR("far", 0f);

    private final String translationKey;
    /** Degrees the wind charge is aimed below the pearl (same-tick mode). */
    public final float windDrop;

    PearlCatchMode(String id, float windDrop) {
        this.translationKey = "bimbimbambam.gui.pearlcatch.mode." + id;
        this.windDrop = windDrop;
    }

    public String translationKey() {
        return translationKey;
    }
}
