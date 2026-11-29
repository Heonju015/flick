package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.BackTrackSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.SusChunkSettings;
import dev.bimbimbambam.client.module.SusChunkModule;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/** Settings of the Sus Chunk finder module. */
public final class SusChunkSettingsScreen extends BaseScreen {
    private static final int ROWS = 8;
    private static final int SWATCH = 12;
    private static final int SWATCH_GAP = 3;

    private float knobT, notifyT, renderT, hudT, rememberT;
    private Rect rowEnabled, rowWindow, rowNotify, rowRender, rowHud, rowRemember, rowColor, rowToggle, rowStatus;
    private Rect switchRect, notifySwitch, renderSwitch, hudSwitch, rememberSwitch, minusRect, barRect, plusRect, toggleKeyBox;
    private final Rect[] swatches = new Rect[BackTrackSettings.COLOR_PRESETS.length];

    public SusChunkSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.suschunk"), parent, root, store);
        knobT = sc().enabled ? 1f : 0f;
        notifyT = sc().notify ? 1f : 0f;
        renderT = sc().render ? 1f : 0f;
        hudT = sc().hud ? 1f : 0f;
        rememberT = sc().remember ? 1f : 0f;
    }

    private SusChunkSettings sc() {
        return root.suschunk;
    }

    @Override
    protected int contentHeight() {
        return ROWS * ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        int y = top;
        rowEnabled = rowAt(y); switchRect = controlAt(rowEnabled, 24, 12); y += ROW_H;
        rowWindow = rowAt(y);
        plusRect = controlAt(rowWindow, 16, 16);
        barRect = new Rect(plusRect.x() - 4 - 70, plusRect.y(), 70, 16);
        minusRect = new Rect(barRect.x() - 4 - 16, plusRect.y(), 16, 16);
        y += ROW_H;
        rowNotify = rowAt(y); notifySwitch = controlAt(rowNotify, 24, 12); y += ROW_H;
        rowRender = rowAt(y); renderSwitch = controlAt(rowRender, 24, 12); y += ROW_H;
        rowHud = rowAt(y); hudSwitch = controlAt(rowHud, 24, 12); y += ROW_H;
        rowRemember = rowAt(y); rememberSwitch = controlAt(rowRemember, 24, 12); y += ROW_H;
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
        return Text.translatable("bimbimbambam.gui.suschunk.subtitle");
    }

    @Override
    protected Text badge() {
        return Text.translatable("bimbimbambam.gui.suschunk.badge", SusChunkModule.foundCount());
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (rowEnabled.contains(mx, my)) sc().enabled = !sc().enabled;
        else if (minusRect.contains(mx, my)) step(-1);
        else if (plusRect.contains(mx, my)) step(1);
        else if (barRect.contains(mx, my)) {
            double t = (mx - barRect.x()) / (double) barRect.w();
            int span = SusChunkSettings.MAX_WINDOW - SusChunkSettings.MIN_WINDOW;
            sc().windowMs = SusChunkSettings.clampWindow(SusChunkSettings.MIN_WINDOW + (int) Math.round(t * span));
        } else if (rowNotify.contains(mx, my)) sc().notify = !sc().notify;
        else if (rowRender.contains(mx, my)) sc().render = !sc().render;
        else if (rowHud.contains(mx, my)) sc().hud = !sc().hud;
        else if (rowRemember.contains(mx, my)) sc().remember = !sc().remember;
        else if (toggleKeyBox.contains(mx, my)) listen(KeySlot.SUSCHUNK_TOGGLE);
        else {
            for (int i = 0; i < swatches.length; i++) {
                if (swatches[i].contains(mx, my)) {
                    sc().color = BackTrackSettings.COLOR_PRESETS[i];
                    return true;
                }
            }
            return false;
        }
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        if (!rowWindow.contains(mx, my)) return false;
        step(vertical > 0 ? 1 : -1);
        return true;
    }

    private void step(int d) {
        sc().windowMs = SusChunkSettings.clampWindow(sc().windowMs + d * SusChunkSettings.WINDOW_STEP);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, sc().enabled ? 1f : 0f, dtMs);
        notifyT = approach(notifyT, sc().notify ? 1f : 0f, dtMs);
        renderT = approach(renderT, sc().render ? 1f : 0f, dtMs);
        hudT = approach(hudT, sc().hud ? 1f : 0f, dtMs);
        rememberT = approach(rememberT, sc().remember ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.suschunk.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowWindow, "bimbimbambam.gui.suschunk.window", "bimbimbambam.gui.suschunk.window.desc");
        int w = sc().windowMs;
        drawStepper(ctx, fade, mx, my, minusRect, "-", w > SusChunkSettings.MIN_WINDOW);
        drawStepper(ctx, fade, mx, my, plusRect, "+", w < SusChunkSettings.MAX_WINDOW);
        float t = (w - SusChunkSettings.MIN_WINDOW) / (float) (SusChunkSettings.MAX_WINDOW - SusChunkSettings.MIN_WINDOW);
        drawValueBar(ctx, fade, barRect, t, Text.translatable("bimbimbambam.gui.suschunk.window.value", w));

        drawRowBase(ctx, fade, mx, my, rowNotify, "bimbimbambam.gui.suschunk.notify", "bimbimbambam.gui.suschunk.notify.desc");
        drawSwitch(ctx, fade, notifySwitch, notifyT);
        drawRowBase(ctx, fade, mx, my, rowRender, "bimbimbambam.gui.suschunk.render", "bimbimbambam.gui.suschunk.render.desc");
        drawSwitch(ctx, fade, renderSwitch, renderT);
        drawRowBase(ctx, fade, mx, my, rowHud, "bimbimbambam.gui.suschunk.hud", "bimbimbambam.gui.suschunk.hud.desc");
        drawSwitch(ctx, fade, hudSwitch, hudT);
        drawRowBase(ctx, fade, mx, my, rowRemember, "bimbimbambam.gui.suschunk.remember", "bimbimbambam.gui.suschunk.remember.desc");
        drawSwitch(ctx, fade, rememberSwitch, rememberT);

        drawRowBase(ctx, fade, mx, my, rowColor, "bimbimbambam.gui.suschunk.color", "bimbimbambam.gui.suschunk.color.desc");
        for (int i = 0; i < swatches.length; i++) {
            Rect s = swatches[i];
            boolean sel = sc().color == BackTrackSettings.COLOR_PRESETS[i];
            if (sel || s.contains(mx, my)) roundRect(ctx, s.x() - 1, s.y() - 1, s.w() + 2, s.h() + 2, argb(TEXT, (sel ? 1f : 0.4f) * fade));
            roundRect(ctx, s, argb(BackTrackSettings.COLOR_PRESETS[i], fade));
        }

        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.SUSCHUNK_TOGGLE);

        ctx.drawText(textRenderer, f(Text.translatable("bimbimbambam.gui.suschunk.status")), px + PAD, rowStatus.y() + 5, argb(TEXT, fade), false);
        Text status;
        int color;
        SusChunkModule.Found near = SusChunkModule.nearest();
        if (client == null || client.player == null) {
            status = Text.translatable("bimbimbambam.gui.lag.status.no_world");
            color = SUBTEXT;
        } else if (!sc().enabled) {
            status = Text.translatable("bimbimbambam.gui.backtrack.status.off");
            color = SUBTEXT;
        } else if (near == null) {
            status = Text.translatable("bimbimbambam.gui.suschunk.status.none");
            color = SUBTEXT;
        } else {
            BlockPos c = near.center();
            status = Text.translatable("bimbimbambam.gui.suschunk.status.nearest", c.getX(), c.getZ());
            color = ACCENT;
        }
        ctx.drawText(textRenderer, f(status), px + PAD, rowStatus.y() + 15, argb(color, fade), false);
    }
}
