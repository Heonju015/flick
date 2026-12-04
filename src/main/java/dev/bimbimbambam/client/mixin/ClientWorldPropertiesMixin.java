package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import net.minecraft.client.world.ClientWorld;

@Mixin(ClientWorld.Properties.class)
public abstract class ClientWorldPropertiesMixin {
    /** Time changer: the client's time of day only; the server keeps its own clock. */
    @Inject(method = "getTimeOfDay", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$time(CallbackInfoReturnable<Long> cir) {
        ModSettings s = BimbimbambamClient.settings();
        if (s != null && s.features.timeChanger.enabled) cir.setReturnValue((long) s.features.timeChanger.time);
    }
}
