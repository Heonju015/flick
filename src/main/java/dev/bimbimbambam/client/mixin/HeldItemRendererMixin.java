package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.client.module.ViewModelModule;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Hand;

/**
 * View Model: wraps the first-person item render in a matrix push/transform/pop so the configured
 * offset and scale are applied to the held item. The push at HEAD and pop at every RETURN keep the
 * matrix stack balanced across the method's early exits; both guards read the same render-thread state.
 */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    @Inject(method = "renderFirstPersonItem", at = @At("HEAD"))
    private void bimbimbambam$viewModelPush(AbstractClientPlayerEntity player, float tickDelta, float pitch,
            Hand hand, float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices,
            OrderedRenderCommandQueue queue, int light, CallbackInfo ci) {
        if (ViewModelModule.positionActive()) {
            matrices.push();
            ViewModelModule.applyViewModel(matrices);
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
}
