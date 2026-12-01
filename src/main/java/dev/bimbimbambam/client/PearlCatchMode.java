package dev.bimbimbambam.client;

/**
 * How Pearl Catch throws the wind charge. Measured on the integrated server at 30-75 degree pearl angles
 * (8 throws each): INSTANT caught 8/8 at 2.6-4.4 blocks, LONG 8/8 at 4.2-8.1 blocks. FAR relies on the
 * server receiving the two throws a set number of ticks apart, which latency jitter can break.
 */
public enum PearlCatchMode {
    /** Wind charge in the same tick, along the pearl's line: the pearl lands on it 2-4 ticks out. */
    INSTANT("instant", 0f),
    /** Same tick, wind charge 4 degrees lower: the catch happens farther along. */
    LONG("long", 4f),
    /** Wind charge a few ticks later, aimed by {@link PearlCatchSolver} at the set catch distance. */
    FAR("far", 0f);

    private final String translationKey;
    /** Degrees the wind charge is aimed below the pearl (same-tick modes). */
    public final float windDrop;

    PearlCatchMode(String id, float windDrop) {
        this.translationKey = "bimbimbambam.gui.pearlcatch.mode." + id;
        this.windDrop = windDrop;
    }

    public String translationKey() {
        return translationKey;
    }
}
