package dev.bimbimbambam.client;

/** ESP: draws other players through walls. Players only; the local player is never drawn. */
public final class EspSettings {
    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;
    public EspMode mode = EspMode.BOX_2D;
    /** RGB. Pick from {@link BackTrackSettings#COLOR_PRESETS} in the GUI. */
    public int playerColor = 0xFF5555;

    // 2D options
    public boolean boundingBox = true;
    public boolean healthBar = true;
    public boolean name = true;
    public boolean useDisplayName = false;
    public boolean nameBackground = true;

    void sanitize() {
        if (mode == null) mode = EspMode.BOX_2D;
        playerColor &= 0xFFFFFF;
    }
}
