package dev.bimbimbambam.client;

/** FakeLag: holds your outgoing packets so the server sees you late. */
public final class LagSettings extends ModuleSettings {
    public static final int SERVER_POS_COLOR = 0x55FFFF;

    public FakeLagMode mode = FakeLagMode.LATENCY;
    public int delayMs = 200;
    /** Extra random delay per packet, 0..this many ms. */
    public int jitterMs = 0;
    /** DYNAMIC / REPEL engage against an enemy this close (blocks). */
    public double combatRange = 6.0;
    /** Send everything held, then the attack, the moment you attack. */
    public boolean flushOnAttack = true;
    /** Send everything held the moment the server reports damage on you. */
    public boolean flushOnHurt = true;
    /** Flush once this many packets are held; 0 = never. */
    public int maxHeld = 0;
    /** Outline where the server last saw you while packets are held. */
    public boolean showServerPos = true;

    /** FakeLag never survives a restart: it always loads disabled. */
    @Override
    protected void sanitize() {
        enabled = false;
        if (mode == null) mode = FakeLagMode.LATENCY;
        delayMs = (int) snap(delayMs, 50, 1000, 25);
        jitterMs = (int) snap(jitterMs, 0, 200, 10);
        combatRange = snap(combatRange, 3, 10, 0.5);
        maxHeld = (int) snap(maxHeld, 0, 500, 10);
    }
}
