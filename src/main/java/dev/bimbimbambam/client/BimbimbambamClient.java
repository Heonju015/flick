package dev.bimbimbambam.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;

/**
 * Keys are polled directly instead of registered as vanilla KeyBindings, so they
 * don't appear in Options > Controls. They're configured in {@link SettingsScreen}
 * (Right Shift by default, rebindable there).
 */
public final class BimbimbambamClient implements ClientModInitializer {
    private final SettingsStore store = new SettingsStore();
    private ModSettings settings;
    private DragHitController controller;

    private final KeyEdge menuEdge = new KeyEdge();
    private final KeyEdge dragHitEdge = new KeyEdge();
    private final KeyEdge toggleEdge = new KeyEdge();

    @Override
    public void onInitializeClient() {
        settings = store.load();
        controller = new DragHitController(settings, store);
        ClientTickEvents.START_CLIENT_TICK.register(this::onStartTick);
    }

    private void onStartTick(MinecraftClient client) {
        // Advance an in-flight sequence before reading new presses so a press can't
        // start a second hit inside the same tick.
        controller.onStartTick(client);

        // Poll every tick even while a screen is open so edge state stays current:
        // a key held while closing a screen must not fire as a fresh press.
        boolean inGame = client.player != null && client.currentScreen == null && client.isWindowFocused();
        boolean menu = menuEdge.update(isDown(client, settings.menuKey));
        boolean dragHit = dragHitEdge.update(isDown(client, settings.dragHitKey));
        boolean toggle = toggleEdge.update(isDown(client, settings.toggleModeKey));

        if (!inGame) return;

        if (menu) {
            controller.cancel(client.player);
            client.setScreen(new SettingsScreen(settings, store));
            return;
        }
        if (!settings.enabled) return;
        if (toggle) controller.cycleMode(client.player);
        if (dragHit) controller.request(client);
    }

    private static boolean isDown(MinecraftClient client, int key) {
        return key != ModSettings.UNBOUND && InputUtil.isKeyPressed(client.getWindow(), key);
    }
}
