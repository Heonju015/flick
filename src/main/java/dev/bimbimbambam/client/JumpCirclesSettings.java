package dev.bimbimbambam.client;

/** Jump Circles: a ring that expands and fades at your feet each time you jump. */
public final class JumpCirclesSettings extends ModuleSettings {
    public enum Color { RAINBOW, ACCENT, WHITE }

    public double radius = 1.0;
    public int lifetimeMs = 800;
    public Color color = Color.RAINBOW;
    public boolean others = false;

    @Override
    protected void sanitize() {
        radius = snap(radius, 0.3, 3.0, 0.1);
        lifetimeMs = (int) snap(lifetimeMs, 200, 3000, 100);
        if (color == null) color = Color.RAINBOW;
    }
}
