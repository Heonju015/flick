package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.client.feature.HandVisuals;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;

/**
 * View Model and Animations on the first-person item renderer. The push at HEAD and the pop at every
 * RETURN keep the matrix stack balanced; both read the same state, captured at HEAD.
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    private boolean bimbimbambam$pushed;

    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"))
    private void bimbimbambam$viewModelPush(AbstractClientPlayerEntity player, float tickDelta, float pitch,
            Hand hand, float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
            OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
        bimbimbambam$pushed = HandVisuals.viewModelActive();
        if (bimbimbambam$pushed) {
            matrices.push();
            HandVisuals.applyViewModel(matrices, bimbimbambam$rightSide(player, hand));
        }
    }

    @Inject(method = "renderFirstPersonItem", at = @At("RETURN"))
    private void bimbimbambam$viewModelPop(AbstractClientPlayerEntity player, float tickDelta, float pitch,
            Hand hand, float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
            OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
        if (bimbimbambam$pushed) {
            bimbimbambam$pushed = false;
            matrices.pop();
        }
    }

    @Inject(method = "applyEquipOffset", at = @At("TAIL"))
    private void bimbimbambam$viewModelRotation(MatrixStack matrices, Arm arm, float equipProgress, CallbackInfo ci) {
        if (bimbimbambam$pushed) HandVisuals.applyRotation(matrices, arm == Arm.RIGHT);
    }

    @Inject(method = "applySwingOffset", at = @At("HEAD"), cancellable = true)
    private void bimbimbambam$swingAnimation(MatrixStack matrices, Arm arm, float swingProgress, CallbackInfo ci) {
        if (HandVisuals.customSwing()) {
            HandVisuals.applySwing(matrices, arm, swingProgress);
            ci.cancel();
        }
    }

    private static boolean bimbimbambam$rightSide(AbstractClientPlayerEntity player, Hand hand) {
        Arm arm = player.getMainArm();
        if (hand == Hand.OFF_HAND) arm = arm.getOpposite();
        return arm == Arm.RIGHT;
    }
}
