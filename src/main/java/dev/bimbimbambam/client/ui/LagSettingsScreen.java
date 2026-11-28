package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.LagSettings;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.module.LagModule;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Settings of the Lag module, opened by right-clicking its card. */
public final class LagSettingsScreen extends BaseScreen {
    private static final int ROWS = 5;

    private float knobT, freezeKnobT;
    private Rect rowEnabled, rowDelay, rowFreeze, rowToggle, rowStatus;
    private Rect switchRect, freezeSwitch, minusRect, plusRect, barRect, toggleKeyBox;

    public LagSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.lag"), parent, root, store);
        this.knobT = lag().enabled ? 1f : 0f;
        this.freezeKnobT = lag().freezePlayers ? 1f : 0f;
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

        rowDelay = rowAt(y);
        plusRect = controlAt(rowDelay, 16, 16);
        barRect = new Rect(plusRect.x() - 4 - 70, plusRect.y(), 70, 16);
        minusRect = new Rect(barRect.x() - 4 - 16, plusRect.y(), 16, 16);
        y += ROW_H;

        rowFreeze = rowAt(y);
        freezeSwitch = controlAt(rowFreeze, 26, 12);
        y += ROW_H;

        rowToggle = rowAt(y);
        toggleKeyBox = controlAt(rowToggle, 90, 16);
        y += ROW_H;

        rowStatus = rowAt(y);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.lag.subtitle");
    }

    @Override
    protected Text badge() {
        return Text.translatable("bimbimbambam.gui.lag.delay.value", lag().delayMs);
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;

        if (rowEnabled.contains(mx, my)) {
            // Disabling here is picked up by LagModule on the next tick, which releases the queue.
            lag().enabled = !lag().enabled;
        } else if (minusRect.contains(mx, my)) {
            stepDelay(-1);
        } else if (plusRect.contains(mx, my)) {
            stepDelay(1);
        } else if (barRect.contains(mx, my)) {
            double t = (mx - barRect.x()) / (double) barRect.w();
            int span = LagSettings.MAX_DELAY_MS - LagSettings.MIN_DELAY_MS;
            lag().delayMs = LagSettings.clampDelay(LagSettings.MIN_DELAY_MS + (int) Math.round(t * span));
        } else if (rowFreeze.contains(mx, my)) {
            lag().freezePlayers = !lag().freezePlayers;
        } else if (toggleKeyBox.contains(mx, my)) {
            listen(KeySlot.LAG_TOGGLE);
        } else {
            return false;
        }
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        if (!rowDelay.contains(mx, my)) return false;
        stepDelay(vertical > 0 ? 1 : -1);
        return true;
    }

    private void stepDelay(int steps) {
        lag().delayMs = LagSettings.clampDelay(lag().delayMs + steps * LagSettings.DELAY_STEP_MS);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, lag().enabled ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.lag.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawDelayRow(ctx, fade, mx, my);
        freezeKnobT = approach(freezeKnobT, lag().freezePlayers ? 1f : 0f, dtMs);
        drawRowBase(ctx, fade, mx, my, rowFreeze, "bimbimbambam.gui.lag.freeze", "bimbimbambam.gui.lag.freeze.desc");
        drawSwitch(ctx, fade, freezeSwitch, freezeKnobT);
        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.LAG_TOGGLE);
        drawStatusRow(ctx, fade);
    }

    private void drawDelayRow(DrawContext ctx, float fade, int mx, int my) {
        drawRowBase(ctx, fade, mx, my, rowDelay, "bimbimbambam.gui.lag.delay", "bimbimbambam.gui.lag.delay.desc");
        int delay = lag().delayMs;
        drawStepButton(ctx, fade, mx, my, minusRect, "-", delay > LagSettings.MIN_DELAY_MS);
        drawStepButton(ctx, fade, mx, my, plusRect, "+", delay < LagSettings.MAX_DELAY_MS);

        Rect b = barRect;
        roundRect(ctx, b, argb(SURFACE, 0.08f * fade));
        float t = (delay - LagSettings.MIN_DELAY_MS) / (float) (LagSettings.MAX_DELAY_MS - LagSettings.MIN_DELAY_MS);
        hGradient(ctx, b.x(), b.y(), Math.max(4, Math.round(t * b.w())), b.h(), ACCENT_2, ACCENT, 0.45f * fade);
        Text value = Text.translatable("bimbimbambam.gui.lag.delay.value", delay);
        ctx.drawText(textRenderer, value, b.x() + (b.w() - textRenderer.getWidth(value)) / 2, b.y() + 4,
                argb(TEXT, fade), true);
    }

    /** Live count of packets held right now. */
    private void drawStatusRow(DrawContext ctx, float fade) {
        ctx.drawText(textRenderer, Text.translatable("bimbimbambam.gui.lag.status"), px + PAD, rowStatus.y() + 5,
                argb(TEXT, fade), false);
        Text status;
        int color;
        if (client == null || client.player == null) {
            status = Text.translatable("bimbimbambam.gui.lag.status.no_world");
            color = SUBTEXT;
        } else if (!lag().enabled) {
            status = Text.translatable("bimbimbambam.gui.lag.status.off");
            color = SUBTEXT;
        } else {
            status = lag().freezePlayers
                    ? Text.translatable("bimbimbambam.gui.lag.status.queued_frozen", LagModule.queuedCount(), LagModule.frozenCount())
                    : Text.translatable("bimbimbambam.gui.lag.status.queued", LagModule.queuedCount());
            color = ACCENT;
        }
        ctx.drawText(textRenderer, status, px + PAD, rowStatus.y() + 15, argb(color, fade), false);
    }

    private void drawStepButton(DrawContext ctx, float fade, int mx, int my, Rect r, String label, boolean usable) {
        float bg = !usable ? 0.04f : r.contains(mx, my) ? 0.18f : 0.08f;
        roundRect(ctx, r, argb(SURFACE, bg * fade));
        int color = argb(usable ? TEXT : SUBTEXT, (usable ? 1f : 0.5f) * fade);
        ctx.drawText(textRenderer, label, r.x() + (r.w() - textRenderer.getWidth(label)) / 2 + 1, r.y() + 4, color, false);
    }
}
