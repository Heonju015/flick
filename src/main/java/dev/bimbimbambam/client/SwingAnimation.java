package dev.bimbimbambam.client;

/** First-person swing motion styles for the Animations module. */
public enum SwingAnimation {
    /** Vanilla swing; the module leaves the render untouched. */
    VANILLA("bimbimbambam.gui.animations.style.vanilla"),
    /** Weapon rolls a full 360 degrees over the swing. */
    SPIN("bimbimbambam.gui.animations.style.spin"),
    /** Forward thrust in and back. */
    STAB("bimbimbambam.gui.animations.style.stab"),
    /** Exaggerated vanilla arc. */
    SLASH("bimbimbambam.gui.animations.style.slash"),
    /** Wrist snap: the handle end stays put and only the blade tip flicks a little. */
    WRIST("bimbimbambam.gui.animations.style.wrist");

    private final String translationKey;

    SwingAnimation(String translationKey) {
        this.translationKey = translationKey;
    }

    public String translationKey() {
        return translationKey;
    }

    public SwingAnimation next() {
        SwingAnimation[] v = values();
        return v[(ordinal() + 1) % v.length];
    }

    public SwingAnimation previous() {
        SwingAnimation[] v = values();
        return v[(ordinal() - 1 + v.length) % v.length];
    }
}
