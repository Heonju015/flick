package dev.bimbimbambam.client;

import java.util.List;

import dev.bimbimbambam.client.module.AutoMaceModule;
import dev.bimbimbambam.client.module.BackTrackModule;
import dev.bimbimbambam.client.module.CritModule;
import dev.bimbimbambam.client.module.KeepDistanceModule;
import dev.bimbimbambam.client.module.BaseFinderModule;
import dev.bimbimbambam.client.module.EspModule;
import dev.bimbimbambam.client.module.FlickModule;
import dev.bimbimbambam.client.module.KnockbackModule;
import dev.bimbimbambam.client.module.LagModule;
import dev.bimbimbambam.client.module.Module;
import dev.bimbimbambam.client.module.SpearModule;
import dev.bimbimbambam.client.module.SusChunkModule;
import dev.bimbimbambam.client.module.AnimationModule;
import dev.bimbimbambam.client.module.ViewModelModule;
import dev.bimbimbambam.client.ui.ClickGuiScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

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
    private KeyEdge[] toggleEdges;

    @Override
    public void onInitializeClient() {
        settings = store.load();
        // New modules are registered here, in display order.
        EspModule esp = new EspModule(settings, store);
        BaseFinderModule baseFinder = new BaseFinderModule(settings, store);
        SusChunkModule susChunk = new SusChunkModule(settings, store);
        LagModule lag = new LagModule(settings, store, BackTrackModule::delayedTarget);
        BackTrackModule backTrack = new BackTrackModule(settings, store, lag::playersFrozen, lag::targetFrozen);
        SpearModule spear = new SpearModule(settings, store);
        modules = List.of(new FlickModule(settings, store), spear, lag, backTrack,
                new KnockbackModule(settings, store), new AutoMaceModule(settings, store),
                new CritModule(settings, store), new KeepDistanceModule(settings, store), esp, baseFinder,
                new ViewModelModule(settings, store),
                new AnimationModule(settings, store), susChunk);
        toggleEdges = new KeyEdge[modules.size()];
        for (int i = 0; i < toggleEdges.length; i++) toggleEdges[i] = new KeyEdge();

        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(backTrack.serverPosRenderer()::render);
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(backTrack::renderTicks);
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(
                new ServerPosRenderer(lag::serverPosBox, () -> LagSettings.SERVER_POS_COLOR)::render);
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(baseFinder::render);
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(susChunk::render);
        WorldRenderEvents.BEFORE_DEBUG_RENDER.register(ctx -> spear.onFrame(MinecraftClient.getInstance()));
        HudElementRegistry.addLast(Identifier.of("bimbimbambam", "esp"), esp::renderHud);
        HudElementRegistry.addLast(Identifier.of("bimbimbambam", "basefinder"), baseFinder::renderHud);
        HudElementRegistry.addLast(Identifier.of("bimbimbambam", "suschunk"), susChunk::renderHud);
        ClientChunkEvents.CHUNK_LOAD.register(baseFinder::onChunkLoad);
        ClientChunkEvents.CHUNK_LOAD.register(susChunk::onChunkLoad);
        ClientTickEvents.START_CLIENT_TICK.register(this::onStartTick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            for (Module module : modules) module.onEndTick(client);
        });
    }

    private void onStartTick(MinecraftClient client) {
        boolean inGame = client.player != null && client.currentScreen == null && client.isWindowFocused();

        // Modules tick first so an in-flight sequence advances before new presses are read.
        for (Module module : modules) module.onTick(client, inGame);

        for (int i = 0; i < modules.size(); i++) {
            Module module = modules.get(i);
            KeySlot slot = module.toggleKey();
            boolean pressed = toggleEdges[i].update(slot != null && isDown(client, slot.get(settings)));
            if (inGame && pressed) toggle(client, module);
        }

        boolean menu = menuEdge.update(isDown(client, settings.menuKey));
        if (inGame && menu) {
            for (Module module : modules) module.cancel(client);
            client.setScreen(new ClickGuiScreen(modules, settings, store));
        }
    }

    private static void toggle(MinecraftClient client, Module module) {
        module.setEnabled(!module.isEnabled());
        Text state = Text.translatable(module.isEnabled() ? "bimbimbambam.gui.on" : "bimbimbambam.gui.off");
        client.player.sendMessage(Text.translatable("bimbimbambam.msg.module_toggled", module.name(), state), true);
    }

    private static boolean isDown(MinecraftClient client, int key) {
        return key != ModSettings.UNBOUND && InputUtil.isKeyPressed(client.getWindow(), key);
    }
}
