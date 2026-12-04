package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.InactivityFpsLimiter;

@Mixin(InactivityFpsLimiter.class)
public abstract class InactivityFpsLimiterMixin {
    /** FPS saver: vanilla only throttles a minimized or AFK window; also throttle an unfocused one. */
    @Inject(method = "update", at = @At("RETURN"), cancellable = true)
    private void bimbimbambam$fpsSaver(CallbackInfoReturnable<Integer> cir) {
        ModSettings s = BimbimbambamClient.settings();
        if (s == null || !s.features.fpsSaver.enabled || MinecraftClient.getInstance().isWindowFocused()) return;
        cir.setReturnValue(Math.min(cir.getReturnValueI(), s.features.fpsSaver.unfocusedFps));
    }
}
