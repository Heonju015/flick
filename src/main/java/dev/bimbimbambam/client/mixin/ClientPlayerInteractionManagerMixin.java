package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.client.module.BackTrackModule;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
    /** Every melee hit on an entity goes through here (vanilla attack, Flick, Spear swap). */
    @Inject(method = "attackEntity", at = @At("HEAD"))
    private void bimbimbambam$onAttack(PlayerEntity player, Entity target, CallbackInfo ci) {
        BackTrackModule.onAttack(target);
    }
}
