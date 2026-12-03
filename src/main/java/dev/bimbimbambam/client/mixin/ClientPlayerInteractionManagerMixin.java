package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.bimbimbambam.client.module.AnchorMacroModule;
import dev.bimbimbambam.client.module.BackTrackModule;
import dev.bimbimbambam.client.module.CritModule;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;

@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
    @Inject(method = "attackEntity", at = @At("HEAD"))
    private void bimbimbambam$onAttack(PlayerEntity player, Entity target, CallbackInfo ci) {
        // Send the fake fall before the attack packet so the server scores a crit.
        CritModule.onAttack(player, target);
        BackTrackModule.onAttack(target);
        dev.bimbimbambam.client.TargetTracker.onAttack(target);
        dev.bimbimbambam.client.module.HitSoundModule.onAttack(target);
    }

    @Inject(method = "interactBlock", at = @At("HEAD"))
    private void bimbimbambam$onInteractBlock(ClientPlayerEntity player, Hand hand, BlockHitResult hit,
                                              CallbackInfoReturnable<ActionResult> cir) {
        AnchorMacroModule.onInteractBlock(player, hand, hit);
    }

    @Inject(method = "interactBlock", at = @At("RETURN"))
    private void bimbimbambam$afterInteractBlock(ClientPlayerEntity player, Hand hand, BlockHitResult hit,
                                                 CallbackInfoReturnable<ActionResult> cir) {
        AnchorMacroModule.afterInteractBlock(cir.getReturnValue());
    }
}
