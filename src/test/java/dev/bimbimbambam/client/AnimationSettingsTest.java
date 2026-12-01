package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import net.minecraft.client.util.math.MatrixStack;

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
        SwingAnimation[] all = SwingAnimation.values();
        SwingAnimation last = all[all.length - 1];
        assertEquals(SwingAnimation.SPIN, SwingAnimation.VANILLA.next());
        assertEquals(SwingAnimation.VANILLA, SwingAnimation.SPIN.previous());
        assertEquals(SwingAnimation.VANILLA, last.next());
        assertEquals(last, SwingAnimation.VANILLA.previous());
    }

    @Test
    void everyStyleRestsWhereVanillaDoes() {
        for (SwingAnimation style : SwingAnimation.values()) {
            for (float dir : new float[] {1f, -1f}) {
                MatrixStack m = new MatrixStack();
                style.apply(m, dir, 0f);
                assertTrue(m.peek().getPositionMatrix().equals(new Matrix4f(), 1e-4f), style + " moves the resting item");
            }
        }
    }

    @Test
    void everyStyleStaysFiniteOverTheSwing() {
        for (SwingAnimation style : SwingAnimation.values()) {
            for (int i = 0; i <= 20; i++) {
                MatrixStack m = new MatrixStack();
                style.apply(m, 1f, i / 20f);
                assertTrue(m.peek().getPositionMatrix().isFinite(), style + " at " + i / 20f);
            }
        }
    }
}
