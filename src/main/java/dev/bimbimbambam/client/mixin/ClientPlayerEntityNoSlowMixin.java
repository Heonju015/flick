package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.module.combat.NoSlowModule;
import net.minecraft.client.network.ClientPlayerEntity;

@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityNoSlowMixin {
    /** The item-use factor applied in applyMovementSpeedFactors while isUsingItem(). */
    @Inject(method = "getActiveItemSpeedMultiplier", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$noSlowSpeed(CallbackInfoReturnable<Float> cir) {
        Float speed = NoSlowModule.itemSpeed();
        if (speed != null) cir.setReturnValue(speed);
    }

    @Redirect(method = "isBlockedFromSprinting",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/network/ClientPlayerEntity;isUsingItem()Z"))
    private boolean bimbimbambam$noSlowSprint(ClientPlayerEntity self) {
        return !NoSlowModule.keepSprint() && self.isUsingItem();
    }
}
