package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.client.module.combat.NoClipModule;
import net.minecraft.client.network.ClientPlayerEntity;

/**
 * NoClip: PlayerEntity.tick resets {@code noClip} to "is spectator" every tick before movement runs;
 * this sets it again at the start of tickMovement, so travel/move skip collision and the push-out.
 * It stays set until the next tick, so the in-wall overlay is skipped too.
 */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityNoClipMixin {
    @Inject(method = "tickMovement", at = @At("HEAD"))
    private void bimbimbambam$noClip(CallbackInfo ci) {
        ClientPlayerEntity self = (ClientPlayerEntity) (Object) this;
        if (NoClipModule.active(self)) {
            self.noClip = true;
            self.setOnGround(false);
        }
    }
}
