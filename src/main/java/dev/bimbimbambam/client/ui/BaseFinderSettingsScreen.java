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
    private static final int ROWS = 13;
    private static final int SWATCH = 12;
    private static final int SWATCH_GAP = 3;

    private float knobT, notifyT, renderT, rememberT, entitiesT, spawnersT, hudT, logT;
    private Rect rowEnabled, rowThreshold, rowMinY, rowNotify, rowRender, rowColor, rowToggle, rowStatus;
    private Rect rowRemember, rowEntities, rowHud, rowLog, rememberSwitch, entitiesSwitch, hudSwitch, logSwitch;
    private Rect rowSpawners, spawnersSwitch;
    private Rect switchRect, notifySwitch, renderSwitch, minusRect, plusRect, barRect, toggleKeyBox, yMinus, yPlus, yBar;
    private final Rect[] swatches = new Rect[BackTrackSettings.COLOR_PRESETS.length];

    public BaseFinderSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.basefinder"), parent, root, store);
        knobT = bf().enabled ? 1f : 0f;
        notifyT = bf().notify ? 1f : 0f;
        renderT = bf().render ? 1f : 0f;
        rememberT = bf().remember ? 1f : 0f;
        entitiesT = bf().entities ? 1f : 0f;
        spawnersT = bf().spawners ? 1f : 0f;
        hudT = bf().hud ? 1f : 0f;
        logT = bf().log ? 1f : 0f;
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
        rowMinY = rowAt(y);
        yPlus = controlAt(rowMinY, 16, 16);
        yBar = new Rect(yPlus.x() - 4 - 70, yPlus.y(), 70, 16);
        yMinus = new Rect(yBar.x() - 4 - 16, yPlus.y(), 16, 16);
        y += ROW_H;
        rowNotify = rowAt(y); notifySwitch = controlAt(rowNotify, 24, 12); y += ROW_H;
        rowRender = rowAt(y); renderSwitch = controlAt(rowRender, 24, 12); y += ROW_H;
        rowRemember = rowAt(y); rememberSwitch = controlAt(rowRemember, 24, 12); y += ROW_H;
        rowEntities = rowAt(y); entitiesSwitch = controlAt(rowEntities, 24, 12); y += ROW_H;
        rowSpawners = rowAt(y); spawnersSwitch = controlAt(rowSpawners, 24, 12); y += ROW_H;
        rowHud = rowAt(y); hudSwitch = controlAt(rowHud, 24, 12); y += ROW_H;
        rowLog = rowAt(y); logSwitch = controlAt(rowLog, 24, 12); y += ROW_H;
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
        } else if (yMinus.contains(mx, my)) stepY(-1);
        else if (yPlus.contains(mx, my)) stepY(1);
        else if (yBar.contains(mx, my)) {
            double t = (mx - yBar.x()) / (double) yBar.w();
            int span = BaseFinderSettings.MIN_Y_HIGH - BaseFinderSettings.MIN_Y_LOW;
            bf().scanFromY = BaseFinderSettings.clampMinY(BaseFinderSettings.MIN_Y_LOW + (int) Math.round(t * span));
        } else if (rowNotify.contains(mx, my)) bf().notify = !bf().notify;
        else if (rowRender.contains(mx, my)) bf().render = !bf().render;
        else if (rowRemember.contains(mx, my)) bf().remember = !bf().remember;
        else if (rowEntities.contains(mx, my)) bf().entities = !bf().entities;
        else if (rowSpawners.contains(mx, my)) bf().spawners = !bf().spawners;
        else if (rowHud.contains(mx, my)) bf().hud = !bf().hud;
        else if (rowLog.contains(mx, my)) bf().log = !bf().log;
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
        int d = vertical > 0 ? 1 : -1;
        if (rowThreshold.contains(mx, my)) step(d);
        else if (rowMinY.contains(mx, my)) stepY(d);
        else return false;
        return true;
    }

    private void stepY(int d) {
        bf().scanFromY = BaseFinderSettings.clampMinY(bf().scanFromY + d * BaseFinderSettings.MIN_Y_STEP);
    }

    private void step(int d) {
        bf().threshold = BaseFinderSettings.clampThreshold(bf().threshold + d);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, bf().enabled ? 1f : 0f, dtMs);
        notifyT = approach(notifyT, bf().notify ? 1f : 0f, dtMs);
        renderT = approach(renderT, bf().render ? 1f : 0f, dtMs);
        rememberT = approach(rememberT, bf().remember ? 1f : 0f, dtMs);
        entitiesT = approach(entitiesT, bf().entities ? 1f : 0f, dtMs);
        spawnersT = approach(spawnersT, bf().spawners ? 1f : 0f, dtMs);
        hudT = approach(hudT, bf().hud ? 1f : 0f, dtMs);
        logT = approach(logT, bf().log ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.basefinder.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowThreshold, "bimbimbambam.gui.basefinder.threshold", "bimbimbambam.gui.basefinder.threshold.desc");
        int n = bf().threshold;
        drawStepper(ctx, fade, mx, my, minusRect, "-", n > BaseFinderSettings.MIN_THRESHOLD);
        drawStepper(ctx, fade, mx, my, plusRect, "+", n < BaseFinderSettings.MAX_THRESHOLD);
        float t = (n - BaseFinderSettings.MIN_THRESHOLD) / (float) (BaseFinderSettings.MAX_THRESHOLD - BaseFinderSettings.MIN_THRESHOLD);
        drawValueBar(ctx, fade, barRect, t, Text.translatable("bimbimbambam.gui.basefinder.threshold.value", n));

        drawRowBase(ctx, fade, mx, my, rowMinY, "bimbimbambam.gui.basefinder.miny", "bimbimbambam.gui.basefinder.miny.desc");
        int my0 = bf().scanFromY;
        drawStepper(ctx, fade, mx, my, yMinus, "-", my0 > BaseFinderSettings.MIN_Y_LOW);
        drawStepper(ctx, fade, mx, my, yPlus, "+", my0 < BaseFinderSettings.MIN_Y_HIGH);
        float ty = (my0 - BaseFinderSettings.MIN_Y_LOW) / (float) (BaseFinderSettings.MIN_Y_HIGH - BaseFinderSettings.MIN_Y_LOW);
        drawValueBar(ctx, fade, yBar, ty, Text.translatable("bimbimbambam.gui.basefinder.miny.value", my0));

        drawRowBase(ctx, fade, mx, my, rowNotify, "bimbimbambam.gui.basefinder.notify", "bimbimbambam.gui.basefinder.notify.desc");
        drawSwitch(ctx, fade, notifySwitch, notifyT);
        drawRowBase(ctx, fade, mx, my, rowRender, "bimbimbambam.gui.basefinder.render", "bimbimbambam.gui.basefinder.render.desc");
        drawSwitch(ctx, fade, renderSwitch, renderT);
        drawRowBase(ctx, fade, mx, my, rowRemember, "bimbimbambam.gui.basefinder.remember", "bimbimbambam.gui.basefinder.remember.desc");
        drawSwitch(ctx, fade, rememberSwitch, rememberT);
        drawRowBase(ctx, fade, mx, my, rowEntities, "bimbimbambam.gui.basefinder.entities", "bimbimbambam.gui.basefinder.entities.desc");
        drawSwitch(ctx, fade, entitiesSwitch, entitiesT);
        drawRowBase(ctx, fade, mx, my, rowSpawners, "bimbimbambam.gui.basefinder.spawners", "bimbimbambam.gui.basefinder.spawners.desc");
        drawSwitch(ctx, fade, spawnersSwitch, spawnersT);
        drawRowBase(ctx, fade, mx, my, rowHud, "bimbimbambam.gui.basefinder.hud", "bimbimbambam.gui.basefinder.hud.desc");
        drawSwitch(ctx, fade, hudSwitch, hudT);
        drawRowBase(ctx, fade, mx, my, rowLog, "bimbimbambam.gui.basefinder.log", "bimbimbambam.gui.basefinder.log.desc");
        drawSwitch(ctx, fade, logSwitch, logT);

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
