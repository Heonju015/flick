package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.client.BodyRotation;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.entity.LivingEntity;

/** Body rotation: your own model (third person) is drawn with the body/head rotation, not the camera's. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererBodyRotationMixin {
    @Inject(method = "updateRenderState(Lnet/minecraft/entity/LivingEntity;Lnet/minecraft/client/render/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void bimbimbambam$bodyRotation(LivingEntity entity, LivingEntityRenderState state, float tickDelta, CallbackInfo ci) {
        BodyRotation body = BodyRotation.SHARED;
        if (!body.active() || entity != MinecraftClient.getInstance().player) return;
        if (!body.headOnly()) { // head-only: vanilla body/head yaw stay, just the pitch below
            state.bodyYaw = body.lerpYaw(tickDelta);
            state.relativeHeadYaw = 0f; // head faces the same way as the body
        }
        state.pitch = body.lerpPitch(tickDelta);
    }
}
