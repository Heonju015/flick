package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.feature.FeatureSettings.EntityCullConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

@Mixin(EntityRenderManager.class)
public abstract class EntityRenderManagerMixin {
    /** Entity culling: entities beyond the distance are not drawn (they still exist and tick). */
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$entityCulling(Entity entity, Frustum frustum, double camX, double camY, double camZ,
                                            CallbackInfoReturnable<Boolean> cir) {
        ModSettings s = BimbimbambamClient.settings();
        if (s == null || !s.features.entityCulling.enabled) return;
        EntityCullConfig c = s.features.entityCulling;
        MinecraftClient client = MinecraftClient.getInstance();
        if (entity == client.getCameraEntity() || entity == client.player) return;
        if (c.keepPlayers && entity instanceof PlayerEntity) return;
        if (entity.hasPassenger(client.player) || entity.hasVehicle() && entity.getVehicle() == client.player) return;
        double max = c.distance;
        if (entity.squaredDistanceTo(camX, camY, camZ) > max * max) cir.setReturnValue(false);
    }
}
