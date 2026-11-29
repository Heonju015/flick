package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.LagSettings;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Blink-style FakeLag options (packet type, auto send, server position), opened from the FakeLag screen. */
public final class LagBlinkSettingsScreen extends BaseScreen {
    private static final int ROWS = 3;
    private static final int SEG_W = 62;

    private float posKnobT;
    private Rect rowType, rowAutoSend, rowServerPos;
    private Rect segAll, segMovement, autoMinus, autoPlus, autoBar, posSwitch;

    public LagBlinkSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.gui.lag.blink.title"), parent, root, store);
        this.posKnobT = lag().showServerPos ? 1f : 0f;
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
        rowType = rowAt(y);
        segMovement = controlAt(rowType, SEG_W, 16);
        segAll = new Rect(segMovement.x() - SEG_W, segMovement.y(), SEG_W, 16);
        y += ROW_H;

        rowAutoSend = rowAt(y);
        autoPlus = controlAt(rowAutoSend, 16, 16);
        autoBar = new Rect(autoPlus.x() - 4 - 70, autoPlus.y(), 70, 16);
        autoMinus = new Rect(autoBar.x() - 4 - 16, autoPlus.y(), 16, 16);
        y += ROW_H;

        rowServerPos = rowAt(y);
        posSwitch = controlAt(rowServerPos, 26, 12);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.lag.blink.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (segAll.contains(mx, my)) {
            lag().movementOnly = false;
        } else if (segMovement.contains(mx, my)) {
            lag().movementOnly = true;
        } else if (autoMinus.contains(mx, my)) {
            stepAutoSend(-1);
        } else if (autoPlus.contains(mx, my)) {
            stepAutoSend(1);
        } else if (autoBar.contains(mx, my)) {
            double t = (mx - autoBar.x()) / (double) autoBar.w();
            lag().autoSendThreshold = LagSettings.clampAutoSend((int) Math.round(t * LagSettings.MAX_AUTO_SEND));
        } else if (rowServerPos.contains(mx, my)) {
            lag().showServerPos = !lag().showServerPos;
        } else {
            return false;
        }
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        if (!rowAutoSend.contains(mx, my)) return false;
        stepAutoSend(vertical > 0 ? 1 : -1);
        return true;
    }

    private void stepAutoSend(int steps) {
        lag().autoSendThreshold = LagSettings.clampAutoSend(lag().autoSendThreshold + steps * LagSettings.AUTO_SEND_STEP);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        posKnobT = approach(posKnobT, lag().showServerPos ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowType, "bimbimbambam.gui.lag.type", "bimbimbambam.gui.lag.type.desc");
        roundRect(ctx, segAll.x() - 1, segAll.y() - 1, 2 * SEG_W + 2, 18, argb(SURFACE, 0.08f * fade));
        drawSegment(ctx, fade, mx, my, segAll, "bimbimbambam.gui.lag.type.all", !lag().movementOnly);
        drawSegment(ctx, fade, mx, my, segMovement, "bimbimbambam.gui.lag.type.movement", lag().movementOnly);

        drawRowBase(ctx, fade, mx, my, rowAutoSend, "bimbimbambam.gui.lag.auto_send", "bimbimbambam.gui.lag.auto_send.desc");
        int n = lag().autoSendThreshold;
        drawStepper(ctx, fade, mx, my, autoMinus, "-", n > 0);
        drawStepper(ctx, fade, mx, my, autoPlus, "+", n < LagSettings.MAX_AUTO_SEND);
        Text value = n == 0 ? Text.translatable("bimbimbambam.gui.off")
                : Text.translatable("bimbimbambam.gui.lag.auto_send.value", n);
        drawValueBar(ctx, fade, autoBar, n / (float) LagSettings.MAX_AUTO_SEND, value);

        drawRowBase(ctx, fade, mx, my, rowServerPos, "bimbimbambam.gui.lag.server_pos", "bimbimbambam.gui.lag.server_pos.desc");
        drawSwitch(ctx, fade, posSwitch, posKnobT);
    }

    private void drawSegment(DrawContext ctx, float fade, int mx, int my, Rect r, String key, boolean selected) {
        if (selected) {
            roundRect(ctx, r, argb(ACCENT, fade));
        } else if (r.contains(mx, my)) {
            roundRect(ctx, r, argb(SURFACE, 0.10f * fade));
        }
        Text t = Text.translatable(key);
        int color = selected ? argb(ON_ACCENT, fade) : argb(TEXT, 0.8f * fade);
        ctx.drawText(textRenderer, f(t), r.x() + (r.w() - width(textRenderer, t)) / 2, r.y() + 4, color, false);
    }
}
