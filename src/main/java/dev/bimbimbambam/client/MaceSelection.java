package dev.bimbimbambam.client;

/** How AutoMace picks a mace from the hotbar. */
public enum MaceSelection {
    /** Use the enchantment chosen in {@link MaceType}. */
    MANUAL("bimbimbambam.gui.automace.selection.manual"),
    /** Pick the best mace for the fall distance and the target's armor. */
    AUTO("bimbimbambam.gui.automace.selection.auto");

    private final String translationKey;

    MaceSelection(String translationKey) {
        this.translationKey = translationKey;
    }

    public String translationKey() {
        return translationKey;
    }
}
