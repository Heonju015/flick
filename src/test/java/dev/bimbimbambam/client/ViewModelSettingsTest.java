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
    void sanitizeRepairsEachHandIndependently() {
        ViewModelSettings s = new ViewModelSettings();
        s.right.offX = 9999;
        s.left.scale = -3;
        s.swingTicks = 99;
        s.sanitize();
        assertEquals(100, s.right.offX);
        assertEquals(ViewModelSettings.MIN_SCALE, s.left.scale);
        assertEquals(0, s.left.offX);           // untouched hand stays default
        assertEquals(100, s.right.scale);        // default scale preserved
        assertEquals(ViewModelSettings.MAX_SWING, s.swingTicks);
    }

    @Test
    void rotationClampsAndSnaps() {
        assertEquals(180, ViewModelSettings.clampRotation(999));
        assertEquals(-180, ViewModelSettings.clampRotation(-999));
        assertEquals(45, ViewModelSettings.clampRotation(44));
        ViewModelSettings s = new ViewModelSettings();
        s.left.rotZ = 500;
        s.sanitize();
        assertEquals(180, s.left.rotZ);
        assertEquals(0, s.right.rotZ);
    }
}
