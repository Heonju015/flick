package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class ModuleSettingsTest {
    @Test
    void snapClampsAndRounds() {
        assertEquals(2.0, ModuleSettings.snap(-5, 2, 6, 0.1));
        assertEquals(6.0, ModuleSettings.snap(99, 2, 6, 0.1));
        assertEquals(3.3, ModuleSettings.snap(3.27, 2, 6, 0.1));
        assertEquals(2.0, ModuleSettings.snap(Double.NaN, 2, 6, 0.1));
    }

    @Test
    void newModulesStartDisabledAndSanitize() {
        AuraSettings aura = new AuraSettings();
        assertFalse(aura.enabled);
        aura.range = 50;
        aura.rotate = null;
        aura.sanitize();
        assertEquals(AuraSettings.MAX_RANGE, aura.range);
        assertEquals(AuraSettings.Rotate.SMOOTH, aura.rotate);

        CrystalAuraSettings crystal = new CrystalAuraSettings();
        crystal.placeDelay = -3;
        crystal.sanitize();
        assertEquals(0, crystal.placeDelay);

        ModSettings root = new ModSettings();
        root.noslow = null;
        root.sanitize();
        assertFalse(root.noslow.enabled);
        assertEquals(1.0, root.noslow.itemSpeed);
    }
}
