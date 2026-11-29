package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ViewModelSettingsTest {
    @Test
    void offsetsClampAndSnap() {
        assertEquals(100, ViewModelSettings.clampOffset(500));
        assertEquals(-100, ViewModelSettings.clampOffset(-500));
        assertEquals(10, ViewModelSettings.clampOffset(11)); // snapped to the 5-step
    }

    @Test
    void scaleClampsToRange() {
        assertEquals(ViewModelSettings.MIN_SCALE, ViewModelSettings.clampScale(0));
        assertEquals(ViewModelSettings.MAX_SCALE, ViewModelSettings.clampScale(9999));
        assertEquals(100, ViewModelSettings.clampScale(100));
    }

    @Test
    void swingClampsToRange() {
        assertEquals(ViewModelSettings.MIN_SWING, ViewModelSettings.clampSwing(0));
        assertEquals(ViewModelSettings.MAX_SWING, ViewModelSettings.clampSwing(999));
        assertEquals(6, ViewModelSettings.clampSwing(6));
    }

    @Test
    void sanitizeRepairsBadValues() {
        ViewModelSettings s = new ViewModelSettings();
        s.offX = 9999; s.scale = 9999; s.swingTicks = 99;
        s.sanitize();
        assertEquals(100, s.offX);
        assertEquals(ViewModelSettings.MAX_SCALE, s.scale);
        assertEquals(ViewModelSettings.MAX_SWING, s.swingTicks);
    }
}
