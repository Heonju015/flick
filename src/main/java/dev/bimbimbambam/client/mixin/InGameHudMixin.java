package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.pipeline.RenderPipeline;

import dev.bimbimbambam.client.module.CrosshairModule;
import dev.bimbimbambam.client.module.ScoreboardModule;
import dev.bimbimbambam.client.module.TitleSizeModule;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.scoreboard.ScoreboardObjective;
import net.minecraft.util.Identifier;

/** Title size, scoreboard placement and the custom crosshair. */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
    private static final String SIDEBAR = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;"
            + "Lnet/minecraft/scoreboard/ScoreboardObjective;)V";

    @Inject(method = "renderTitleAndSubtitle", at = @At("HEAD"))
    private void bimbimbambam$titleBegin(DrawContext ctx, RenderTickCounter counter, CallbackInfo ci) {
        TitleSizeModule.begin(ctx);
    }

    @Inject(method = "renderTitleAndSubtitle", at = @At("RETURN"))
    private void bimbimbambam$titleEnd(DrawContext ctx, RenderTickCounter counter, CallbackInfo ci) {
        TitleSizeModule.end(ctx);
    }

    @Inject(method = SIDEBAR, at = @At("HEAD"))
    private void bimbimbambam$sidebarBegin(DrawContext ctx, ScoreboardObjective objective, CallbackInfo ci) {
        ScoreboardModule.begin(ctx);
    }

    @Inject(method = SIDEBAR, at = @At("RETURN"))
    private void bimbimbambam$sidebarEnd(DrawContext ctx, ScoreboardObjective objective, CallbackInfo ci) {
        ScoreboardModule.end(ctx);
    }

    @Redirect(method = SIDEBAR, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/DrawContext;fill(IIIII)V"))
    private void bimbimbambam$sidebarFill(DrawContext ctx, int x1, int y1, int x2, int y2, int color) {
        ScoreboardModule.measure(x1, y1, x2, y2);
        ctx.fill(x1, y1, x2, y2, color);
    }

    @Redirect(method = "renderCrosshair", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/DrawContext;drawGuiTexture(Lcom/mojang/blaze3d/pipeline/RenderPipeline;"
                    + "Lnet/minecraft/util/Identifier;IIII)V"))
    private void bimbimbambam$crosshair(DrawContext ctx, RenderPipeline pipeline, Identifier sprite, int x, int y, int w, int h) {
        if (!CrosshairModule.draw(ctx)) ctx.drawGuiTexture(pipeline, sprite, x, y, w, h);
    }
}
