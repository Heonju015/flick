package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.client.module.BackTrackModule;
import dev.bimbimbambam.client.module.CritModule;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
    @Inject(method = "attackEntity", at = @At("HEAD"))
    private void bimbimbambam$onAttack(PlayerEntity player, Entity target, CallbackInfo ci) {
        // Send the fake fall before the attack packet so the server scores a crit.
        CritModule.onAttack(player, target);
        BackTrackModule.onAttack(target);
    }
}
