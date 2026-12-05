package dev.bimbimbambam.client.module.combat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class InventoryTotemModuleTest {
    @Test
    void inventoryIndexMapsToPlayerScreenSlot() {
        assertEquals(36, InventoryTotemModule.screenSlot(0));  // hotbar 0
        assertEquals(44, InventoryTotemModule.screenSlot(8));  // hotbar 8
        assertEquals(9, InventoryTotemModule.screenSlot(9));   // first main slot
        assertEquals(35, InventoryTotemModule.screenSlot(35)); // last main slot
    }
}
