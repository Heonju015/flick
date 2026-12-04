package dev.bimbimbambam.client.mixin;

import java.util.concurrent.ThreadLocalRandom;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;

@Mixin(ParticleManager.class)
public abstract class ParticleManagerMixin {
    /** Particle reducer: every new particle is kept with the configured probability. */
    @Inject(method = "addParticle(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$reduceParticles(Particle particle, CallbackInfo ci) {
        ModSettings s = BimbimbambamClient.settings();
        if (s == null || !s.features.particles.enabled) return;
        if (ThreadLocalRandom.current().nextInt(100) >= s.features.particles.keep) ci.cancel();
    }
}
