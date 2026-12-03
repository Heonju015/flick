package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.bimbimbambam.client.ModSettings.RebindResult;

class ModSettingsTest {
    // GLFW key codes (inlined constants; no native GLFW needed).
    private static final int KEY_F = 70, KEY_G = 71, KEY_R = 82, KEY_ESC = 256, KEY_MENU = 344; // default menu key: Right Shift

    @Test
    void defaults() {
        ModSettings s = new ModSettings().sanitize();
        assertEquals(KEY_MENU, s.menuKey);
        assertEquals(KEY_R, s.flick.dragHitKey);
        assertEquals(KEY_G, s.flick.toggleModeKey);
    }

    @Test
    void plainAssign() {
        ModSettings s = new ModSettings();
        assertEquals(RebindResult.ASSIGNED, s.rebind(KeySlot.FLICK_DRAG_HIT, KEY_F));
        assertEquals(KEY_F, s.flick.dragHitKey);
    }

    @Test
    void conflictSwaps() {
        ModSettings s = new ModSettings();
        assertEquals(RebindResult.SWAPPED, s.rebind(KeySlot.FLICK_DRAG_HIT, KEY_G));
        assertEquals(KEY_G, s.flick.dragHitKey);
        assertEquals(KEY_R, s.flick.toggleModeKey);

        assertEquals(RebindResult.SWAPPED, s.rebind(KeySlot.MENU, KEY_G));
        assertEquals(KEY_G, s.menuKey);
        assertEquals(KEY_MENU, s.flick.dragHitKey);
    }

    @Test
    void menuKeyNeverUnbound() {
        ModSettings s = new ModSettings();
        assertEquals(RebindResult.REJECTED_REQUIRED, s.unbind(KeySlot.MENU));
        assertEquals(KEY_MENU, s.menuKey);

        // Taking the menu key from an unbound slot would leave the menu with nothing: refused.
        s.unbind(KeySlot.FLICK_DRAG_HIT);
        assertEquals(RebindResult.REJECTED_REQUIRED, s.rebind(KeySlot.FLICK_DRAG_HIT, KEY_MENU));
        assertEquals(KEY_MENU, s.menuKey);
        assertEquals(ModSettings.UNBOUND, s.flick.dragHitKey);
    }

    @Test
    void escapeRejected() {
        ModSettings s = new ModSettings();
        assertEquals(RebindResult.REJECTED_INVALID, s.rebind(KeySlot.FLICK_DRAG_HIT, KEY_ESC));
        assertEquals(KEY_R, s.flick.dragHitKey);
    }

    @Test
    void sanitizeRepairsBadFile() {
        ModSettings s = new ModSettings();
        s.menuKey = KEY_ESC;
        s.flick = null;
        s.sanitize();
        assertEquals(KEY_MENU, s.menuKey);
        assertEquals(KEY_R, s.flick.dragHitKey);

        s.flick.dragHitKey = KEY_MENU;      // collides with menu: menu wins
        s.flick.toggleModeKey = 99999;    // out of range
        s.flick.webSearchRadius = 500;
        s.sanitize();
        assertEquals(ModSettings.UNBOUND, s.flick.dragHitKey);
        assertEquals(ModSettings.UNBOUND, s.flick.toggleModeKey);
        assertEquals(FlickSettings.MAX_WEB_RADIUS, s.flick.webSearchRadius);
    }
}
