package dev.bimbimbambam.client.feature;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.feature.FeatureSettings.ViewModelConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Arm;
import net.minecraft.util.math.RotationAxis;

/**
 * First-person hand visuals: View Model (item offset / rotation / scale per hand, swing speed) and
 * Animations (custom swing). Called from {@code HeldItemRendererMixin} and {@code LivingEntitySwingMixin}
 * on the render / client thread. Purely visual, and only for your own view.
 */
public final class HandVisuals {
    private HandVisuals() {}

    private static FeatureSettings f() {
        ModSettings s = BimbimbambamClient.settings();
        return s == null ? null : s.features;
    }

    public static boolean viewModelActive() {
        FeatureSettings f = f();
        return f != null && f.viewModel.enabled;
    }

    /** Offset and scale for one on-screen side; the caller pushed the matrix. */
    public static void applyViewModel(MatrixStack m, boolean right) {
        ViewModelConfig.Hand h = hand(right);
        m.translate(h.offX / 100f, h.offY / 100f, h.offZ / 100f);
        float s = h.scale / 100f;
        m.scale(s, s, s);
    }

    /** Rotation about the hand (the equip offset just moved the origin there). */
    public static void applyRotation(MatrixStack m, boolean right) {
        ViewModelConfig.Hand h = hand(right);
        if (h.rotX != 0) m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(h.rotX));
        if (h.rotY != 0) m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(h.rotY));
        if (h.rotZ != 0) m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(h.rotZ));
    }

    private static ViewModelConfig.Hand hand(boolean right) {
        ViewModelConfig c = f().viewModel;
        return right ? c.right : c.left;
    }

    /** Swing duration to force for {@code e}, or -1 for vanilla. Only the local player. */
    public static int swingTicks(LivingEntity e) {
        FeatureSettings f = f();
        if (f == null || !f.viewModel.enabled || !f.viewModel.swing) return -1;
        return e == MinecraftClient.getInstance().player ? f.viewModel.swingTicks : -1;
    }

    public static boolean customSwing() {
        FeatureSettings f = f();
        return f != null && f.animations.enabled && f.animations.swing != SwingAnimation.VANILLA;
    }

    public static void applySwing(MatrixStack m, Arm arm, float swingProgress) {
        f().animations.swing.apply(m, arm == Arm.RIGHT ? 1f : -1f, swingProgress);
    }
}
