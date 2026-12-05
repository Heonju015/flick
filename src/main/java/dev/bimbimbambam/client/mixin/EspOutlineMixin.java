package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.module.combat.EspModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;

/** ESP Outline mode: other players get the vanilla glow outline, which renders through walls. */
@Mixin(MinecraftClient.class)
public abstract class EspOutlineMixin {
    @Inject(method = "hasOutline", at = @At("RETURN"), cancellable = true)
    private void bimbimbambam$espOutline(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && EspModule.outlines(entity)) cir.setReturnValue(true);
    }
}
