package dev.bimbimbambam.client.module.combat;

import java.util.List;
import dev.bimbimbambam.client.module.option.Option;
import dev.bimbimbambam.client.module.ConfigModule;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.HitMode;
import dev.bimbimbambam.client.DragHitController;
import dev.bimbimbambam.client.FlickSettings;
import dev.bimbimbambam.client.KeyEdge;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;

/** Drag hit: knock the looked-at target toward the nearest cobweb or toward the player. */
public final class FlickModule extends ConfigModule<FlickSettings> {
    private final DragHitController controller;
    private final KeyEdge dragHitEdge = new KeyEdge();
    private final KeyEdge toggleEdge = new KeyEdge();

    public FlickModule(ModSettings root, SettingsStore store) {
        super("flick", Category.COMBAT, root, store, s -> s.flick, c -> List.of(
                Option.key(KeySlot.FLICK_TOGGLE),
                Option.choice("bimbimbambam.gui.mode", HitMode.values(), () -> c.mode, v -> c.mode = v,
                        HitMode::translationKey),
                Option.key(KeySlot.FLICK_DRAG_HIT),
                Option.key(KeySlot.FLICK_TOGGLE_MODE),
                Option.integer("bimbimbambam.gui.radius", FlickSettings.MIN_WEB_RADIUS, FlickSettings.MAX_WEB_RADIUS, 1,
                        "bimbimbambam.gui.radius.value", () -> c.webSearchRadius, v -> c.webSearchRadius = v)));
        this.controller = new DragHitController(root.flick, () -> store.save(root));
    }

    private FlickSettings settings() {
        return config();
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

    @Override
    public KeySlot toggleKey() {
        return KeySlot.FLICK_TOGGLE;
    }

    @Override
    protected void onToggled(boolean enabled) {
        if (!enabled) cancel(MinecraftClient.getInstance());
    }
}
