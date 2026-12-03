package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.client.BodyRotation;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;

/**
 * Body rotation: while {@link BodyRotation#SHARED} is active, the movement packets are built from its
 * yaw/pitch instead of the camera's, and the camera rotation is put back right after.
 */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityBodyRotationMixin {
    @Unique
    private boolean bimbimbambam$swapped;
    @Unique
    private float bimbimbambam$camYaw, bimbimbambam$camPitch;

    @Inject(method = "sendMovementPackets", at = @At("HEAD"))
    private void bimbimbambam$useBodyRotation(CallbackInfo ci) {
        BodyRotation body = BodyRotation.SHARED;
        if (!body.active()) return;
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        bimbimbambam$camYaw = self.getYaw();
        bimbimbambam$camPitch = self.getPitch();
        // Same turn count as the camera, so the yaw the server sees never spins a full circle.
        if (!body.headOnly()) self.setYaw(bimbimbambam$camYaw + MathHelper.wrapDegrees(body.yaw() - bimbimbambam$camYaw));
        self.setPitch(body.pitch());
        bimbimbambam$swapped = true;
    }

    @Inject(method = "sendMovementPackets", at = @At("RETURN"))
    private void bimbimbambam$restoreCamera(CallbackInfo ci) {
        if (!bimbimbambam$swapped) return;
        bimbimbambam$swapped = false;
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        self.setYaw(bimbimbambam$camYaw);
        self.setPitch(bimbimbambam$camPitch);
    }
}
