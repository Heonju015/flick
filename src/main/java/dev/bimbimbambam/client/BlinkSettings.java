package dev.bimbimbambam.client;

/** Blink: hold your outgoing packets while on, so the server keeps you where you turned it on. */
public final class BlinkSettings extends ModuleSettings {
    public static final int START_POS_COLOR = 0xFF55FF;

    /** MOVEMENT: hold only movement packets. ALL: hold every play packet except keep-alives. */
    public enum Hold { MOVEMENT, ALL }

    public Hold hold = Hold.ALL;
    /** On turn-off: true = send everything held (you "teleport" there); false = drop the moves and go back. */
    public boolean releaseOnDisable = true;
    /** Send everything held every this many ms and keep blinking; 0 = never. */
    public int pulseMs = 0;
    /** Send everything held, then the attack, the moment you attack. */
    public boolean flushOnAttack = false;
    /** Outline where the server still has you. */
    public boolean showStart = true;

    /** Blink never survives a restart: it always loads disabled. */
    @Override
    protected void sanitize() {
        enabled = false;
        if (hold == null) hold = Hold.ALL;
        pulseMs = (int) snap(pulseMs, 0, 5000, 100);
    }
}
