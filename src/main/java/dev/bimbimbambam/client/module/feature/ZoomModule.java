package dev.bimbimbambam.client.module.feature;

import java.util.List;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.ClientState;
import dev.bimbimbambam.client.feature.FeatureSettings.ZoomConfig;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.module.ConfigModule;
import dev.bimbimbambam.client.module.option.Option;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;

/**
 * Hold the zoom key (C) to divide the FOV; scroll while zoomed to adjust. The FOV change itself
 * is in {@code GameRendererMixin}, the scroll capture in {@code MouseMixin}.
 */
public final class ZoomModule extends ConfigModule<ZoomConfig> {
    /** Smooth-camera state before this zoom forced it on; null when not forcing. */
    private Boolean savedSmooth;

    public ZoomModule(ModSettings root, SettingsStore store) {
        super("zoom", Category.UTILITY, root, store, s -> s.features.zoom, c -> List.of(
                Option.key(KeySlot.ZOOM),
                Option.integer("bimbimbambam.opt.zoom_factor", ZoomConfig.MIN_FACTOR, ZoomConfig.MAX_FACTOR, 1,
                        "bimbimbambam.opt.value.times", () -> c.factor, v -> c.factor = v),
                Option.bool("bimbimbambam.opt.zoom_scroll", () -> c.scroll, v -> c.scroll = v),
                Option.bool("bimbimbambam.opt.smooth_camera", () -> c.smoothCamera, v -> c.smoothCamera = v),
                Option.bool("bimbimbambam.opt.animate", () -> c.animate, v -> c.animate = v)));
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        ZoomConfig c = config();
        boolean held = c.enabled && inGame && c.key != ModSettings.UNBOUND
                && InputUtil.isKeyPressed(client.getWindow(), c.key);
        if (held && !ClientState.zoomHeld) {
            ClientState.zoomFactor = c.factor;
            if (c.smoothCamera) {
                savedSmooth = client.options.smoothCameraEnabled;
                client.options.smoothCameraEnabled = true;
            }
        } else if (!held && ClientState.zoomHeld) {
            restore(client);
        }
        ClientState.zoomHeld = held;
    }

    @Override
    public void cancel(MinecraftClient client) {
        ClientState.zoomHeld = false;
        restore(client);
    }

    @Override
    protected void onToggled(boolean enabled) {
        if (!enabled) cancel(MinecraftClient.getInstance());
    }

    private void restore(MinecraftClient client) {
        if (savedSmooth != null) {
            client.options.smoothCameraEnabled = savedSmooth;
            savedSmooth = null;
        }
    }
}
