package dev.bimbimbambam.client.module.feature;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.FeatureSettings.ModuleConfig;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.module.ConfigModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;

/**
 * Holds the sprint key for you while walking forward. Sprinting is still decided by vanilla
 * (hunger, sneaking, using an item, blindness), exactly as if you held the key yourself.
 */
public final class AutoSprintModule extends ConfigModule<ModuleConfig> {
    private boolean forcing;

    public AutoSprintModule(ModSettings root, SettingsStore store) {
        super("auto_sprint", Category.UTILITY, root, store, s -> s.features.autoSprint);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        ClientPlayerEntity p = client.player;
        boolean want = config().enabled && inGame && p != null
                && client.options.forwardKey.isPressed() && !p.isSneaking();
        if (want) {
            client.options.sprintKey.setPressed(true);
            forcing = true;
        } else if (forcing) {
            release();
        }
    }

    @Override
    public void cancel(MinecraftClient client) {
        if (forcing) release();
    }

    @Override
    protected void onToggled(boolean enabled) {
        if (!enabled && forcing) release();
    }

    /** Re-reads every key binding from the real keyboard state, so a physically held sprint key stays held. */
    private void release() {
        forcing = false;
        KeyBinding.updatePressedStates();
    }
}
