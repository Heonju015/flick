package dev.bimbimbambam.client.feature;

import java.util.concurrent.ThreadLocalRandom;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.feature.FeatureSettings.HitParticlesConfig;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.Util;

/** Bursts of client-side particles on the entity you hit. Only you see them. */
public final class HitParticles {
    private HitParticles() {}

    public static void onHit(ModSettings settings, Entity target) {
        HitParticlesConfig c = settings.features.hitParticles;
        ClientWorld world = MinecraftClient.getInstance().world;
        if (!c.enabled || world == null) return;
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double w = target.getWidth(), h = target.getHeight();
        long now = Util.getMeasuringTimeMs();
        for (int i = 0; i < c.amount; i++) {
            double x = target.getX() + (r.nextDouble() - 0.5) * w * 1.2;
            double y = target.getY() + h * (0.25 + r.nextDouble() * 0.65);
            double z = target.getZ() + (r.nextDouble() - 0.5) * w * 1.2;
            double vx = (r.nextDouble() - 0.5) * 0.3, vy = r.nextDouble() * 0.25, vz = (r.nextDouble() - 0.5) * 0.3;
            ParticleEffect effect = switch (c.style) {
                case THEME -> new DustParticleEffect(Theme.color(settings.theme, i / (float) c.amount, now), 1.1f);
                case CRIT -> ParticleTypes.CRIT;
                case MAGIC -> ParticleTypes.ENCHANTED_HIT;
                case HEARTS -> ParticleTypes.HEART;
                case FLAME -> ParticleTypes.FLAME;
                case SOUL -> ParticleTypes.SOUL_FIRE_FLAME;
                case SPARK -> ParticleTypes.ELECTRIC_SPARK;
                case TOTEM -> ParticleTypes.TOTEM_OF_UNDYING;
                case FIREWORK -> ParticleTypes.FIREWORK;
                case BLOOD -> new BlockStateParticleEffect(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.getDefaultState());
            };
            // Slow, floaty styles look better without much speed.
            double k = switch (c.style) {
                case HEARTS, THEME -> 0.3;
                case FLAME, SOUL, FIREWORK, TOTEM -> 0.4;
                default -> 1.0;
            };
            world.addParticleClient(effect, x, y, z, vx * k, vy * k, vz * k);
            if (c.alwaysCrit && c.style != HitParticlesConfig.Style.CRIT) {
                world.addParticleClient(ParticleTypes.CRIT, x, y, z, vx, vy, vz);
            }
        }
    }
}
