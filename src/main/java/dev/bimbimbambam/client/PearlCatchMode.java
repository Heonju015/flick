package dev.bimbimbambam.client;

/**
 * How Pearl Catch throws the wind charge.
 *
 * <p>INSTANT throws both in the same tick (the server spawns them in the same tick, so their timing cannot
 * drift) with the wind charge {@link #windDrop} degrees below the pearl. The 4 degree drop was picked from
 * integrated-server measurements (client gametest): 140 throws at 15-75 degrees across standing, strafing,
 * sprinting, diagonal moves, slow / fast / terminal falls, falling while moving, rising and launched up
 * caught 138; the two misses were at the ends (15 degrees standing, 75 degrees falling while moving), and
 * every throw at 25-65 degrees caught (100/100). Hence the 20-70 degree range in {@link PearlCatchSettings}.
 * 0 degrees (same line) missed when falling fast.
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
