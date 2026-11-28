package dev.bimbimbambam.client.module;

import dev.bimbimbambam.client.BackTrackSettings;
import dev.bimbimbambam.client.BackTracker;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.ServerPosRenderer;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.BackTrackSettingsScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.Box;

/**
 * BackTrack: the player you attack is shown (and its hitbox placed) at its server position from
 * {@link BackTrackSettings#latencyMs} ago while it moves away from you. See {@link BackTracker}.
 * Independent of the Lag module: no outgoing packets are delayed.
 *
 * Attacks are reported by {@code ClientPlayerInteractionManagerMixin}. Main thread only.
 */
public final class BackTrackModule implements Module {
    /** Read by the mixin; set once at client init. */
    private static BackTrackModule instance;

    private final ModSettings root;
    private final SettingsStore store;
    private final BackTracker tracker = new BackTracker();

    public BackTrackModule(ModSettings root, SettingsStore store) {
        this.root = root;
        this.store = store;
        instance = this;
    }

    private BackTrackSettings settings() {
        return root.backtrack;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.backtrack");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.backtrack.desc");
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
        return KeySlot.BACKTRACK_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new BackTrackSettingsScreen(parent, root, store);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        // Position work happens at the end of the tick, after entities moved.
    }

    @Override
    public void onEndTick(MinecraftClient client) {
        tracker.update(client, settings().enabled, settings().latencyMs, Util.getMeasuringTimeMs());
    }

    @Override
    public void cancel(MinecraftClient client) {
        // Opening the GUI doesn't interrupt a backtrack; it ends on its own (timeout, target closes in).
    }

    /** Draws the server-position box; register on a world render event. */
    public ServerPosRenderer serverPosRenderer() {
        return new ServerPosRenderer(this::serverPosBox, () -> settings().serverPosColor);
    }

    private Box serverPosBox() {
        return settings().enabled && settings().renderServerPos ? tracker.serverBox() : null;
    }

    /** Player currently in combat with BackTrack (delayed or not), or null. Lag's freeze skips it. */
    public Entity combatTarget() {
        return settings().enabled ? tracker.target() : null;
    }

    /** Called by the mixin when the local player attacks an entity. */
    public static void onAttack(Entity target) {
        BackTrackModule module = instance;
        if (module != null && module.settings().enabled) module.tracker.onAttack(target, Util.getMeasuringTimeMs());
    }

    /** Name of the player whose position is delayed right now, or null. For the settings screen. */
    public static Text delayedTargetName() {
        BackTrackModule module = instance;
        if (module == null) return null;
        PlayerEntity t = module.tracker.delayedTarget();
        return t == null ? null : t.getName();
    }
}
