package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import org.spongepowered.asm.mixin.Shadow;

import dev.bimbimbambam.client.module.combat.BackTrackModule;
import dev.bimbimbambam.client.module.combat.BlinkModule;
import dev.bimbimbambam.client.module.combat.LagModule;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.state.NetworkState;

@Mixin(ClientConnection.class)
public abstract class ClientConnectionMixin {
    @Shadow
    private volatile PacketListener packetListener;

    /** Incoming: after channelRead0's open/listener/accepts checks, right before dispatch. */
    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/packet/Packet;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/ClientConnection;handlePacket("
                    + "Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/listener/PacketListener;)V"),
            cancellable = true)
    private void bimbimbambam$holdIncoming(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
        if (BackTrackModule.onReceive((ClientConnection) (Object) this, packet, packetListener)) ci.cancel();
    }

    @Inject(method = "send(Lnet/minecraft/network/packet/Packet;Lio/netty/channel/ChannelFutureListener;Z)V",
            at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$delaySend(Packet<?> packet, ChannelFutureListener listener, boolean flush, CallbackInfo ci) {
        if (BlinkModule.intercept((ClientConnection) (Object) this, packet, listener, flush)) {
            ci.cancel();
            return;
        }
        if (LagModule.intercept((ClientConnection) (Object) this, packet, listener, flush)) ci.cancel();
    }

    @Inject(method = "transitionOutbound", at = @At("HEAD"))
    private void bimbimbambam$flushBeforeTransition(NetworkState<?> state, CallbackInfo ci) {
        BlinkModule.beforeOutboundTransition((ClientConnection) (Object) this);
        LagModule.beforeOutboundTransition((ClientConnection) (Object) this);
    }
}
