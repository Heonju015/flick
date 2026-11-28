package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.module.BackTrackModule;
import dev.bimbimbambam.client.module.SpearModule;
import net.minecraft.client.MinecraftClient;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    /** True while the spear swap re-runs doAttack, so the inner call goes straight to vanilla. */
    @Unique
    private boolean bimbimbambam$inSpearSwap;

    @Shadow
    private boolean doAttack() {
        throw new AssertionError("shadowed");
    }

    /** Declared first so the spear swap sees the retargeted crosshair. */
    @Inject(method = "doAttack", at = @At("HEAD"))
    private void bimbimbambam$tickBackTrack(CallbackInfoReturnable<Boolean> cir) {
        if (!bimbimbambam$inSpearSwap) BackTrackModule.retargetAttack((MinecraftClient) (Object) this);
    }

    @Inject(method = "doAttack", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$spearSwap(CallbackInfoReturnable<Boolean> cir) {
        if (bimbimbambam$inSpearSwap) return;

        bimbimbambam$inSpearSwap = true;
        try {
            Boolean result = SpearModule.tryAttack((MinecraftClient) (Object) this, this::doAttack);
            if (result != null) cir.setReturnValue(result);
        } finally {
            bimbimbambam$inSpearSwap = false;
        }
    }
}
