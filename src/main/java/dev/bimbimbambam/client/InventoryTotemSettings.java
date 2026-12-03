package dev.bimbimbambam.client;

/**
 * Inventory Totem: when the offhand totem pops, open the inventory, swap a totem into the offhand,
 * and close the inventory again, with a delay between each step. Optionally also keeps one hotbar
 * slot filled with a totem.
 */
public final class InventoryTotemSettings extends ModuleSettings {
    /** Pop → inventory opens. */
    public int openDelayMs = 50;
    /** Inventory open → totem swapped into the offhand. */
    public int swapDelayMs = 100;
    /** Swap → inventory closes. */
    public int closeDelayMs = 100;
    /** Also refill when the offhand is empty without a pop (e.g. on spawn). */
    public boolean refillEmpty = true;
    /** Hotbar slot 1-9 kept filled with a totem whenever it is empty (0 = off). */
    public int hotbarSlot = 0;

    @Override
    protected void sanitize() {
        openDelayMs = (int) snap(openDelayMs, 0, 500, 25);
        swapDelayMs = (int) snap(swapDelayMs, 0, 500, 25);
        closeDelayMs = (int) snap(closeDelayMs, 0, 500, 25);
        hotbarSlot = (int) snap(hotbarSlot, 0, 9, 1);
    }
}
