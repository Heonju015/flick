package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.client.module.KnockbackModule;
import dev.bimbimbambam.client.module.SusChunkModule;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ChunkDeltaUpdateS2CPacket;

/** Injects after forceMainThread so both handlers run on the client thread. */
@Mixin(ClientPlayNetworkHandler.class)
public abstract class ClientPlayNetworkHandlerMixin {
    private static final String FORCE_MAIN_THREAD = "Lnet/minecraft/network/NetworkThreadUtils;forceMainThread("
            + "Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/listener/PacketListener;"
            + "Lnet/minecraft/network/PacketApplyBatcher;)V";

    @Inject(method = "onEntityDamage", at = @At(value = "INVOKE", target = FORCE_MAIN_THREAD, shift = At.Shift.AFTER))
    private void bimbimbambam$onDamage(EntityDamageS2CPacket packet, CallbackInfo ci) {
        KnockbackModule.onDamage(packet.entityId());
    }

    @Inject(method = "onEntityVelocityUpdate", at = @At(value = "INVOKE", target = FORCE_MAIN_THREAD, shift = At.Shift.AFTER),
            cancellable = true)
    private void bimbimbambam$dropKnockback(EntityVelocityUpdateS2CPacket packet, CallbackInfo ci) {
        if (KnockbackModule.shouldDropVelocity(packet.getEntityId())) ci.cancel();
    }

    @Inject(method = "onBlockUpdate", at = @At(value = "INVOKE", target = FORCE_MAIN_THREAD, shift = At.Shift.AFTER))
    private void bimbimbambam$susBlockUpdate(BlockUpdateS2CPacket packet, CallbackInfo ci) {
        SusChunkModule.onUpdate(packet.getPos());
    }

    @Inject(method = "onChunkDeltaUpdate", at = @At(value = "INVOKE", target = FORCE_MAIN_THREAD, shift = At.Shift.AFTER))
    private void bimbimbambam$susSectionUpdate(ChunkDeltaUpdateS2CPacket packet, CallbackInfo ci) {
        packet.visitUpdates((pos, state) -> SusChunkModule.onUpdate(pos));
    }
}
