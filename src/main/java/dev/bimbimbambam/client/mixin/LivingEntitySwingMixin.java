package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.feature.HandVisuals;
import net.minecraft.entity.LivingEntity;

/** View Model: the local player's swing duration (animation only), so the hand swing can be sped up. */
@Mixin(LivingEntity.class)
public abstract class LivingEntitySwingMixin {
    @Inject(method = "getHandSwingDuration", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$swingSpeed(CallbackInfoReturnable<Integer> cir) {
        int ticks = HandVisuals.swingTicks((LivingEntity) (Object) this);
        if (ticks > 0) cir.setReturnValue(ticks);
    }
}
