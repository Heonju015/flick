package dev.bimbimbambam.client.module;

import dev.bimbimbambam.client.DragHitController;
import dev.bimbimbambam.client.FlickSettings;
import dev.bimbimbambam.client.KeyEdge;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.FlickSettingsScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;

/** Drag hit: knock the looked-at target toward the nearest cobweb or toward the player. */
public final class FlickModule implements Module {
    private final ModSettings root;
    private final SettingsStore store;
    private final DragHitController controller;
    private final KeyEdge dragHitEdge = new KeyEdge();
    private final KeyEdge toggleEdge = new KeyEdge();

    public FlickModule(ModSettings root, SettingsStore store) {
        this.root = root;
        this.store = store;
        this.controller = new DragHitController(root.flick, () -> store.save(root));
    }

    private FlickSettings settings() {
        return root.flick;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.flick");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.flick.desc");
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
        return KeySlot.FLICK_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new FlickSettingsScreen(parent, root, store);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        controller.onStartTick(client);

        // Edges are updated even when not in game, so a key held while a screen
        // closes doesn't register as a fresh press.
        boolean dragHit = dragHitEdge.update(isDown(client, settings().dragHitKey));
        boolean toggle = toggleEdge.update(isDown(client, settings().toggleModeKey));
        if (!inGame || !settings().enabled) return;

        if (toggle) controller.cycleMode(client.player);
        if (dragHit) controller.request(client);
    }

    @Override
    public void cancel(MinecraftClient client) {
        controller.cancel(client.player);
    }

    static boolean isDown(MinecraftClient client, int key) {
        return key != ModSettings.UNBOUND && InputUtil.isKeyPressed(client.getWindow(), key);
    }
}
