package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.feature.OcclusionCulling;
import dev.bimbimbambam.client.feature.Performance;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;

@Mixin(EntityRenderManager.class)
public abstract class EntityRenderManagerMixin {
    private static final double MAX_SQ = (double) Performance.ENTITY_DISTANCE * Performance.ENTITY_DISTANCE;

    /** Entity culling: far entities are not drawn (they still exist and tick). Players always are. */
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$entityCulling(Entity entity, Frustum frustum, double camX, double camY, double camZ,
                                            CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof PlayerEntity) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (entity == client.getCameraEntity() || entity.hasPassenger(client.player)) return;
        if (entity.squaredDistanceTo(camX, camY, camZ) > MAX_SQ) cir.setReturnValue(false);
    }

    /**
     * Occlusion culling, after vanilla's frustum check passed: an entity entirely behind opaque blocks is
     * not drawn. Never for players, named or glowing entities (their name tag / outline shows through
     * walls), large entities, the camera entity or what it rides.
     */
    @Inject(method = "shouldRender", at = @At("RETURN"), cancellable = true)
    private void bimbimbambam$occlusionCulling(Entity entity, Frustum frustum, double camX, double camY, double camZ,
                                               CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() || entity instanceof PlayerEntity || entity.hasCustomName() || entity.isGlowing()) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (entity == client.getCameraEntity() || entity.hasPassenger(client.player) || client.hasOutline(entity)) return;
        Box box = entity.getBoundingBox();
        if (box.getLengthX() > 4 || box.getLengthY() > 4 || box.getLengthZ() > 4) return;
        if (!OcclusionCulling.isVisible(OcclusionCulling.entityKey(entity.getId()), box, camX, camY, camZ)) {
            cir.setReturnValue(false);
        }
    }
}
