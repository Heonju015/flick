package dev.bimbimbambam.client.module;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ViewModelSettings;
import dev.bimbimbambam.client.ui.ViewModelSettingsScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.RotationAxis;

/**
 * View Model: repositions, rotates and scales the first-person held item, and can pin the local player's swing
 * duration to a fixed value. Both are purely visual and run on the client. The render mixins
 * ({@code HeldItemRendererMixin}, {@code LivingEntitySwingMixin}) call the static hooks here, following
 * the same module-instance pattern as {@code EspModule}.
 */
public final class ViewModelModule implements Module {
    private static ViewModelModule instance;

    private final ModSettings root;
    private final SettingsStore store;

    public ViewModelModule(ModSettings root, SettingsStore store) {
        this.root = root;
        this.store = store;
        instance = this;
    }

    private ViewModelSettings settings() {
        return root.viewmodel;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.viewmodel");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.viewmodel.desc");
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
        return KeySlot.VIEWMODEL_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new ViewModelSettingsScreen(parent, root, store);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    @Override
    public void cancel(MinecraftClient client) {
    }

    // ---------------------------------------------------------------- mixin hooks

    /** True when the first-person item should be offset / scaled. Read on the render thread. */
    public static boolean positionActive() {
        ViewModelModule m = instance;
        return m != null && m.settings().enabled && m.settings().position;
    }

    /**
     * Applies the configured offset and scale for one hand to the top matrix entry (caller pushed it).
     *
     * @param right true for the right-hand set, false for the left-hand set
     */
    public static void applyViewModel(MatrixStack matrices, boolean right) {
        ViewModelModule m = instance;
        if (m == null) return;
        ViewModelSettings.HandOffset h = right ? m.settings().right : m.settings().left;
        matrices.translate(h.offX / 100f, h.offY / 100f, h.offZ / 100f);
        float scale = h.scale / 100f;
        matrices.scale(scale, scale, scale);
    }

    /**
     * Rotates the item about the hand. Called at the end of {@code applyEquipOffset}, where the origin
     * sits at the hand, so the item turns in place instead of orbiting the camera.
     *
     * @param right true for the right-hand set, false for the left-hand set
     */
    public static void applyRotation(MatrixStack matrices, boolean right) {
        ViewModelModule m = instance;
        if (m == null) return;
        ViewModelSettings.HandOffset h = right ? m.settings().right : m.settings().left;
        if (h.rotX != 0) matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(h.rotX));
        if (h.rotY != 0) matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(h.rotY));
        if (h.rotZ != 0) matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(h.rotZ));
    }

    /**
     * Swing duration to force for {@code entity}, or {@code -1} to leave vanilla's value. Only the local
     * player is overridden, so other players and mobs keep their normal swing.
     */
    public static int swingDurationFor(LivingEntity entity) {
        ViewModelModule m = instance;
        if (m == null || !m.settings().enabled || !m.settings().swing) return -1;
        if (entity != MinecraftClient.getInstance().player) return -1;
        return m.settings().swingTicks;
    }
}
