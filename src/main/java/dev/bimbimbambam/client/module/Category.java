package dev.bimbimbambam.client.module;

/** Click-GUI tab a module is listed under. */
public enum Category {
    COMBAT("bimbimbambam.category.combat"),
    HUD("bimbimbambam.category.hud"),
    VISUAL("bimbimbambam.category.visual"),
    UTILITY("bimbimbambam.category.utility");

    private final String translationKey;

    Category(String translationKey) {
        this.translationKey = translationKey;
    }

    public String translationKey() {
        return translationKey;
    }
}
