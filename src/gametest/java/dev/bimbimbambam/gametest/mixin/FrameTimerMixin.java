package dev.bimbimbambam.gametest.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.gametest.FrameTimer;
import net.minecraft.client.MinecraftClient;

/** Times each client frame (tick work + rendering + buffer swap), for the gametest's measurements. */
@Mixin(MinecraftClient.class)
public abstract class FrameTimerMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void bimbimbambamTest$start(boolean tick, CallbackInfo ci) {
        FrameTimer.start();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void bimbimbambamTest$end(boolean tick, CallbackInfo ci) {
        FrameTimer.end();
    }
}
