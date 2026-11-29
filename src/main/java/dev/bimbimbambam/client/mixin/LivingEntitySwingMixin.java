package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.module.ViewModelModule;
import net.minecraft.entity.LivingEntity;

/** View Model: forces the local player's swing duration (ticks) so the hand swing can be sped up. */
@Mixin(LivingEntity.class)
public abstract class LivingEntitySwingMixin {
    @Inject(method = "getHandSwingDuration", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$swingSpeed(CallbackInfoReturnable<Integer> cir) {
        int ticks = ViewModelModule.swingDurationFor((LivingEntity) (Object) this);
        if (ticks > 0) cir.setReturnValue(ticks);
    }
}
