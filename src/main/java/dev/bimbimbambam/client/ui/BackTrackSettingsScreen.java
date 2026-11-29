package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.BackTrackSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.module.BackTrackModule;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Settings of the BackTrack module, opened by right-clicking its card. */
public final class BackTrackSettingsScreen extends BaseScreen {
    private static final int ROWS = 8;
    private static final int SWATCH = 12;
    private static final int SWATCH_GAP = 3;

    private float knobT, renderKnobT, ticksKnobT;
    private Rect rowEnabled, rowLatency, rowRender, rowColor, rowTicks, rowRenderTicks, rowToggle, rowStatus;
    private Rect tickMinus, tickPlus, tickBar, renderTicksSwitch;
    private Rect switchRect, renderSwitch, minusRect, plusRect, barRect, toggleKeyBox;
    private final Rect[] swatches = new Rect[BackTrackSettings.COLOR_PRESETS.length];

    public BackTrackSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.backtrack"), parent, root, store);
        this.knobT = bt().enabled ? 1f : 0f;
        this.renderKnobT = bt().renderServerPos ? 1f : 0f;
        this.ticksKnobT = bt().renderTicks ? 1f : 0f;
    }

    private BackTrackSettings bt() {
        return root.backtrack;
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

        rowTicks = rowAt(y);
        tickPlus = controlAt(rowTicks, 16, 16);
        tickBar = new Rect(tickPlus.x() - 4 - 70, tickPlus.y(), 70, 16);
        tickMinus = new Rect(tickBar.x() - 4 - 16, tickPlus.y(), 16, 16);
        y += ROW_H;

        rowRenderTicks = rowAt(y);
        renderTicksSwitch = controlAt(rowRenderTicks, 26, 12);
        y += ROW_H;

        rowToggle = rowAt(y);
        toggleKeyBox = controlAt(rowToggle, 90, 16);
        y += ROW_H;

        rowStatus = rowAt(y);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.backtrack.subtitle");
    }

    @Override
    protected Text badge() {
        return Text.translatable("bimbimbambam.gui.lag.delay.value", bt().latencyMs);
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;

        if (rowEnabled.contains(mx, my)) {
            bt().enabled = !bt().enabled;
        } else if (minusRect.contains(mx, my)) {
            stepLatency(-1);
        } else if (plusRect.contains(mx, my)) {
            stepLatency(1);
        } else if (barRect.contains(mx, my)) {
            double t = (mx - barRect.x()) / (double) barRect.w();
            int span = BackTrackSettings.MAX_LATENCY_MS - BackTrackSettings.MIN_LATENCY_MS;
            bt().latencyMs = BackTrackSettings.clampLatency(BackTrackSettings.MIN_LATENCY_MS + (int) Math.round(t * span));
        } else if (toggleKeyBox.contains(mx, my)) {
            listen(KeySlot.BACKTRACK_TOGGLE);
        } else if (tickMinus.contains(mx, my)) {
            stepTicks(-1);
        } else if (tickPlus.contains(mx, my)) {
            stepTicks(1);
        } else if (tickBar.contains(mx, my)) {
            double t = (mx - tickBar.x()) / (double) tickBar.w();
            bt().ticks = BackTrackSettings.clampTicks((int) Math.round(t * BackTrackSettings.MAX_TICKS));
        } else if (rowRenderTicks.contains(mx, my)) {
            bt().renderTicks = !bt().renderTicks;
        } else if (rowRender.contains(mx, my)) {
            bt().renderServerPos = !bt().renderServerPos;
        } else {
            for (int i = 0; i < swatches.length; i++) {
                if (swatches[i].contains(mx, my)) {
                    bt().serverPosColor = BackTrackSettings.COLOR_PRESETS[i];
                    return true;
                }
            }
            return false;
        }
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        int dir = vertical > 0 ? 1 : -1;
        if (rowLatency.contains(mx, my)) stepLatency(dir);
        else if (rowTicks.contains(mx, my)) stepTicks(dir);
        else return false;
        return true;
    }

    private void stepTicks(int steps) {
        bt().ticks = BackTrackSettings.clampTicks(bt().ticks + steps);
    }

    private void stepLatency(int steps) {
        bt().latencyMs = BackTrackSettings.clampLatency(bt().latencyMs + steps * BackTrackSettings.LATENCY_STEP_MS);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, bt().enabled ? 1f : 0f, dtMs);
        renderKnobT = approach(renderKnobT, bt().renderServerPos ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.backtrack.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowLatency, "bimbimbambam.gui.backtrack.latency", "bimbimbambam.gui.backtrack.latency.desc");
        int latency = bt().latencyMs;
        drawStepper(ctx, fade, mx, my, minusRect, "-", latency > BackTrackSettings.MIN_LATENCY_MS);
        drawStepper(ctx, fade, mx, my, plusRect, "+", latency < BackTrackSettings.MAX_LATENCY_MS);
        float t = (latency - BackTrackSettings.MIN_LATENCY_MS)
                / (float) (BackTrackSettings.MAX_LATENCY_MS - BackTrackSettings.MIN_LATENCY_MS);
        drawValueBar(ctx, fade, barRect, t, Text.translatable("bimbimbambam.gui.lag.delay.value", latency));

        drawRowBase(ctx, fade, mx, my, rowRender, "bimbimbambam.gui.backtrack.render", "bimbimbambam.gui.backtrack.render.desc");
        drawSwitch(ctx, fade, renderSwitch, renderKnobT);

        drawRowBase(ctx, fade, mx, my, rowColor, "bimbimbambam.gui.backtrack.color", "bimbimbambam.gui.backtrack.color.desc");
        for (int i = 0; i < swatches.length; i++) {
            Rect s = swatches[i];
            boolean selected = bt().serverPosColor == BackTrackSettings.COLOR_PRESETS[i];
            if (selected || s.contains(mx, my)) {
                roundRect(ctx, s.x() - 1, s.y() - 1, s.w() + 2, s.h() + 2, argb(TEXT, (selected ? 1f : 0.4f) * fade));
            }
            roundRect(ctx, s, argb(BackTrackSettings.COLOR_PRESETS[i], fade));
        }

        drawRowBase(ctx, fade, mx, my, rowTicks, "bimbimbambam.gui.backtrack.ticks", "bimbimbambam.gui.backtrack.ticks.desc");
        int n = bt().ticks;
        drawStepper(ctx, fade, mx, my, tickMinus, "-", n > 0);
        drawStepper(ctx, fade, mx, my, tickPlus, "+", n < BackTrackSettings.MAX_TICKS);
        drawValueBar(ctx, fade, tickBar, n / (float) BackTrackSettings.MAX_TICKS, n == 0
                ? Text.translatable("bimbimbambam.gui.off")
                : Text.translatable("bimbimbambam.gui.backtrack.ticks.value", n));

        ticksKnobT = approach(ticksKnobT, bt().renderTicks ? 1f : 0f, dtMs);
        drawRowBase(ctx, fade, mx, my, rowRenderTicks, "bimbimbambam.gui.backtrack.render_ticks",
                "bimbimbambam.gui.backtrack.render_ticks.desc");
        drawSwitch(ctx, fade, renderTicksSwitch, ticksKnobT);

        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.BACKTRACK_TOGGLE);
        drawStatusRow(ctx, fade);
    }

    private void drawStatusRow(DrawContext ctx, float fade) {
        ctx.drawText(textRenderer, f(Text.translatable("bimbimbambam.gui.backtrack.status")), px + PAD, rowStatus.y() + 5,
                argb(TEXT, fade), false);
        Text status;
        int color;
        if (client == null || client.player == null) {
            status = Text.translatable("bimbimbambam.gui.lag.status.no_world");
            color = SUBTEXT;
        } else if (!bt().enabled) {
            status = Text.translatable("bimbimbambam.gui.backtrack.status.off");
            color = SUBTEXT;
        } else {
            Text name = BackTrackModule.delayedTargetName();
            status = name == null
                    ? Text.translatable("bimbimbambam.gui.backtrack.status.idle")
                    : Text.translatable("bimbimbambam.gui.backtrack.status.active", name);
            color = name == null ? SUBTEXT : ACCENT;
        }
        ctx.drawText(textRenderer, f(status), px + PAD, rowStatus.y() + 15, argb(color, fade), false);
    }
}
