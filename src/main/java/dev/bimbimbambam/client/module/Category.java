package dev.bimbimbambam.client.module;

/** Click-GUI tab a module is listed under. */
public enum Category {
    HUD("bimbimbambam.category.hud"),
    VISUAL("bimbimbambam.category.visual"),
    PERFORMANCE("bimbimbambam.category.performance"),
    UTILITY("bimbimbambam.category.utility");

    private final String translationKey;

    Category(String translationKey) {
        this.translationKey = translationKey;
    }

    public String translationKey() {
        return translationKey;
    }
}
