package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.client.ProxyManager;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;

/**
 * Proxy: the channel initializer of {@code ClientConnection.connect(InetSocketAddress, ...)} (anonymous
 * class 1, which every remote connection uses: joins and server-list pings). The proxy handler goes first
 * in the pipeline, next to the socket, below Minecraft's own handlers.
 */
@Mixin(targets = "net.minecraft.network.ClientConnection$1")
public abstract class ClientConnectionProxyMixin {
    @Inject(method = "initChannel", at = @At("TAIL"))
    private void bimbimbambam$addProxy(Channel channel, CallbackInfo ci) {
        ChannelHandler handler = ProxyManager.newHandler();
        if (handler != null) channel.pipeline().addFirst(ProxyManager.HANDLER_NAME, handler);
    }
}
