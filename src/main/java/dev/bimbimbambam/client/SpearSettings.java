package dev.bimbimbambam.client;

/** Settings of the Spear (swap) module. Nested under "spear" in the config file. */
public final class SpearSettings {
    public enum Priority {
        /** Highest-tier spear in the hotbar; ties go to the leftmost slot. */
        STRONGEST("bimbimbambam.gui.spear.priority.strongest"),
        /** Leftmost spear in the hotbar. */
        FIRST_SLOT("bimbimbambam.gui.spear.priority.first");

        private final String translationKey;

        Priority(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    public boolean enabled = true;
    public Priority priority = Priority.STRONGEST;
    /** Turns the module on/off in game. Unbound by default. */
    public int toggleKey = ModSettings.UNBOUND;

    void sanitize() {
        if (priority == null) priority = Priority.STRONGEST;
    }

    /**
     * Picks the hotbar slot to swap to.
     *
     * @param tiers per-slot spear tier, or a negative value when the slot holds no spear
     * @return slot index, or -1 when there is no spear
     */
    public static int pickSlot(int[] tiers, Priority priority) {
        int best = -1;
        for (int slot = 0; slot < tiers.length; slot++) {
            if (tiers[slot] < 0) continue;
            if (priority == Priority.FIRST_SLOT) return slot;
            if (best < 0 || tiers[slot] > tiers[best]) best = slot;
        }
        return best;
    }
}
