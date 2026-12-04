package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.bimbimbambam.client.ModSettings.RebindResult;

class ModSettingsTest {
    // GLFW key codes (inlined constants; no native GLFW needed).
    private static final int KEY_C = 67, KEY_F = 70, KEY_ESC = 256, KEY_P = 80;

    @Test
    void defaults() {
        ModSettings s = new ModSettings().sanitize();
        assertEquals(KEY_P, s.menuKey);
        assertEquals(KEY_C, s.features.zoom.key);
    }

    @Test
    void plainAssign() {
        ModSettings s = new ModSettings();
        assertEquals(RebindResult.ASSIGNED, s.rebind(KeySlot.ZOOM, KEY_F));
        assertEquals(KEY_F, s.features.zoom.key);
    }

    @Test
    void conflictSwaps() {
        ModSettings s = new ModSettings();
        assertEquals(RebindResult.SWAPPED, s.rebind(KeySlot.MENU, KEY_C));
        assertEquals(KEY_C, s.menuKey);
        assertEquals(KEY_P, s.features.zoom.key);
    }

    @Test
    void menuKeyNeverUnbound() {
        ModSettings s = new ModSettings();
        assertEquals(RebindResult.REJECTED_REQUIRED, s.unbind(KeySlot.MENU));
        assertEquals(KEY_P, s.menuKey);

        // Taking the menu key from an unbound slot would leave the menu with nothing: refused.
        s.unbind(KeySlot.ZOOM);
        assertEquals(RebindResult.REJECTED_REQUIRED, s.rebind(KeySlot.ZOOM, KEY_P));
        assertEquals(KEY_P, s.menuKey);
        assertEquals(ModSettings.UNBOUND, s.features.zoom.key);
    }

    @Test
    void escapeRejected() {
        ModSettings s = new ModSettings();
        assertEquals(RebindResult.REJECTED_INVALID, s.rebind(KeySlot.ZOOM, KEY_ESC));
        assertEquals(KEY_C, s.features.zoom.key);
    }

    @Test
    void sanitizeRepairsBadFile() {
        ModSettings s = new ModSettings();
        s.menuKey = KEY_ESC;
        s.features = null;
        s.sanitize();
        assertEquals(KEY_P, s.menuKey);
        assertEquals(KEY_C, s.features.zoom.key);

        s.features.zoom.key = KEY_P; // collides with menu: menu wins
        s.sanitize();
        assertEquals(ModSettings.UNBOUND, s.features.zoom.key);
    }
}
