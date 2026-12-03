package dev.bimbimbambam.client;

/** Title Size: shrink (or grow) the big title / subtitle text servers send. */
public final class TitleSizeSettings extends ModuleSettings {
    public double scale = 0.5;
    /** Moves the title up (-) or down (+), in GUI pixels. */
    public int offsetY = 0;

    @Override
    protected void sanitize() {
        scale = snap(scale, 0.2, 1.5, 0.05);
        offsetY = (int) snap(offsetY, -120, 120, 5);
    }
}
