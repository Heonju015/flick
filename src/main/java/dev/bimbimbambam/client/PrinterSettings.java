package dev.bimbimbambam.client;

/**
 * Printer module: places the blocks of the loaded Litematica schematic from your inventory; water and
 * lava sources are poured from buckets, fetched from a nearby chest, barrel or shulker box if needed.
 *
 * <p>account-risk: automatic placement and rotation packets can flag on anticheat servers. Use an alt.
 */
public final class PrinterSettings {
    public static final double MIN_RANGE = 2.0;
    public static final double MAX_RANGE = 6.0;
    public static final double RANGE_STEP = 0.5;
    public static final int MIN_PER_TICK = 1;
    public static final int MAX_PER_TICK = 4;
    public static final int MIN_DELAY = 0;
    public static final int MAX_DELAY = 10;
    public static final int MIN_AIM_SPEED = 180;
    public static final int MAX_AIM_SPEED = 1440;
    public static final int AIM_SPEED_STEP = 60;

    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;

    /** Placement range from the eyes; the server's own reach still caps it. */
    public double range = 4.5;
    public int blocksPerTick = 1;
    /** Ticks to wait after a tick that placed something. */
    public int delayTicks = 2;
    /** Turn the camera to each block before placing it (so it can get the schematic's facing); off = only
     *  placements the current view already gives. */
    public boolean rotate = true;
    /** Camera turn speed, degrees per second. */
    public int aimSpeed = 720;
    /** Pour water/lava sources from buckets. */
    public boolean fluids = true;
    /** Take a missing bucket from a nearby chest, barrel or shulker box. */
    public boolean fetchBuckets = true;
    /** Place a shulker box from the inventory that holds the bucket, take it out, and mine the box back. */
    public boolean shulkerBuckets = true;
    /** Hotbar slot (1-9) used for items pulled from the main inventory. */
    public int hotbarSlot = 9;

    void sanitize() {
        enabled = false; // never auto-on after a restart
        range = clampRange(range);
        blocksPerTick = clamp(blocksPerTick, MIN_PER_TICK, MAX_PER_TICK);
        delayTicks = clamp(delayTicks, MIN_DELAY, MAX_DELAY);
        hotbarSlot = clamp(hotbarSlot, 1, 9);
        aimSpeed = clamp(Math.round(aimSpeed / (float) AIM_SPEED_STEP) * AIM_SPEED_STEP, MIN_AIM_SPEED, MAX_AIM_SPEED);
    }

    public static double clampRange(double r) {
        double c = Math.max(MIN_RANGE, Math.min(MAX_RANGE, r));
        return Math.round(c / RANGE_STEP) * RANGE_STEP;
    }

    public static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
