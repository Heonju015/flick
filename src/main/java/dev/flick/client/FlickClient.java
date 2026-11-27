package dev.flick.client;

import org.lwjgl.glfw.GLFW;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;

public final class FlickClient implements ClientModInitializer {
    // 1.21.9+ key categories are objects; lang key is "key.category.bimbimbambam.main".
    private static final KeyBinding.Category CATEGORY =
            KeyBinding.Category.create(Identifier.of("bimbimbambam", "main"));

    private final DragHitController controller = new DragHitController();
    private KeyBinding dragHitKey;
    private KeyBinding toggleModeKey;

    @Override
    public void onInitializeClient() {
        // Defaults: R = drag hit, G = switch mode. Rebindable in Options > Controls.
        dragHitKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.bimbimbambam.drag_hit", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY));
        toggleModeKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.bimbimbambam.toggle_mode", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY));

        ClientTickEvents.START_CLIENT_TICK.register(this::onStartTick);
    }

    private void onStartTick(MinecraftClient client) {
        // Advance an in-flight sequence before reading new presses so a press can't
        // start a second hit inside the same tick.
        controller.onStartTick(client);

        // wasPressed() consumes one queued press per call: edge-triggered, a held key fires once.
        // Key bindings don't register presses while a screen (chat, menu) is open.
        while (toggleModeKey.wasPressed()) {
            if (client.player != null) controller.cycleMode(client.player);
        }
        if (dragHitKey.wasPressed()) {
            controller.request(client);
        }
        while (dragHitKey.wasPressed()) { } // drop extra queued presses
    }
}
