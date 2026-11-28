package dev.bimbimbambam.client.module;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.ReachSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.ReachSettingsScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Reach. Extends the local player's entity interaction range (read by the crosshair raycast) to the
 * configured distance, so your normal attacks register on targets further out. The actual override
 * happens in {@code PlayerEntityReachMixin}, which reads {@link #bonusRange()}.
 *
 * <p>account-risk: the server validates reach too, so distances past ~3.0 are rejected and flagged;
 * use an alt.
 */
public final class ReachModule implements Module {
    private static ReachModule instance;

    private final ModSettings root;
    private final SettingsStore store;

    public ReachModule(ModSettings root, SettingsStore store) {
        this.root = root;
        this.store = store;
        instance = this;
    }

    private ReachSettings settings() {
        return root.reach;
    }

    /** Configured reach in blocks while enabled, or -1 when Reach is off (use vanilla). */
    public static double activeDistance() {
        ReachModule module = instance;
        return module != null && module.settings().enabled ? module.settings().distance : -1.0;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.reach");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.reach.desc");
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
        return KeySlot.REACH_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new ReachSettingsScreen(parent, root, store);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    @Override
    public void cancel(MinecraftClient client) {
    }
}
