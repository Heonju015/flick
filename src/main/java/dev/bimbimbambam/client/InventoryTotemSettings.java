package dev.bimbimbambam.client;

/**
 * Inventory Totem: when the offhand totem pops, open the inventory, swap a totem into the offhand,
 * and close the inventory again, with a delay between each step.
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

    @Override
    protected void sanitize() {
        openDelayMs = (int) snap(openDelayMs, 0, 500, 25);
        swapDelayMs = (int) snap(swapDelayMs, 0, 500, 25);
        closeDelayMs = (int) snap(closeDelayMs, 0, 500, 25);
    }
}
