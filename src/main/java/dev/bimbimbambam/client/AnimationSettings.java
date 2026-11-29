package dev.bimbimbambam.client;

/** Animations: custom first-person swing motion. Nested under "animations" in the config file. */
public final class AnimationSettings {
    public boolean enabled = false;
    public int toggleKey = ModSettings.UNBOUND;
    public SwingAnimation swing = SwingAnimation.SPIN;

    void sanitize() {
        if (swing == null) swing = SwingAnimation.SPIN;
    }
}
