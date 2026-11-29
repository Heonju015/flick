package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.BackTrackSettings;
import dev.bimbimbambam.client.BaseFinderSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.module.BaseFinderModule;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** Settings of the Base Finder module. */
public final class BaseFinderSettingsScreen extends BaseScreen {
    private static final int ROWS = 7;
    private static final int SWATCH = 12;
    private static final int SWATCH_GAP = 3;

    private float knobT, notifyT, renderT;
    private Rect rowEnabled, rowThreshold, rowNotify, rowRender, rowColor, rowToggle, rowStatus;
    private Rect switchRect, notifySwitch, renderSwitch, minusRect, plusRect, barRect, toggleKeyBox;
    private final Rect[] swatches = new Rect[BackTrackSettings.COLOR_PRESETS.length];

    public BaseFinderSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.basefinder"), parent, root, store);
        knobT = bf().enabled ? 1f : 0f;
        notifyT = bf().notify ? 1f : 0f;
        renderT = bf().render ? 1f : 0f;
    }

    private BaseFinderSettings bf() {
        return root.basefinder;
    }

    @Override
    protected int contentHeight() {
        return ROWS * ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        int y = top;
        rowEnabled = rowAt(y); switchRect = controlAt(rowEnabled, 24, 12); y += ROW_H;
        rowThreshold = rowAt(y);
        plusRect = controlAt(rowThreshold, 16, 16);
        barRect = new Rect(plusRect.x() - 4 - 70, plusRect.y(), 70, 16);
        minusRect = new Rect(barRect.x() - 4 - 16, plusRect.y(), 16, 16);
        y += ROW_H;
        rowNotify = rowAt(y); notifySwitch = controlAt(rowNotify, 24, 12); y += ROW_H;
        rowRender = rowAt(y); renderSwitch = controlAt(rowRender, 24, 12); y += ROW_H;
        rowColor = rowAt(y);
        int total = swatches.length * SWATCH + (swatches.length - 1) * SWATCH_GAP;
        Rect area = controlAt(rowColor, total, SWATCH);
        for (int i = 0; i < swatches.length; i++) swatches[i] = new Rect(area.x() + i * (SWATCH + SWATCH_GAP), area.y(), SWATCH, SWATCH);
        y += ROW_H;
        rowToggle = rowAt(y); toggleKeyBox = controlAt(rowToggle, 90, 16); y += ROW_H;
        rowStatus = rowAt(y);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.basefinder.subtitle");
    }

    @Override
    protected Text badge() {
        return Text.translatable("bimbimbambam.gui.basefinder.badge", BaseFinderModule.foundCount());
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (rowEnabled.contains(mx, my)) bf().enabled = !bf().enabled;
        else if (minusRect.contains(mx, my)) step(-1);
        else if (plusRect.contains(mx, my)) step(1);
        else if (barRect.contains(mx, my)) {
            double t = (mx - barRect.x()) / (double) barRect.w();
            int span = BaseFinderSettings.MAX_THRESHOLD - BaseFinderSettings.MIN_THRESHOLD;
            bf().threshold = BaseFinderSettings.clampThreshold(BaseFinderSettings.MIN_THRESHOLD + (int) Math.round(t * span));
        } else if (rowNotify.contains(mx, my)) bf().notify = !bf().notify;
        else if (rowRender.contains(mx, my)) bf().render = !bf().render;
        else if (toggleKeyBox.contains(mx, my)) listen(KeySlot.BASEFINDER_TOGGLE);
        else {
            for (int i = 0; i < swatches.length; i++) {
                if (swatches[i].contains(mx, my)) {
                    bf().color = BackTrackSettings.COLOR_PRESETS[i];
                    return true;
                }
            }
            return false;
        }
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        if (!rowThreshold.contains(mx, my)) return false;
        step(vertical > 0 ? 1 : -1);
        return true;
    }

    private void step(int d) {
        bf().threshold = BaseFinderSettings.clampThreshold(bf().threshold + d);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, bf().enabled ? 1f : 0f, dtMs);
        notifyT = approach(notifyT, bf().notify ? 1f : 0f, dtMs);
        renderT = approach(renderT, bf().render ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.basefinder.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowThreshold, "bimbimbambam.gui.basefinder.threshold", "bimbimbambam.gui.basefinder.threshold.desc");
        int n = bf().threshold;
        drawStepper(ctx, fade, mx, my, minusRect, "-", n > BaseFinderSettings.MIN_THRESHOLD);
        drawStepper(ctx, fade, mx, my, plusRect, "+", n < BaseFinderSettings.MAX_THRESHOLD);
        float t = (n - BaseFinderSettings.MIN_THRESHOLD) / (float) (BaseFinderSettings.MAX_THRESHOLD - BaseFinderSettings.MIN_THRESHOLD);
        drawValueBar(ctx, fade, barRect, t, Text.translatable("bimbimbambam.gui.basefinder.threshold.value", n));

        drawRowBase(ctx, fade, mx, my, rowNotify, "bimbimbambam.gui.basefinder.notify", "bimbimbambam.gui.basefinder.notify.desc");
        drawSwitch(ctx, fade, notifySwitch, notifyT);
        drawRowBase(ctx, fade, mx, my, rowRender, "bimbimbambam.gui.basefinder.render", "bimbimbambam.gui.basefinder.render.desc");
        drawSwitch(ctx, fade, renderSwitch, renderT);

        drawRowBase(ctx, fade, mx, my, rowColor, "bimbimbambam.gui.basefinder.color", "bimbimbambam.gui.basefinder.color.desc");
        for (int i = 0; i < swatches.length; i++) {
            Rect s = swatches[i];
            boolean sel = bf().color == BackTrackSettings.COLOR_PRESETS[i];
            if (sel || s.contains(mx, my)) roundRect(ctx, s.x() - 1, s.y() - 1, s.w() + 2, s.h() + 2, argb(TEXT, (sel ? 1f : 0.4f) * fade));
            roundRect(ctx, s, argb(BackTrackSettings.COLOR_PRESETS[i], fade));
        }

        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.BASEFINDER_TOGGLE);

        ctx.drawText(textRenderer, f(Text.translatable("bimbimbambam.gui.basefinder.status")), px + PAD, rowStatus.y() + 5, argb(TEXT, fade), false);
        Text status;
        int color;
        BaseFinderModule.Found near = BaseFinderModule.nearest();
        if (client == null || client.player == null) {
            status = Text.translatable("bimbimbambam.gui.lag.status.no_world");
            color = SUBTEXT;
        } else if (!bf().enabled) {
            status = Text.translatable("bimbimbambam.gui.backtrack.status.off");
            color = SUBTEXT;
        } else if (near == null) {
            status = Text.translatable("bimbimbambam.gui.basefinder.status.none");
            color = SUBTEXT;
        } else {
            BlockPos c = near.center();
            status = Text.translatable("bimbimbambam.gui.basefinder.status.nearest", near.count(), c.getX(), c.getY(), c.getZ());
            color = ACCENT;
        }
        ctx.drawText(textRenderer, f(status), px + PAD, rowStatus.y() + 15, argb(color, fade), false);
    }
}
