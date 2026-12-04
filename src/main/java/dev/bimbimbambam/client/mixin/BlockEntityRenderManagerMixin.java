package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.block.entity.BlockEntityRenderManager;
import net.minecraft.util.math.Vec3d;

@Mixin(BlockEntityRenderManager.class)
public abstract class BlockEntityRenderManagerMixin {
    @Shadow
    private Vec3d cameraPos;

    /** Block entity culling: a shorter render distance than the renderer's own (64 blocks for most). */
    @ModifyExpressionValue(method = "getRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/block/entity/BlockEntityRenderer;isInRenderDistance(Lnet/minecraft/block/entity/BlockEntity;Lnet/minecraft/util/math/Vec3d;)Z"))
    private boolean bimbimbambam$blockEntityCulling(boolean inRange, @Local(argsOnly = true) BlockEntity blockEntity) {
        ModSettings s = BimbimbambamClient.settings();
        if (!inRange || s == null || !s.features.blockEntityCulling.enabled || cameraPos == null) return inRange;
        double max = s.features.blockEntityCulling.distance;
        return Vec3d.ofCenter(blockEntity.getPos()).squaredDistanceTo(cameraPos) <= max * max;
    }
}
