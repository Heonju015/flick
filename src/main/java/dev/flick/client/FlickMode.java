package dev.flick.client;

public enum FlickMode {
    /** Knock the target toward the cobweb nearest to it. */
    WEB("bimbimbambam.mode.web"),
    /** Knock the target toward the local player. */
    PULL("bimbimbambam.mode.pull");

    private final String translationKey;

    FlickMode(String translationKey) {
        this.translationKey = translationKey;
    }

    public String translationKey() {
        return translationKey;
    }

    public FlickMode next() {
        return this == WEB ? PULL : WEB;
    }
}
