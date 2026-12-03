package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import io.netty.channel.Channel;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.Packet;

@Mixin(ClientConnection.class)
public interface ClientConnectionAccessor {
    @Accessor("channel")
    Channel bimbimbambam$channel();

    /** The dispatch channelRead0 uses: applies or hands the packet to the main-thread batcher. */
    @Invoker("handlePacket")
    static <T extends PacketListener> void bimbimbambam$handlePacket(Packet<T> packet, PacketListener listener) {
        throw new AssertionError("invoker");
    }
}
