package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.module.BackTrackModule;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Raises the local player's entity targeting range (used by the crosshair raycast for items without an
 * attack-range component) while BackTrack's reach is active.
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin {
    @Inject(method = "getEntityInteractionRange", at = @At("RETURN"), cancellable = true)
    private void bimbimbambam$reach(CallbackInfoReturnable<Double> cir) {
        if (!((Object) this instanceof ClientPlayerEntity)) return;
        double reach = BackTrackModule.reach();
        if (reach > cir.getReturnValueD()) cir.setReturnValue(reach);
    }
}
