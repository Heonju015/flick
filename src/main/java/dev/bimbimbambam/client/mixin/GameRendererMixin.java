package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.feature.ClientState;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Util;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    private static final float ZOOM_ANIM_MS = 90f;

    /** Zoom: divides the world FOV (not the hand FOV) by the current zoom factor, eased in and out. */
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void bimbimbambam$zoom(Camera camera, float tickProgress, boolean changingFov,
                                   CallbackInfoReturnable<Float> cir) {
        ModSettings s = BimbimbambamClient.settings();
        if (s == null) return;

        long now = Util.getMeasuringTimeMs();
        float dt = Math.min(100f, now - ClientState.zoomLastFrameMs);
        ClientState.zoomLastFrameMs = now;
        float target = ClientState.zoomHeld ? 1f : 0f;
        ClientState.zoomProgress = s.features.zoom.animate
                ? ClientState.zoomProgress + (target - ClientState.zoomProgress) * Math.min(1f, dt / ZOOM_ANIM_MS)
                : target;
        if (ClientState.zoomProgress < 0.001f) ClientState.zoomProgress = 0f;

        if (!changingFov || ClientState.zoomProgress == 0f) return;
        float factor = 1f + (ClientState.zoomFactor - 1f) * ClientState.zoomProgress;
        cir.setReturnValue(cir.getReturnValueF() / factor);
    }

    /** No hurt cam: skip the camera tilt when taking damage. */
    @Inject(method = "tiltViewWhenHurt", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$noHurtCam(MatrixStack matrices, float tickProgress, CallbackInfo ci) {
        ModSettings s = BimbimbambamClient.settings();
        if (s != null && s.features.noHurtCam.enabled) ci.cancel();
    }
}
