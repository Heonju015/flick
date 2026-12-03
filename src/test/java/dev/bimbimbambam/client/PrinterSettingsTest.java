package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class PrinterSettingsTest {
    @Test
    void sanitizeClampsAndDisables() {
        PrinterSettings s = new PrinterSettings();
        s.enabled = true;
        s.range = 99;
        s.blocksPerTick = 0;
        s.delayTicks = 50;
        s.hotbarSlot = 12;
        s.sanitize();
        assertFalse(s.enabled);
        assertEquals(PrinterSettings.MAX_RANGE, s.range);
        assertEquals(PrinterSettings.MIN_PER_TICK, s.blocksPerTick);
        assertEquals(PrinterSettings.MAX_DELAY, s.delayTicks);
        assertEquals(9, s.hotbarSlot);
    }

    @Test
    void rangeSnapsToStep() {
        assertEquals(4.5, PrinterSettings.clampRange(4.6));
        assertEquals(PrinterSettings.MIN_RANGE, PrinterSettings.clampRange(-1));
    }

    @Test
    void defaultsAreSafe() {
        PrinterSettings s = new PrinterSettings();
        assertFalse(s.enabled);
        assertEquals(ModSettings.UNBOUND, s.toggleKey);
    }

    @Test
    void rootRebuildsMissingPrinter() {
        ModSettings root = new ModSettings();
        root.printer = null;
        root.sanitize();
        assertFalse(root.printer.enabled);
    }
}
