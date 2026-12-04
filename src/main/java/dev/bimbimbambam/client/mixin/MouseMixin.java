package dev.bimbimbambam.client.mixin;

import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.feature.ClientState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.Mouse;
import net.minecraft.client.input.MouseInput;
import net.minecraft.util.Util;

@Mixin(Mouse.class)
public abstract class MouseMixin {
    private static final float ZOOM_STEP = 1.15f, MIN_ZOOM = 1.5f, MAX_ZOOM = 50f;

    @Shadow
    @Final
    private MinecraftClient client;

    /** While zoomed, the wheel changes the zoom instead of the hotbar slot. */
    @Inject(method = "onMouseScroll", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$zoomScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        ModSettings s = BimbimbambamClient.settings();
        if (s == null || !ClientState.zoomHeld || !s.features.zoom.scroll) return;
        if (client.currentScreen != null || vertical == 0) return;
        float f = ClientState.zoomFactor * (vertical > 0 ? ZOOM_STEP : 1f / ZOOM_STEP);
        ClientState.zoomFactor = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, f));
        ci.cancel();
    }

    /** CPS counting: in-game presses only, so clicking through menus doesn't count. */
    @Inject(method = "onMouseButton", at = @At("HEAD"))
    private void bimbimbambam$countClick(long window, MouseInput input, int action, CallbackInfo ci) {
        if (action != GLFW.GLFW_PRESS || client.currentScreen != null) return;
        if (input.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) ClientState.LEFT_CPS.click(Util.getMeasuringTimeMs());
        else if (input.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) ClientState.RIGHT_CPS.click(Util.getMeasuringTimeMs());
    }
}
