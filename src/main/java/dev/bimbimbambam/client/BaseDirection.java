package dev.bimbimbambam.client;

/** Pure helpers for the Base Finder HUD pointer and log. No Minecraft types, unit-tested. */
public final class BaseDirection {
    private static final String[] ARROWS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

    private BaseDirection() {}

    /**
     * Arrow for a target {@code relativeDeg} degrees from where you face. Minecraft yaw grows when
     * turning right, so positive = to the right; 0 = straight ahead, ±180 = behind.
     */
    public static String arrow(float relativeDeg) {
        float d = Rotations.wrapDegrees(relativeDeg);
        int i = Math.round(d / 45f);
        return ARROWS[Math.floorMod(i, 8)];
    }

    /** One line of {@code bimbimbambam-bases.txt}. */
    public static String logLine(String isoTime, String server, String dimension, int x, int y, int z,
            int blocks, int entities, int spawners) {
        return isoTime + " server=" + server + " dim=" + dimension + " pos=" + x + "," + y + "," + z
                + " blocks=" + blocks + " entities=" + entities + " spawners=" + spawners;
    }
}
