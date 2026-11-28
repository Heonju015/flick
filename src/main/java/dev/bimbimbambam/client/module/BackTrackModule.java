package dev.bimbimbambam.client.module;

import java.util.function.BooleanSupplier;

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

/** Holds the last-hit player back while it retreats; see {@link BackTracker}. */
public final class BackTrackModule implements Module {
    private static BackTrackModule instance;

    private final ModSettings root;
    private final SettingsStore store;
    private final BackTracker tracker = new BackTracker();
    private final BooleanSupplier playersFrozen;
    private final BooleanSupplier targetFrozen;

    /**
     * @param playersFrozen whether Lag is currently freezing players
     * @param targetFrozen whether Lag's freeze also owns the hit target (BackTrack then only tracks it)
     */
    public BackTrackModule(ModSettings root, SettingsStore store, BooleanSupplier playersFrozen, BooleanSupplier targetFrozen) {
        this.root = root;
        this.store = store;
        this.playersFrozen = playersFrozen;
        this.targetFrozen = targetFrozen;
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
    }

    @Override
    public void onEndTick(MinecraftClient client) {
        tracker.update(client, settings().enabled, settings().latencyMs, Util.getMeasuringTimeMs(),
                playersFrozen.getAsBoolean(), targetFrozen.getAsBoolean());
    }

    public static Entity delayedTarget() {
        BackTrackModule module = instance;
        return module == null ? null : module.tracker.delayedTarget();
    }

    @Override
    public void cancel(MinecraftClient client) {
    }

    public ServerPosRenderer serverPosRenderer() {
        return new ServerPosRenderer(this::serverPosBox, () -> settings().serverPosColor);
    }

    private Box serverPosBox() {
        return settings().enabled && settings().renderServerPos ? tracker.serverBox() : null;
    }

    /** Called from {@code ClientPlayerInteractionManager.attackEntity} HEAD. */
    public static void onAttack(Entity target) {
        BackTrackModule module = instance;
        if (module != null && module.settings().enabled) module.tracker.onAttack(target, Util.getMeasuringTimeMs());
    }

    /** Entity targeting range for the local player while BackTrack is on, or 0 to leave vanilla alone. */
    public static double reach() {
        BackTrackModule module = instance;
        if (module == null || !module.settings().enabled) return 0;
        return module.settings().reachTenths / 10.0;
    }

    public static Text delayedTargetName() {
        BackTrackModule module = instance;
        if (module == null) return null;
        PlayerEntity t = module.tracker.delayedTarget();
        return t == null ? null : t.getName();
    }
}
