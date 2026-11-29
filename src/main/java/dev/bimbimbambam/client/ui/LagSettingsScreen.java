package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.FakeLagMode;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.LagSettings;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.module.LagModule;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Settings of the FakeLag module, opened by right-clicking its card. */
public final class LagSettingsScreen extends BaseScreen {
    private static final int ROWS = 11;
    private static final int SEG_W = 50;
    /** Fraction of the delay bar for finite values; the rest selects infinite. */
    private static final float INFINITE_SLICE = 0.9f;

    private float knobT, outgoingKnobT, freezeKnobT, attackKnobT, targetKnobT;
    private Rect rowEnabled, rowMode, rowOutgoing, rowDelay, rowOffset, rowAttack, rowFreeze, rowTarget, rowToggle, rowStatus;
    private Rect switchRect, outgoingSwitch, attackSwitch, freezeSwitch, minusRect, plusRect, barRect, toggleKeyBox;
    private Rect offMinus, offPlus, offBar, targetSwitch, blinkButton;
    private Rect rowRefresh, refMinus, refPlus, refBar;
    private final Rect[] modeSegs = new Rect[FakeLagMode.values().length];

    public LagSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.lag"), parent, root, store);
        this.knobT = lag().enabled ? 1f : 0f;
        this.outgoingKnobT = lag().delayOutgoing ? 1f : 0f;
        this.freezeKnobT = lag().freezePlayers ? 1f : 0f;
        this.attackKnobT = lag().flushOnAttack ? 1f : 0f;
        this.targetKnobT = lag().freezeTarget ? 1f : 0f;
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

        rowMode = rowAt(y);
        Rect modeArea = controlAt(rowMode, SEG_W * modeSegs.length, 16);
        for (int i = 0; i < modeSegs.length; i++) {
            modeSegs[i] = new Rect(modeArea.x() + i * SEG_W, modeArea.y(), SEG_W, 16);
        }
        y += ROW_H;

        rowDelay = rowAt(y);
        plusRect = controlAt(rowDelay, 16, 16);
        barRect = new Rect(plusRect.x() - 4 - 70, plusRect.y(), 70, 16);
        minusRect = new Rect(barRect.x() - 4 - 16, plusRect.y(), 16, 16);
        y += ROW_H;

        rowOffset = rowAt(y);
        offPlus = controlAt(rowOffset, 16, 16);
        offBar = new Rect(offPlus.x() - 4 - 70, offPlus.y(), 70, 16);
        offMinus = new Rect(offBar.x() - 4 - 16, offPlus.y(), 16, 16);
        y += ROW_H;

        rowOutgoing = rowAt(y);
        outgoingSwitch = controlAt(rowOutgoing, 26, 12);
        y += ROW_H;

        rowAttack = rowAt(y);
        attackSwitch = controlAt(rowAttack, 26, 12);
        y += ROW_H;

        rowFreeze = rowAt(y);
        freezeSwitch = controlAt(rowFreeze, 26, 12);
        y += ROW_H;

        rowTarget = rowAt(y);
        targetSwitch = controlAt(rowTarget, 26, 12);
        y += ROW_H;

        rowRefresh = rowAt(y);
        refPlus = controlAt(rowRefresh, 16, 16);
        refBar = new Rect(refPlus.x() - 4 - 70, refPlus.y(), 70, 16);
        refMinus = new Rect(refBar.x() - 4 - 16, refPlus.y(), 16, 16);
        y += ROW_H;

        rowToggle = rowAt(y);
        toggleKeyBox = controlAt(rowToggle, 90, 16);
        y += ROW_H;

        rowStatus = rowAt(y);
        blinkButton = controlAt(rowStatus, 56, 16);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.lag.subtitle");
    }

    @Override
    protected Text badge() {
        return lag().delayOutgoing ? Text.translatable(lag().mode.translationKey()) : null;
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;

        if (rowEnabled.contains(mx, my)) {
            lag().enabled = !lag().enabled;
        } else if (offMinus.contains(mx, my)) {
            stepOffset(-1);
        } else if (offPlus.contains(mx, my)) {
            stepOffset(1);
        } else if (offBar.contains(mx, my)) {
            double t = (mx - offBar.x()) / (double) offBar.w();
            int span = LagSettings.MAX_OFFSET_MS - LagSettings.MIN_OFFSET_MS;
            lag().transmissionOffsetMs = LagSettings.clampOffset(LagSettings.MIN_OFFSET_MS + (int) Math.round(t * span));
        } else if (rowOutgoing.contains(mx, my)) {
            lag().delayOutgoing = !lag().delayOutgoing;
        } else if (minusRect.contains(mx, my)) {
            stepDelay(-1);
        } else if (plusRect.contains(mx, my)) {
            stepDelay(1);
        } else if (barRect.contains(mx, my)) {
            // The last slice of the bar is the infinite step.
            double t = (mx - barRect.x()) / (double) barRect.w();
            lag().infiniteDelay = t >= INFINITE_SLICE;
            int span = LagSettings.MAX_DELAY_MS - LagSettings.MIN_DELAY_MS;
            if (!lag().infiniteDelay) {
                lag().delayMs = LagSettings.clampDelay(LagSettings.MIN_DELAY_MS + (int) Math.round(t / INFINITE_SLICE * span));
            }
        } else if (rowAttack.contains(mx, my)) {
            lag().flushOnAttack = !lag().flushOnAttack;
        } else if (rowFreeze.contains(mx, my)) {
            lag().freezePlayers = !lag().freezePlayers;
        } else if (rowTarget.contains(mx, my)) {
            lag().freezeTarget = !lag().freezeTarget;
        } else if (refMinus.contains(mx, my)) {
            stepRefresh(-1);
        } else if (refPlus.contains(mx, my)) {
            stepRefresh(1);
        } else if (refBar.contains(mx, my)) {
            double t = (mx - refBar.x()) / (double) refBar.w();
            int span = LagSettings.MAX_REFRESH_MS - LagSettings.MIN_REFRESH_MS;
            lag().freezeRefreshMs = LagSettings.clampRefresh(LagSettings.MIN_REFRESH_MS + (int) Math.round(t * span));
        } else if (toggleKeyBox.contains(mx, my)) {
            listen(KeySlot.LAG_TOGGLE);
        } else if (blinkButton.contains(mx, my)) {
            open(new LagBlinkSettingsScreen(this, root, store));
        } else {
            for (int i = 0; i < modeSegs.length; i++) {
                if (modeSegs[i].contains(mx, my)) {
                    lag().mode = FakeLagMode.values()[i];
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
        if (rowDelay.contains(mx, my)) stepDelay(dir);
        else if (rowOffset.contains(mx, my)) stepOffset(dir);
        else if (rowRefresh.contains(mx, my)) stepRefresh(dir);
        else return false;
        return true;
    }

    private void stepOffset(int steps) {
        lag().transmissionOffsetMs = LagSettings.clampOffset(lag().transmissionOffsetMs + steps * LagSettings.OFFSET_STEP_MS);
    }

    private void stepRefresh(int steps) {
        lag().freezeRefreshMs = LagSettings.clampRefresh(lag().freezeRefreshMs + steps * LagSettings.REFRESH_STEP_MS);
    }

    /** Steps past the max delay land on infinite; stepping down from infinite returns to the max. */
    private void stepDelay(int steps) {
        if (lag().infiniteDelay) {
            if (steps < 0) {
                lag().infiniteDelay = false;
                lag().delayMs = LagSettings.MAX_DELAY_MS;
            }
            return;
        }
        if (steps > 0 && lag().delayMs >= LagSettings.MAX_DELAY_MS) {
            lag().infiniteDelay = true;
            return;
        }
        lag().delayMs = LagSettings.clampDelay(lag().delayMs + steps * LagSettings.DELAY_STEP_MS);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, lag().enabled ? 1f : 0f, dtMs);
        outgoingKnobT = approach(outgoingKnobT, lag().delayOutgoing ? 1f : 0f, dtMs);
        freezeKnobT = approach(freezeKnobT, lag().freezePlayers ? 1f : 0f, dtMs);
        attackKnobT = approach(attackKnobT, lag().flushOnAttack ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.lag.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowMode, "bimbimbambam.gui.lag.mode", "bimbimbambam.gui.lag.mode.desc");
        roundRect(ctx, modeSegs[0].x() - 1, modeSegs[0].y() - 1, SEG_W * modeSegs.length + 2, 18, argb(SURFACE, 0.08f * fade));
        for (int i = 0; i < modeSegs.length; i++) drawModeSegment(ctx, fade, mx, my, modeSegs[i], FakeLagMode.values()[i]);

        drawDelayRow(ctx, fade, mx, my);
        drawOffsetRow(ctx, fade, mx, my);

        drawRowBase(ctx, fade, mx, my, rowOutgoing, "bimbimbambam.gui.lag.outgoing", "bimbimbambam.gui.lag.outgoing.desc");
        drawSwitch(ctx, fade, outgoingSwitch, outgoingKnobT);

        drawRowBase(ctx, fade, mx, my, rowAttack, "bimbimbambam.gui.lag.attack", "bimbimbambam.gui.lag.attack.desc");
        drawSwitch(ctx, fade, attackSwitch, attackKnobT);

        drawRowBase(ctx, fade, mx, my, rowFreeze, "bimbimbambam.gui.lag.freeze", "bimbimbambam.gui.lag.freeze.desc");
        drawSwitch(ctx, fade, freezeSwitch, freezeKnobT);

        targetKnobT = approach(targetKnobT, lag().freezeTarget ? 1f : 0f, dtMs);
        drawRowBase(ctx, fade, mx, my, rowTarget, "bimbimbambam.gui.lag.freeze_target", "bimbimbambam.gui.lag.freeze_target.desc");
        drawSwitch(ctx, fade, targetSwitch, targetKnobT);

        drawRefreshRow(ctx, fade, mx, my);

        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.LAG_TOGGLE);
        drawStatusRow(ctx, fade);
        drawBlinkButton(ctx, fade, mx, my);
    }

    private void drawBlinkButton(DrawContext ctx, float fade, int mx, int my) {
        boolean hover = blinkButton.contains(mx, my);
        roundRect(ctx, blinkButton, argb(hover ? ACCENT : SURFACE, (hover ? 1f : 0.08f) * fade));
        Text label = Text.translatable("bimbimbambam.gui.lag.blink.open");
        ctx.drawText(textRenderer, f(label), blinkButton.x() + (blinkButton.w() - width(textRenderer, label)) / 2,
                blinkButton.y() + 4, hover ? argb(ON_ACCENT, fade) : argb(TEXT, fade), false);
    }

    private void drawDelayRow(DrawContext ctx, float fade, int mx, int my) {
        drawRowBase(ctx, fade, mx, my, rowDelay, "bimbimbambam.gui.lag.delay", "bimbimbambam.gui.lag.delay.desc");
        int delay = lag().delayMs;
        boolean infinite = lag().infiniteDelay;
        drawStepper(ctx, fade, mx, my, minusRect, "-", infinite || delay > LagSettings.MIN_DELAY_MS);
        drawStepper(ctx, fade, mx, my, plusRect, "+", !infinite);
        float t = infinite ? 1f : INFINITE_SLICE * (delay - LagSettings.MIN_DELAY_MS)
                / (float) (LagSettings.MAX_DELAY_MS - LagSettings.MIN_DELAY_MS);
        Text value = infinite ? Text.translatable("bimbimbambam.gui.lag.delay.infinite")
                : Text.translatable("bimbimbambam.gui.lag.delay.value", delay);
        drawValueBar(ctx, fade, barRect, t, value);
    }

    private void drawRefreshRow(DrawContext ctx, float fade, int mx, int my) {
        drawRowBase(ctx, fade, mx, my, rowRefresh, "bimbimbambam.gui.lag.refresh", "bimbimbambam.gui.lag.refresh.desc");
        int ms = lag().freezeRefreshMs;
        drawStepper(ctx, fade, mx, my, refMinus, "-", ms > LagSettings.MIN_REFRESH_MS);
        drawStepper(ctx, fade, mx, my, refPlus, "+", ms < LagSettings.MAX_REFRESH_MS);
        float t = (ms - LagSettings.MIN_REFRESH_MS) / (float) (LagSettings.MAX_REFRESH_MS - LagSettings.MIN_REFRESH_MS);
        Text value = ms == 0 ? Text.translatable("bimbimbambam.gui.lag.refresh.hold")
                : Text.translatable("bimbimbambam.gui.lag.refresh.value", String.format("%.1f", ms / 1000f));
        drawValueBar(ctx, fade, refBar, t, value);
    }

    private void drawOffsetRow(DrawContext ctx, float fade, int mx, int my) {
        drawRowBase(ctx, fade, mx, my, rowOffset, "bimbimbambam.gui.lag.offset", "bimbimbambam.gui.lag.offset.desc");
        int offset = lag().transmissionOffsetMs;
        drawStepper(ctx, fade, mx, my, offMinus, "-", offset > LagSettings.MIN_OFFSET_MS);
        drawStepper(ctx, fade, mx, my, offPlus, "+", offset < LagSettings.MAX_OFFSET_MS);
        float t = (offset - LagSettings.MIN_OFFSET_MS) / (float) (LagSettings.MAX_OFFSET_MS - LagSettings.MIN_OFFSET_MS);
        drawValueBar(ctx, fade, offBar, t, Text.translatable("bimbimbambam.gui.lag.delay.value", offset));
    }

    private void drawModeSegment(DrawContext ctx, float fade, int mx, int my, Rect r, FakeLagMode mode) {
        boolean selected = lag().mode == mode;
        if (selected) {
            roundRect(ctx, r, argb(ACCENT, fade));
        } else if (r.contains(mx, my)) {
            roundRect(ctx, r, argb(SURFACE, 0.10f * fade));
        }
        Text label = Text.translatable(mode.translationKey());
        int color = selected ? argb(ON_ACCENT, fade) : argb(TEXT, 0.8f * fade);
        ctx.drawText(textRenderer, f(label), r.x() + (r.w() - width(textRenderer, label)) / 2, r.y() + 4, color, false);
    }

    /** Live queue / freeze counters. */
    private void drawStatusRow(DrawContext ctx, float fade) {
        ctx.drawText(textRenderer, f(Text.translatable("bimbimbambam.gui.lag.status")), px + PAD, rowStatus.y() + 5,
                argb(TEXT, fade), false);
        Text status;
        int color;
        if (client == null || client.player == null) {
            status = Text.translatable("bimbimbambam.gui.lag.status.no_world");
            color = SUBTEXT;
        } else if (!lag().enabled) {
            status = Text.translatable("bimbimbambam.gui.lag.status.off");
            color = SUBTEXT;
        } else if (lag().delayOutgoing && lag().mode != FakeLagMode.LATENCY && !LagModule.isHolding()
                && LagModule.queuedCount() == 0) {
            status = Text.translatable("bimbimbambam.gui.lag.status.standby");
            color = SUBTEXT;
        } else if (lag().freezePlayers) {
            status = Text.translatable("bimbimbambam.gui.lag.status.queued_frozen",
                    LagModule.queuedCount(), LagModule.frozenCount());
            color = ACCENT;
        } else {
            status = Text.translatable("bimbimbambam.gui.lag.status.queued", LagModule.queuedCount());
            color = ACCENT;
        }
        ctx.drawText(textRenderer, f(status), px + PAD, rowStatus.y() + 15, argb(color, fade), false);
    }
}
