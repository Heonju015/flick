package dev.bimbimbambam.client;

import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;

/**
 * Every key binding the mod owns, across all modules. Rebinding goes through
 * {@link ModSettings#rebind} so conflicts are resolved globally, not per screen.
 * Add a constant here when a new module needs a key.
 */
public enum KeySlot {
    MENU("bimbimbambam.gui.menu_key", "bimbimbambam.gui.menu_key.desc", true,
            s -> s.menuKey, (s, k) -> s.menuKey = k),
    ZOOM("bimbimbambam.gui.zoom_key", "bimbimbambam.gui.zoom_key.desc", false,
            s -> s.features.zoom.key, (s, k) -> s.features.zoom.key = k),
    FLICK_DRAG_HIT("bimbimbambam.gui.drag_key", "bimbimbambam.gui.drag_key.desc", false,
            s -> s.flick.dragHitKey, (s, k) -> s.flick.dragHitKey = k),
    FLICK_TOGGLE_MODE("bimbimbambam.gui.toggle_key", "bimbimbambam.gui.toggle_key.desc", false,
            s -> s.flick.toggleModeKey, (s, k) -> s.flick.toggleModeKey = k),
    FLICK_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.flick.toggleKey, (s, k) -> s.flick.toggleKey = k),
    SPEAR_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.spear.toggleKey, (s, k) -> s.spear.toggleKey = k),
    LAG_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.lag.toggleKey, (s, k) -> s.lag.toggleKey = k),
    BACKTRACK_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.backtrack.toggleKey, (s, k) -> s.backtrack.toggleKey = k),
    KNOCKBACK_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.knockback.toggleKey, (s, k) -> s.knockback.toggleKey = k),
    AUTOMACE_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.automace.toggleKey, (s, k) -> s.automace.toggleKey = k),
    AUTOMACE_TYPE("bimbimbambam.gui.automace.type_key", "bimbimbambam.gui.automace.type_key.desc", false,
            s -> s.automace.maceTypeKey, (s, k) -> s.automace.maceTypeKey = k),
    CRIT_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.crit.toggleKey, (s, k) -> s.crit.toggleKey = k),
    KEEPDIST_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.keepdist.toggleKey, (s, k) -> s.keepdist.toggleKey = k),
    ESP_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.esp.toggleKey, (s, k) -> s.esp.toggleKey = k),
    PEARLCATCH_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.pearlcatch.toggleKey, (s, k) -> s.pearlcatch.toggleKey = k),
    PEARLCATCH_CATCH("bimbimbambam.gui.pearlcatch.key", "bimbimbambam.gui.pearlcatch.key.desc", false,
            s -> s.pearlcatch.catchKey, (s, k) -> s.pearlcatch.catchKey = k),
    PRINTER_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.printer.toggleKey, (s, k) -> s.printer.toggleKey = k),
    AURA_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.aura.toggleKey, (s, k) -> s.aura.toggleKey = k),
    HITSELECT_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.hitselect.toggleKey, (s, k) -> s.hitselect.toggleKey = k),
    NOSLOW_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.noslow.toggleKey, (s, k) -> s.noslow.toggleKey = k),
    CRYSTALAURA_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.crystalaura.toggleKey, (s, k) -> s.crystalaura.toggleKey = k),
    PLAYERFREEZE_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.playerfreeze.toggleKey, (s, k) -> s.playerfreeze.toggleKey = k),
    INVTOTEM_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.invtotem.toggleKey, (s, k) -> s.invtotem.toggleKey = k),
    ANCHORMACRO_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.anchormacro.toggleKey, (s, k) -> s.anchormacro.toggleKey = k),
    SAFEANCHOR_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.safeanchor.toggleKey, (s, k) -> s.safeanchor.toggleKey = k),
    BLINK_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.blink.toggleKey, (s, k) -> s.blink.toggleKey = k),
    NOCLIP_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.noclip.toggleKey, (s, k) -> s.noclip.toggleKey = k);

    private final String labelKey;
    private final String descKey;
    private final boolean required;
    private final ToIntFunction<ModSettings> getter;
    private final ObjIntConsumer<ModSettings> setter;

    KeySlot(String labelKey, String descKey, boolean required,
            ToIntFunction<ModSettings> getter, ObjIntConsumer<ModSettings> setter) {
        this.labelKey = labelKey;
        this.descKey = descKey;
        this.required = required;
        this.getter = getter;
        this.setter = setter;
    }

    public String labelKey() { return labelKey; }
    public String descKey() { return descKey; }
    /** A required slot can never be unbound (the menu key: without it the GUI is unreachable). */
    public boolean required() { return required; }
    public int get(ModSettings s) { return getter.applyAsInt(s); }
    void set(ModSettings s, int key) { setter.accept(s, key); }
}
