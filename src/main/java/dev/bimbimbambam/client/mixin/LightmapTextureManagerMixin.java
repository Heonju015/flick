package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import net.minecraft.client.render.LightmapTextureManager;

@Mixin(LightmapTextureManager.class)
public abstract class LightmapTextureManagerMixin {
    /** Gamma the lightmap uses while fullbright is on. The options file is never touched. */
    private static final double FULLBRIGHT_GAMMA = 16.0;

    /** Fullbright: replaces the gamma value read inside update(), the first getValue() after getGamma(). */
    @ModifyExpressionValue(method = "update",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/option/SimpleOption;getValue()Ljava/lang/Object;",
                    ordinal = 0),
            slice = @Slice(from = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/option/GameOptions;getGamma()Lnet/minecraft/client/option/SimpleOption;")))
    private Object bimbimbambam$fullbright(Object gamma) {
        ModSettings s = BimbimbambamClient.settings();
        return s != null && s.features.fullbright.enabled ? (Object) FULLBRIGHT_GAMMA : gamma;
    }
}
