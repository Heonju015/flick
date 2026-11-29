package dev.bimbimbambam.client.module;

import dev.bimbimbambam.client.AnimationSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.SwingAnimation;
import dev.bimbimbambam.client.ui.AnimationSettingsScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.Arm;
import net.minecraft.util.math.RotationAxis;

/**
 * Animations: replaces the vanilla first-person swing bob with a chosen motion. {@code HeldItemRendererMixin}
 * cancels {@code HeldItemRenderer.applySwingOffset} and calls {@link #applySwing} when a non-vanilla style is
 * active. The transforms read swingProgress (0 at rest, rising toward 1 mid-swing) so the resting item is not
 * moved. The exact look is empirical and meant to be tuned by eye in game.
 */
public final class AnimationModule implements Module {
    private static AnimationModule instance;

    private final ModSettings root;
    private final SettingsStore store;

    public AnimationModule(ModSettings root, SettingsStore store) {
        this.root = root;
        this.store = store;
        instance = this;
    }

    private AnimationSettings settings() {
        return root.animations;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.animations");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.animations.desc");
    }

    @Override
    public Category category() {
        return Category.RENDER;
    }

    @Override
    public boolean isEnabled() {
        return settings().enabled;
    }

    @Override
    public void setEnabled(boolean enabled) {
        settings().enabled = enabled;
        store.save(root);
    }

    @Override
    public KeySlot toggleKey() {
        return KeySlot.ANIMATIONS_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new AnimationSettingsScreen(parent, root, store);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    @Override
    public void cancel(MinecraftClient client) {
    }

    // ---------------------------------------------------------------- mixin hooks

    /** True when a non-vanilla swing should replace the default bob. Read on the render thread. */
    public static boolean customSwing() {
        AnimationModule m = instance;
        return m != null && m.settings().enabled && m.settings().swing != SwingAnimation.VANILLA;
    }

    /**
     * Applies the selected swing motion to the top matrix entry, replacing vanilla's swing offset.
     *
     * @param arm the arm being rendered, used to mirror the spin direction
     * @param swingProgress 0 at rest, rising toward 1 at the middle of the swing
     */
    public static void applySwing(MatrixStack matrices, Arm arm, float swingProgress) {
        AnimationModule m = instance;
        if (m == null) return;
        float p = Math.max(0f, Math.min(1f, swingProgress));
        float dir = arm == Arm.RIGHT ? 1f : -1f;
        switch (m.settings().swing) {
            case SPIN -> {
                bob(matrices, p, 1f);
                // Full roll about the view axis; mirrored so each hand spins the same way on screen.
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(dir * p * 360f));
            }
            case STAB -> {
                float thrust = (float) Math.sin(p * Math.PI); // 0 -> 1 -> 0
                matrices.translate(0f, 0f, -0.55f * thrust);   // push forward and back
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-20f * thrust));
            }
            case SLASH -> bob(matrices, p, 1.8f); // exaggerated vanilla arc
            case WRIST -> {
                // Small flick pivoted at the handle end, so the grip stays put and the blade tip moves.
                // unverified (visual): pivot point and angles are tuned by eye in game.
                float flick = (float) Math.sin(p * Math.PI); // 0 -> 1 -> 0
                float pivotZ = 0.12f;                          // toward the camera, near the pommel
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-22f * flick), 0f, 0f, pivotZ);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(dir * 6f * flick), 0f, 0f, pivotZ);
            }
            default -> {
            }
        }
    }

    /** Vanilla-style swing bob, scaled by {@code amp}. */
    private static void bob(MatrixStack matrices, float p, float amp) {
        float root = (float) Math.sqrt(p);
        float x = amp * -0.4f * (float) Math.sin(root * Math.PI);
        float y = amp * 0.2f * (float) Math.sin(root * Math.PI * 2);
        float z = amp * -0.2f * (float) Math.sin(p * Math.PI);
        matrices.translate(x, y, z);
    }
}
