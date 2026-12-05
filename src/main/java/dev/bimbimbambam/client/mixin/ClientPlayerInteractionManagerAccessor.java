package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.network.ClientPlayerInteractionManager;

@Mixin(ClientPlayerInteractionManager.class)
public interface ClientPlayerInteractionManagerAccessor {
    /** Sends UpdateSelectedSlotC2SPacket if the selected slot differs from the last one sent. */
    @Invoker("syncSelectedSlot")
    void bimbimbambam$syncSelectedSlot();
}
