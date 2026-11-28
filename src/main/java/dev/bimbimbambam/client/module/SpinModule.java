package dev.bimbimbambam.client.module;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.Rotations;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.SpinSettings;
import dev.bimbimbambam.client.ui.SpinSettingsScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

/**
 * Spin. Adds {@link SpinSettings#speed} degrees to the player's yaw every start tick, which the
 * player's own tick then sends as the normal look/movement packet, so you spin in place and the
 * server and other players see it. The view spins with it (this is a visible spin, not a silent
 * server-only one).
 *
 * <p>account-risk: constant max-rate rotation is an obvious anticheat signal; use an alt.
 */
public final class SpinModule implements Module {
    private final ModSettings root;
    private final SettingsStore store;

    public SpinModule(ModSettings root, SettingsStore store) {
        this.root = root;
        this.store = store;
    }

    private SpinSettings settings() {
        return root.spin;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.spin");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.spin.desc");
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
        return KeySlot.SPIN_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new SpinSettingsScreen(parent, root, store);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        if (!inGame || !settings().enabled) return;
        ClientPlayerEntity player = client.player;
        if (player == null) return;
        // wrapDegrees keeps yaw from growing without bound over a long spin.
        player.setYaw(Rotations.wrapDegrees(player.getYaw() + settings().speed));
    }

    @Override
    public void cancel(MinecraftClient client) {
    }
}
