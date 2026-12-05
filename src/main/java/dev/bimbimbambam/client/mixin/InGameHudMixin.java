package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.feature.FeatureSettings.TitleSizeConfig;
import dev.bimbimbambam.client.module.hud.ScoreboardHud;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.scoreboard.ScoreboardObjective;

/** Title size and scoreboard placement. Every HEAD push has its RETURN pop. */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
    private static final String SIDEBAR = "renderScoreboardSidebar(Lnet/minecraft/client/gui/DrawContext;"
            + "Lnet/minecraft/scoreboard/ScoreboardObjective;)V";

    @Inject(method = "renderTitleAndSubtitle", at = @At("HEAD"))
    private void bimbimbambam$titleBegin(DrawContext ctx, RenderTickCounter counter, CallbackInfo ci) {
        ctx.getMatrices().pushMatrix();
        ModSettings s = BimbimbambamClient.settings();
        if (s == null || !s.features.titleSize.enabled) return;
        TitleSizeConfig c = s.features.titleSize;
        float k = c.scale / 100f;
        float cx = ctx.getScaledWindowWidth() / 2f, cy = ctx.getScaledWindowHeight() / 2f;
        ctx.getMatrices().translate(cx, cy + c.offsetY);
        ctx.getMatrices().scale(k, k);
        ctx.getMatrices().translate(-cx, -cy);
    }

    @Inject(method = "renderTitleAndSubtitle", at = @At("RETURN"))
    private void bimbimbambam$titleEnd(DrawContext ctx, RenderTickCounter counter, CallbackInfo ci) {
        ctx.getMatrices().popMatrix();
    }

    @Inject(method = SIDEBAR, at = @At("HEAD"))
    private void bimbimbambam$sidebarBegin(DrawContext ctx, ScoreboardObjective objective, CallbackInfo ci) {
        ScoreboardHud.begin(ctx);
    }

    @Inject(method = SIDEBAR, at = @At("RETURN"))
    private void bimbimbambam$sidebarEnd(DrawContext ctx, ScoreboardObjective objective, CallbackInfo ci) {
        ScoreboardHud.end(ctx);
    }

    @Redirect(method = SIDEBAR, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/DrawContext;fill(IIIII)V"))
    private void bimbimbambam$sidebarFill(DrawContext ctx, int x1, int y1, int x2, int y2, int color) {
        ScoreboardHud.measure(x1, y1, x2, y2);
        ctx.fill(x1, y1, x2, y2, color);
    }
}
