package dev.bimbimbambam.client;

public enum HitMode {
    /** Knock the target toward the cobweb nearest to it. */
    WEB("bimbimbambam.mode.web"),
    /** Knock the target toward the local player. */
    PULL("bimbimbambam.mode.pull");

    private final String translationKey;

    HitMode(String translationKey) {
        this.translationKey = translationKey;
    }

    public String translationKey() {
        return translationKey;
    }

    public HitMode next() {
        return this == WEB ? PULL : WEB;
    }
}
