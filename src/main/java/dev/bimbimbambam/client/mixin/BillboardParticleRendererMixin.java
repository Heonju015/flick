package dev.bimbimbambam.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.bimbimbambam.client.feature.OcclusionCulling;
import net.minecraft.client.particle.BillboardParticle;
import net.minecraft.client.particle.BillboardParticleRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Frustum;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Particles in the view frustum but behind opaque blocks are not drawn (see {@link OcclusionCulling}). */
@Mixin(BillboardParticleRenderer.class)
abstract class BillboardParticleRendererMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/Frustum;intersectPoint(DDD)Z"))
    private boolean bimbimbambam$occlusion(Frustum frustum, double x, double y, double z, Operation<Boolean> original,
                                           @Local(argsOnly = true) Camera camera,
                                           @Local(argsOnly = true) float tickProgress,
                                           @Local BillboardParticle particle) {
        if (!original.call(frustum, x, y, z)) return false;
        if (particle.getSize(tickProgress) > OcclusionCulling.MAX_PARTICLE_SIZE) return true;
        Vec3d cam = camera.getCameraPos();
        return OcclusionCulling.isParticleVisible(x, y, z, cam.x, cam.y, cam.z);
    }
}
