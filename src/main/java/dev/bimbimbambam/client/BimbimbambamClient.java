package dev.bimbimbambam.client;

import java.util.List;

import dev.bimbimbambam.client.module.FlickModule;
import dev.bimbimbambam.client.module.LagModule;
import dev.bimbimbambam.client.module.Module;
import dev.bimbimbambam.client.module.SpearModule;
import dev.bimbimbambam.client.ui.ClickGuiScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;

/**
 * Keys are polled directly instead of registered as vanilla KeyBindings, so they
 * don't appear in Options > Controls. The menu key (P by default) opens
 * the click GUI, where every module and key is configured.
 */
public final class BimbimbambamClient implements ClientModInitializer {
    private final SettingsStore store = new SettingsStore();
    private final KeyEdge menuEdge = new KeyEdge();
    private ModSettings settings;
    private List<Module> modules;

    @Override
    public void onInitializeClient() {
        settings = store.load();
        // New modules are registered here, in display order.
        LagModule lag = new LagModule(settings, store);
        modules = List.of(new FlickModule(settings, store), new SpearModule(settings, store), lag);
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(lag.serverPosRenderer()::render);
        ClientTickEvents.START_CLIENT_TICK.register(this::onStartTick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            for (Module module : modules) module.onEndTick(client);
        });
    }

    private void onStartTick(MinecraftClient client) {
        boolean inGame = client.player != null && client.currentScreen == null && client.isWindowFocused();

        // Modules tick first so an in-flight sequence advances before new presses are read.
        for (Module module : modules) module.onTick(client, inGame);

        boolean menu = menuEdge.update(isDown(client, settings.menuKey));
        if (inGame && menu) {
            for (Module module : modules) module.cancel(client);
            client.setScreen(new ClickGuiScreen(modules, settings, store));
        }
    }

    private static boolean isDown(MinecraftClient client, int key) {
        return key != ModSettings.UNBOUND && InputUtil.isKeyPressed(client.getWindow(), key);
    }
}
