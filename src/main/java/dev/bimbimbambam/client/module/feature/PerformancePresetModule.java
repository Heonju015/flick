package dev.bimbimbambam.client.module.feature;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.FeatureSettings.PresetConfig;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.module.ConfigModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.GraphicsMode;
import net.minecraft.particle.ParticlesMode;

/**
 * One-click FPS preset: fast graphics, no clouds, no entity shadows, no biome blending, fewer
 * particles. Switching it off puts the player's own video settings back.
 */
public final class PerformancePresetModule extends ConfigModule<PresetConfig> {
    public PerformancePresetModule(ModSettings root, SettingsStore store) {
        super("performance_preset", Category.PERFORMANCE, root, store, s -> s.features.performancePreset);
    }

    @Override
    protected void onToggled(boolean enabled) {
        GameOptions o = MinecraftClient.getInstance().options;
        PresetConfig c = config();
        if (enabled) {
            c.savedPreset = o.getPreset().getValue().name();
            c.savedClouds = o.getCloudRenderMode().getValue().name();
            c.savedParticles = o.getParticles().getValue().name();
            c.savedShadows = o.getEntityShadows().getValue();
            c.savedBiomeBlend = o.getBiomeBlendRadius().getValue();

            o.getPreset().setValue(GraphicsMode.FAST);
            o.getCloudRenderMode().setValue(CloudRenderMode.OFF);
            o.getParticles().setValue(ParticlesMode.DECREASED);
            o.getEntityShadows().setValue(false);
            o.getBiomeBlendRadius().setValue(0);
        } else {
            if (c.savedPreset != null) o.getPreset().setValue(parse(GraphicsMode.class, c.savedPreset, GraphicsMode.FANCY));
            if (c.savedClouds != null) o.getCloudRenderMode().setValue(parse(CloudRenderMode.class, c.savedClouds, CloudRenderMode.FANCY));
            if (c.savedParticles != null) o.getParticles().setValue(parse(ParticlesMode.class, c.savedParticles, ParticlesMode.ALL));
            if (c.savedShadows != null) o.getEntityShadows().setValue(c.savedShadows);
            if (c.savedBiomeBlend != null) o.getBiomeBlendRadius().setValue(c.savedBiomeBlend);
            c.savedPreset = c.savedClouds = c.savedParticles = null;
            c.savedShadows = null;
            c.savedBiomeBlend = null;
        }
        o.write();
        store.save(root);
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String name, E fallback) {
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
