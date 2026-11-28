package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.module.ReachModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Raises the entity attack range the client uses to pick a crosshair target, for the local player
 * only, when the Reach module is on. Never shrinks the vanilla value.
 */
@Mixin(PlayerEntity.class)
public abstract class PlayerEntityReachMixin {
    @Inject(method = "getEntityInteractionRange", at = @At("RETURN"), cancellable = true)
    private void bimbimbambam$reach(CallbackInfoReturnable<Double> cir) {
        if ((PlayerEntity) (Object) this != MinecraftClient.getInstance().player) return;
        double reach = ReachModule.activeDistance();
        if (reach > cir.getReturnValueD()) cir.setReturnValue(reach);
    }
}
