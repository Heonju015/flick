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

    @Test
    void comboAndNewModuleSettingsSanitize() {
        CrystalAuraSettings c = new CrystalAuraSettings();
        org.junit.jupiter.api.Assertions.assertEquals(CrystalAuraSettings.Mode.COMBO, c.mode);
        c.forward = 9;
        c.crystals = 0;
        c.mode = null;
        c.side = null;
        c.weapon = null;
        c.sanitize();
        assertEquals(3, c.forward);
        assertEquals(1, c.crystals);
        assertEquals(CrystalAuraSettings.Mode.COMBO, c.mode);
        assertEquals(CrystalAuraSettings.Side.AUTO, c.side);
        assertEquals(CrystalAuraSettings.Weapon.SWORD, c.weapon);

        InventoryTotemSettings t = new InventoryTotemSettings();
        assertFalse(t.enabled);
        t.swapDelayMs = 9999;
        t.sanitize();
        assertEquals(500, t.swapDelayMs);

        PearlOnHitSettings p = new PearlOnHitSettings();
        assertFalse(p.enabled);
        p.pitch = 200;
        p.cooldownMs = 0;
        p.sanitize();
        assertEquals(90.0, p.pitch);
        assertEquals(250, p.cooldownMs);
    }
}
