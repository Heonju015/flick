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
    FLICK_DRAG_HIT("bimbimbambam.gui.drag_key", "bimbimbambam.gui.drag_key.desc", false,
            s -> s.flick.dragHitKey, (s, k) -> s.flick.dragHitKey = k),
    FLICK_TOGGLE_MODE("bimbimbambam.gui.toggle_key", "bimbimbambam.gui.toggle_key.desc", false,
            s -> s.flick.toggleModeKey, (s, k) -> s.flick.toggleModeKey = k),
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
    VIEWMODEL_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.viewmodel.toggleKey, (s, k) -> s.viewmodel.toggleKey = k),
    ANIMATIONS_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.animations.toggleKey, (s, k) -> s.animations.toggleKey = k),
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
    KEYSTROKES_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.keystrokes.toggleKey, (s, k) -> s.keystrokes.toggleKey = k),
    JUMPCIRCLES_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.jumpcircles.toggleKey, (s, k) -> s.jumpcircles.toggleKey = k),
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
            s -> s.noclip.toggleKey, (s, k) -> s.noclip.toggleKey = k),
    TARGETHUD_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.targethud.toggleKey, (s, k) -> s.targethud.toggleKey = k),
    TARGETAURA_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.targetaura.toggleKey, (s, k) -> s.targetaura.toggleKey = k),
    ARRAYLIST_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.arraylist.toggleKey, (s, k) -> s.arraylist.toggleKey = k),
    HITSOUND_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.hitsound.toggleKey, (s, k) -> s.hitsound.toggleKey = k),
    TITLESIZE_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.titlesize.toggleKey, (s, k) -> s.titlesize.toggleKey = k),
    SCOREBOARD_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.scoreboard.toggleKey, (s, k) -> s.scoreboard.toggleKey = k),
    CROSSHAIR_TOGGLE("bimbimbambam.gui.module_key", "bimbimbambam.gui.module_key.desc", false,
            s -> s.crosshair.toggleKey, (s, k) -> s.crosshair.toggleKey = k);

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
