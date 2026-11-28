package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.LagSettings;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.module.LagModule;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** BackTrack settings, opened from the Lag screen. Active only while the Lag module is enabled. */
public final class BackTrackSettingsScreen extends BaseScreen {
    private static final int ROWS = 5;
    private static final int SWATCH = 12;
    private static final int SWATCH_GAP = 3;

    private float knobT, renderKnobT;
    private Rect rowEnabled, rowLatency, rowRender, rowColor, rowStatus;
    private Rect switchRect, renderSwitch, minusRect, plusRect, barRect;
    private final Rect[] swatches = new Rect[LagSettings.COLOR_PRESETS.length];

    public BackTrackSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.gui.backtrack"), parent, root, store);
        this.knobT = lag().backtrack ? 1f : 0f;
        this.renderKnobT = lag().renderServerPos ? 1f : 0f;
    }

    private LagSettings lag() {
        return root.lag;
    }

    @Override
    protected int contentHeight() {
        return ROWS * ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        int y = top;
        rowEnabled = rowAt(y);
        switchRect = controlAt(rowEnabled, 26, 12);
        y += ROW_H;

        rowLatency = rowAt(y);
        plusRect = controlAt(rowLatency, 16, 16);
        barRect = new Rect(plusRect.x() - 4 - 70, plusRect.y(), 70, 16);
        minusRect = new Rect(barRect.x() - 4 - 16, plusRect.y(), 16, 16);
        y += ROW_H;

        rowRender = rowAt(y);
        renderSwitch = controlAt(rowRender, 26, 12);
        y += ROW_H;

        rowColor = rowAt(y);
        int total = swatches.length * SWATCH + (swatches.length - 1) * SWATCH_GAP;
        Rect area = controlAt(rowColor, total, SWATCH);
        for (int i = 0; i < swatches.length; i++) {
            swatches[i] = new Rect(area.x() + i * (SWATCH + SWATCH_GAP), area.y(), SWATCH, SWATCH);
        }
        y += ROW_H;

        rowStatus = rowAt(y);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.backtrack.subtitle");
    }

    @Override
    protected Text badge() {
        return Text.translatable("bimbimbambam.gui.lag.delay.value", lag().backtrackLatencyMs);
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;

        if (rowEnabled.contains(mx, my)) {
            lag().backtrack = !lag().backtrack;
            if (lag().backtrack && lag().freezePlayers) {
                // Freezing every player would hide the delayed target; the two don't combine.
                lag().freezePlayers = false;
                showNotice(Text.translatable("bimbimbambam.gui.backtrack.notice.freeze_off"));
            }
        } else if (minusRect.contains(mx, my)) {
            stepLatency(-1);
        } else if (plusRect.contains(mx, my)) {
            stepLatency(1);
        } else if (barRect.contains(mx, my)) {
            double t = (mx - barRect.x()) / (double) barRect.w();
            int span = LagSettings.MAX_BACKTRACK_MS - LagSettings.MIN_BACKTRACK_MS;
            lag().backtrackLatencyMs = LagSettings.clampBacktrack(LagSettings.MIN_BACKTRACK_MS + (int) Math.round(t * span));
        } else if (rowRender.contains(mx, my)) {
            lag().renderServerPos = !lag().renderServerPos;
        } else {
            for (int i = 0; i < swatches.length; i++) {
                if (swatches[i].contains(mx, my)) {
                    lag().serverPosColor = LagSettings.COLOR_PRESETS[i];
                    return true;
                }
            }
            return false;
        }
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        if (!rowLatency.contains(mx, my)) return false;
        stepLatency(vertical > 0 ? 1 : -1);
        return true;
    }

    private void stepLatency(int steps) {
        lag().backtrackLatencyMs = LagSettings.clampBacktrack(lag().backtrackLatencyMs + steps * LagSettings.DELAY_STEP_MS);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, lag().backtrack ? 1f : 0f, dtMs);
        renderKnobT = approach(renderKnobT, lag().renderServerPos ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.backtrack.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowLatency, "bimbimbambam.gui.backtrack.latency", "bimbimbambam.gui.backtrack.latency.desc");
        int latency = lag().backtrackLatencyMs;
        drawStepper(ctx, fade, mx, my, minusRect, "-", latency > LagSettings.MIN_BACKTRACK_MS);
        drawStepper(ctx, fade, mx, my, plusRect, "+", latency < LagSettings.MAX_BACKTRACK_MS);
        float t = (latency - LagSettings.MIN_BACKTRACK_MS) / (float) (LagSettings.MAX_BACKTRACK_MS - LagSettings.MIN_BACKTRACK_MS);
        drawValueBar(ctx, fade, barRect, t, Text.translatable("bimbimbambam.gui.lag.delay.value", latency));

        drawRowBase(ctx, fade, mx, my, rowRender, "bimbimbambam.gui.backtrack.render", "bimbimbambam.gui.backtrack.render.desc");
        drawSwitch(ctx, fade, renderSwitch, renderKnobT);

        drawRowBase(ctx, fade, mx, my, rowColor, "bimbimbambam.gui.backtrack.color", "bimbimbambam.gui.backtrack.color.desc");
        for (int i = 0; i < swatches.length; i++) {
            Rect r = swatches[i];
            boolean selected = lag().serverPosColor == LagSettings.COLOR_PRESETS[i];
            if (selected || r.contains(mx, my)) {
                roundRect(ctx, r.x() - 1, r.y() - 1, r.w() + 2, r.h() + 2, argb(TEXT, (selected ? 1f : 0.4f) * fade));
            }
            roundRect(ctx, r, argb(LagSettings.COLOR_PRESETS[i], fade));
        }

        drawStatusRow(ctx, fade);
    }

    private void drawStatusRow(DrawContext ctx, float fade) {
        ctx.drawText(textRenderer, Text.translatable("bimbimbambam.gui.backtrack.status"), px + PAD, rowStatus.y() + 5,
                argb(TEXT, fade), false);
        Text status;
        int color;
        if (client == null || client.player == null) {
            status = Text.translatable("bimbimbambam.gui.lag.status.no_world");
            color = SUBTEXT;
        } else if (!lag().enabled) {
            status = Text.translatable("bimbimbambam.gui.backtrack.status.module_off");
            color = WARN;
        } else if (!lag().backtrack) {
            status = Text.translatable("bimbimbambam.gui.backtrack.status.off");
            color = SUBTEXT;
        } else {
            Text target = LagModule.backtrackTargetName();
            status = target == null
                    ? Text.translatable("bimbimbambam.gui.backtrack.status.idle")
                    : Text.translatable("bimbimbambam.gui.backtrack.status.active", target);
            color = target == null ? SUBTEXT : ACCENT;
        }
        ctx.drawText(textRenderer, status, px + PAD, rowStatus.y() + 15, argb(color, fade), false);
    }
}
