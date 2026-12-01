package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.client.module.AnimationModule;
import dev.bimbimbambam.client.module.ViewModelModule;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;

/**
 * View Model and Animations render hooks on the first-person item renderer.
 *
 * <ul>
 *   <li>View Model: wraps {@code renderFirstPersonItem} in a matrix push / transform / pop so the
 *       per-hand offset and scale apply. The push at HEAD and pop at every RETURN keep the stack
 *       balanced across early exits; both guards read the same render-thread state. Rotation is
 *       applied at the end of {@code applyEquipOffset}, where the origin is at the hand.</li>
 *   <li>Animations: cancels {@code applySwingOffset} and substitutes a custom swing motion.</li>
 * </ul>
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"))
    private void bimbimbambam$viewModelPush(AbstractClientPlayerEntity player, float tickDelta, float pitch,
            Hand hand, float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
            OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
        if (ViewModelModule.positionActive()) {
            matrices.push();
            ViewModelModule.applyViewModel(matrices, bimbimbambam$rightSide(player, hand));
        }
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"))
    private void bimbimbambam$viewModelPop(AbstractClientPlayerEntity player, float tickDelta, float pitch,
            Hand hand, float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
            OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
        if (ViewModelModule.positionActive()) {
            matrices.pop();
        }
    }

    /** View Model rotation: the equip offset has just moved the origin to the hand. */
    @Inject(method = "applyEquipOffset", at = @At("TAIL"))
    private void bimbimbambam$viewModelRotation(MatrixStack matrices, Arm arm, float equipProgress, CallbackInfo ci) {
        if (ViewModelModule.positionActive()) ViewModelModule.applyRotation(matrices, arm == Arm.RIGHT);
    }

    @Inject(method = "applySwingOffset", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$swingAnimation(MatrixStack matrices, Arm arm, float swingProgress, CallbackInfo ci) {
        if (AnimationModule.customSwing()) {
            AnimationModule.applySwing(matrices, arm, swingProgress);
            ci.cancel();
        }
    }

    /** The on-screen side of the item: the player's main arm, flipped for the off hand. */
    private static boolean bimbimbambam$rightSide(AbstractClientPlayerEntity player, Hand hand) {
        Arm arm = player.getMainArm();
        if (hand == Hand.OFF_HAND) arm = arm.getOpposite();
        return arm == Arm.RIGHT;
    }
}
