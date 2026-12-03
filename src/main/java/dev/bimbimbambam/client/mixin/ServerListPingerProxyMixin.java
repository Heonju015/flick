package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.client.ProxyManager;
import net.minecraft.client.network.MultiplayerServerListPinger;

/**
 * Proxy: the legacy (pre-1.7) fallback ping builds its own Netty bootstrap, outside ClientConnection, so it
 * would go direct and reveal your address. While the proxy is on it is skipped; the modern ping (through
 * the proxy) still runs, so only very old servers lose their MOTD in the list.
 */
@Mixin(MultiplayerServerListPinger.class)
public abstract class ServerListPingerProxyMixin {
    @Inject(method = "ping", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$noDirectLegacyPing(CallbackInfo ci) {
        if (ProxyManager.active()) ci.cancel();
    }
}
