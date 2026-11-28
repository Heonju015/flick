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
    private static final int ROWS = 7;
    private static final int SWATCH = 12;
    private static final int SWATCH_GAP = 3;

    private float knobT, renderKnobT;
    private Rect rowEnabled, rowLatency, rowReach, rowRender, rowColor, rowToggle, rowStatus;
    private Rect switchRect, renderSwitch, minusRect, plusRect, barRect, toggleKeyBox, reachMinus, reachPlus, reachBar;
    private final Rect[] swatches = new Rect[BackTrackSettings.COLOR_PRESETS.length];

    public BackTrackSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.backtrack"), parent, root, store);
        this.knobT = bt().enabled ? 1f : 0f;
        this.renderKnobT = bt().renderServerPos ? 1f : 0f;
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

        rowReach = rowAt(y);
        reachPlus = controlAt(rowReach, 16, 16);
        reachBar = new Rect(reachPlus.x() - 4 - 70, reachPlus.y(), 70, 16);
        reachMinus = new Rect(reachBar.x() - 4 - 16, reachPlus.y(), 16, 16);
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
        } else if (reachMinus.contains(mx, my)) {
            stepReach(-1);
        } else if (reachPlus.contains(mx, my)) {
            stepReach(1);
        } else if (reachBar.contains(mx, my)) {
            double t = (mx - reachBar.x()) / (double) reachBar.w();
            int span = BackTrackSettings.MAX_REACH_TENTHS - BackTrackSettings.MIN_REACH_TENTHS;
            bt().reachTenths = BackTrackSettings.clampReach(BackTrackSettings.MIN_REACH_TENTHS + (int) Math.round(t * span));
        } else if (toggleKeyBox.contains(mx, my)) {
            listen(KeySlot.BACKTRACK_TOGGLE);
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
        else if (rowReach.contains(mx, my)) stepReach(dir);
        else return false;
        return true;
    }

    private void stepReach(int steps) {
        bt().reachTenths = BackTrackSettings.clampReach(bt().reachTenths + steps * BackTrackSettings.REACH_STEP_TENTHS);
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

        drawRowBase(ctx, fade, mx, my, rowReach, "bimbimbambam.gui.backtrack.reach", "bimbimbambam.gui.backtrack.reach.desc");
        int reach = bt().reachTenths;
        drawStepper(ctx, fade, mx, my, reachMinus, "-", reach > BackTrackSettings.MIN_REACH_TENTHS);
        drawStepper(ctx, fade, mx, my, reachPlus, "+", reach < BackTrackSettings.MAX_REACH_TENTHS);
        float rt = (reach - BackTrackSettings.MIN_REACH_TENTHS)
                / (float) (BackTrackSettings.MAX_REACH_TENTHS - BackTrackSettings.MIN_REACH_TENTHS);
        drawValueBar(ctx, fade, reachBar, rt, Text.translatable("bimbimbambam.gui.backtrack.reach.value",
                String.format(java.util.Locale.ROOT, "%.1f", reach / 10.0)));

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

        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.BACKTRACK_TOGGLE);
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
        ctx.drawText(textRenderer, status, px + PAD, rowStatus.y() + 15, argb(color, fade), false);
    }
}
