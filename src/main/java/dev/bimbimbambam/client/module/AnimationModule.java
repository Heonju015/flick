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
     * @param arm the arm being rendered, used to mirror the motion
     * @param swingProgress 0 at rest, rising toward 1 at the middle of the swing
     */
    public static void applySwing(MatrixStack matrices, Arm arm, float swingProgress) {
        AnimationModule m = instance;
        if (m == null) return;
        m.settings().swing.apply(matrices, arm == Arm.RIGHT ? 1f : -1f, swingProgress);
    }
}
