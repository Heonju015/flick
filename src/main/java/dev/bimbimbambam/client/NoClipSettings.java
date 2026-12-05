package dev.bimbimbambam.client;

/** NoClip: move through blocks, no gravity; jump / sneak go up / down. */
public final class NoClipSettings extends ModuleSettings {
    /** Blocks per tick. */
    public double speed = 0.3;
    public double verticalSpeed = 0.3;

    @Override
    protected void sanitize() {
        speed = snap(speed, 0.05, 2.0, 0.05);
        verticalSpeed = snap(verticalSpeed, 0.05, 2.0, 0.05);
    }
}
