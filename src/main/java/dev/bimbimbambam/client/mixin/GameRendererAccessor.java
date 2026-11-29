package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;

@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
    /** Field of view in degrees as used for the world projection this frame. */
    @Invoker("getFov")
    float bimbimbambam$getFov(Camera camera, float tickProgress, boolean changingFov);
}
