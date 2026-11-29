package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class AnimationSettingsTest {
    @Test
    void sanitizeDefaultsNullStyle() {
        AnimationSettings s = new AnimationSettings();
        s.swing = null;
        s.sanitize();
        assertEquals(SwingAnimation.SPIN, s.swing);
    }

    @Test
    void cycleWrapsBothWays() {
        assertEquals(SwingAnimation.SPIN, SwingAnimation.VANILLA.next());
        assertEquals(SwingAnimation.VANILLA, SwingAnimation.SPIN.previous());
        assertEquals(SwingAnimation.WRIST, SwingAnimation.SLASH.next());
        assertEquals(SwingAnimation.VANILLA, SwingAnimation.WRIST.next());
        assertEquals(SwingAnimation.WRIST, SwingAnimation.VANILLA.previous());
    }
}
