package dev.bimbimbambam.client;

/** NoSlow: removes the movement slowdown while using an item (eating, blocking, drawing a bow). */
public final class NoSlowSettings extends ModuleSettings {
    /** Movement multiplier while using an item; vanilla is 0.2, 1.0 means no slowdown. */
    public double itemSpeed = 1.0;
    /** Keep sprinting while using an item (vanilla stops sprint). */
    public boolean keepSprint = true;

    @Override
    protected void sanitize() {
        itemSpeed = snap(itemSpeed, 0.2, 1.0, 0.05);
    }
}
