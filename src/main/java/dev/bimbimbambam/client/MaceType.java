package dev.bimbimbambam.client;

/** Which mace enchantment AutoMace prefers while {@link MaceSelection#MANUAL}. */
public enum MaceType {
    DENSITY("bimbimbambam.gui.automace.type.density"),
    BREACH("bimbimbambam.gui.automace.type.breach");

    private final String translationKey;

    MaceType(String translationKey) {
        this.translationKey = translationKey;
    }

    public String translationKey() {
        return translationKey;
    }

    public MaceType next() {
        return this == DENSITY ? BREACH : DENSITY;
    }
}
