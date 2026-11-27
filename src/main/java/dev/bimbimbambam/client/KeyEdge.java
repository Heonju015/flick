package dev.bimbimbambam.client;

/** Rising-edge detector for one polled key. A held key fires once. */
public final class KeyEdge {
    private boolean wasDown;

    /** @return true only on the poll where the key goes from up to down. */
    public boolean update(boolean down) {
        boolean pressed = down && !wasDown;
        wasDown = down;
        return pressed;
    }
}
