package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import net.minecraft.client.gui.hud.InGameOverlayRenderer;

@Mixin(InGameOverlayRenderer.class)
public abstract class InGameOverlayRendererMixin {
    /** Low fire: pushes the first-person fire overlay further down (y of its only translate call). */
    @ModifyArg(method = "renderFireOverlay",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/util/math/MatrixStack;translate(FFF)V"),
            index = 1)
    private static float bimbimbambam$lowFire(float y) {
        ModSettings s = BimbimbambamClient.settings();
        if (s == null || !s.features.lowFire.enabled) return y;
        return y - s.features.lowFire.lower / 100f;
    }
}
