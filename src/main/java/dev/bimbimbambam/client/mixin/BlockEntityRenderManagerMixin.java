package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import dev.bimbimbambam.client.feature.OcclusionCulling;
import dev.bimbimbambam.client.feature.Performance;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.block.entity.BlockEntityRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

@Mixin(BlockEntityRenderManager.class)
public abstract class BlockEntityRenderManagerMixin {
    private static final double MAX_SQ = (double) Performance.BLOCK_ENTITY_DISTANCE * Performance.BLOCK_ENTITY_DISTANCE;

    @Shadow
    private Vec3d cameraPos;

    /** Block entity culling: a shorter render distance than the renderer's own (64 blocks for most). */
    @ModifyExpressionValue(method = "getRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/block/entity/BlockEntityRenderer;isInRenderDistance(Lnet/minecraft/block/entity/BlockEntity;Lnet/minecraft/util/math/Vec3d;)Z"))
    private boolean bimbimbambam$blockEntityCulling(boolean inRange, @Local(argsOnly = true) BlockEntity blockEntity,
                                                    @Local BlockEntityRenderer<?, ?> renderer) {
        if (!inRange || cameraPos == null) return inRange;
        BlockPos pos = blockEntity.getPos();
        if (Vec3d.ofCenter(pos).squaredDistanceTo(cameraPos) > MAX_SQ) return false;
        // Occlusion culling. Beacon beams and the like draw far outside their block: never culled. The
        // rest is tested with the block grown half a block sideways and one up (banners, beds, signs).
        if (renderer.rendersOutsideBoundingBox()) return true;
        Box box = new Box(pos.getX() - 0.5, pos.getY(), pos.getZ() - 0.5, pos.getX() + 1.5, pos.getY() + 2, pos.getZ() + 1.5);
        return OcclusionCulling.isVisible(OcclusionCulling.blockKey(pos), box, cameraPos.x, cameraPos.y, cameraPos.z);
    }
}
