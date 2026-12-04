package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.feature.Performance;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.InactivityFpsLimiter;

@Mixin(InactivityFpsLimiter.class)
public abstract class InactivityFpsLimiterMixin {
    /** Vanilla only throttles a minimized or AFK window; also throttle an unfocused one. */
    @Inject(method = "update", at = @At("RETURN"), cancellable = true)
    private void bimbimbambam$unfocusedFps(CallbackInfoReturnable<Integer> cir) {
        if (MinecraftClient.getInstance().isWindowFocused()) return;
        cir.setReturnValue(Math.min(cir.getReturnValueI(), Performance.UNFOCUSED_FPS));
    }
}
