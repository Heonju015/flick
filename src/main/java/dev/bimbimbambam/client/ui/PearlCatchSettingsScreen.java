package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.PearlCatchMode;
import dev.bimbimbambam.client.PearlCatchSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.module.PearlCatchModule;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Settings of the Pearl Catch module, opened by right-clicking its row. */
public final class PearlCatchSettingsScreen extends BaseScreen {
    private static final int ROWS = 8;
    private static final int SEG_W = 56;
    private static final float DIM = 0.45f;

    private float knobT, tuneT;
    private Rect rowEnabled, rowKey, rowMode, rowAngle, rowTune, rowDistance, rowToggle, rowNote, tuneSwitch;
    private final Rect[] modeSegs = new Rect[PearlCatchMode.values().length];
    private Rect switchRect, keyBox, toggleKeyBox, aMinus, aBar, aPlus, dMinus, dBar, dPlus;

    public PearlCatchSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.pearlcatch"), parent, root, store);
        knobT = pc().enabled ? 1f : 0f;
        tuneT = pc().autoTune ? 1f : 0f;
    }

    private PearlCatchSettings pc() {
        return root.pearlcatch;
    }

    @Override
    protected int contentHeight() {
        return ROWS * ROW_H + 8;
    }

    private Rect[] stepperRow(int y) {
        Rect row = rowAt(y);
        Rect plus = controlAt(row, 16, 16);
        Rect bar = new Rect(plus.x() - 4 - 70, plus.y(), 70, 16);
        Rect minus = new Rect(bar.x() - 4 - 16, plus.y(), 16, 16);
        return new Rect[] {row, minus, bar, plus};
    }

    @Override
    protected void layoutContent(int top) {
        int y = top;
        rowEnabled = rowAt(y); switchRect = controlAt(rowEnabled, 26, 12); y += ROW_H;
        rowKey = rowAt(y); keyBox = controlAt(rowKey, 90, 16); y += ROW_H;
        rowMode = rowAt(y);
        Rect area = controlAt(rowMode, SEG_W * modeSegs.length, 16);
        for (int i = 0; i < modeSegs.length; i++) modeSegs[i] = new Rect(area.x() + i * SEG_W, area.y(), SEG_W, 16);
        y += ROW_H;
        Rect[] a = stepperRow(y); rowAngle = a[0]; aMinus = a[1]; aBar = a[2]; aPlus = a[3]; y += ROW_H;
        rowTune = rowAt(y); tuneSwitch = controlAt(rowTune, 26, 12); y += ROW_H;
        Rect[] d = stepperRow(y); rowDistance = d[0]; dMinus = d[1]; dBar = d[2]; dPlus = d[3]; y += ROW_H;
        rowToggle = rowAt(y); toggleKeyBox = controlAt(rowToggle, 90, 16); y += ROW_H;
        rowNote = rowAt(y);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.pearlcatch.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        PearlCatchSettings s = pc();
        if (rowEnabled.contains(mx, my)) s.enabled = !s.enabled;
        else if (rowTune.contains(mx, my)) s.autoTune = !s.autoTune;
        else if (keyBox.contains(mx, my)) listen(KeySlot.PEARLCATCH_CATCH);
        else if (aMinus.contains(mx, my)) s.angle = PearlCatchSettings.clampAngle(s.angle - PearlCatchSettings.ANGLE_STEP);
        else if (aPlus.contains(mx, my)) s.angle = PearlCatchSettings.clampAngle(s.angle + PearlCatchSettings.ANGLE_STEP);
        else if (aBar.contains(mx, my)) s.angle = PearlCatchSettings.clampAngle(valueAt(aBar, mx, PearlCatchSettings.MIN_ANGLE, PearlCatchSettings.MAX_ANGLE));
        else if (dMinus.contains(mx, my)) s.distance = PearlCatchSettings.clampDistance(s.distance - 1);
        else if (dPlus.contains(mx, my)) s.distance = PearlCatchSettings.clampDistance(s.distance + 1);
        else if (dBar.contains(mx, my)) s.distance = PearlCatchSettings.clampDistance(valueAt(dBar, mx, PearlCatchSettings.MIN_DISTANCE, PearlCatchSettings.MAX_DISTANCE));
        else if (toggleKeyBox.contains(mx, my)) listen(KeySlot.PEARLCATCH_TOGGLE);
        else {
            for (int i = 0; i < modeSegs.length; i++) {
                if (modeSegs[i].contains(mx, my)) {
                    s.mode = PearlCatchMode.values()[i];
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
        PearlCatchSettings s = pc();
        if (rowAngle.contains(mx, my)) s.angle = PearlCatchSettings.clampAngle(s.angle + d * PearlCatchSettings.ANGLE_STEP);
        else if (rowDistance.contains(mx, my)) s.distance = PearlCatchSettings.clampDistance(s.distance + d);
        else return false;
        return true;
    }

    private static int valueAt(Rect bar, double mx, int min, int max) {
        double t = (mx - bar.x()) / (double) bar.w();
        return min + (int) Math.round(t * (max - min));
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        PearlCatchSettings s = pc();
        knobT = approach(knobT, s.enabled ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.pearlcatch.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawKeyRow(ctx, fade, mx, my, rowKey, keyBox, KeySlot.PEARLCATCH_CATCH);

        drawRowBase(ctx, fade, mx, my, rowMode, "bimbimbambam.gui.pearlcatch.mode", "bimbimbambam.gui.pearlcatch.mode.desc");
        roundRect(ctx, modeSegs[0].x() - 1, modeSegs[0].y() - 1, SEG_W * modeSegs.length + 2, 18, argb(SURFACE, 0.08f * fade));
        for (int i = 0; i < modeSegs.length; i++) {
            Rect r = modeSegs[i];
            boolean sel = s.mode.ordinal() == i;
            if (sel) roundRect(ctx, r, argb(ACCENT, fade));
            else if (r.contains(mx, my)) roundRect(ctx, r, argb(SURFACE, 0.10f * fade));
            Text t = Text.translatable(PearlCatchMode.values()[i].translationKey());
            ctx.drawText(textRenderer, f(t), r.x() + (r.w() - width(textRenderer, t)) / 2, r.y() + 4,
                    sel ? argb(ON_ACCENT, fade) : argb(TEXT, 0.8f * fade), false);
        }

        drawRowBase(ctx, fade, mx, my, rowAngle, "bimbimbambam.gui.pearlcatch.angle", "bimbimbambam.gui.pearlcatch.angle.desc");
        drawStepper(ctx, fade, mx, my, aMinus, "-", s.angle > PearlCatchSettings.MIN_ANGLE);
        drawStepper(ctx, fade, mx, my, aPlus, "+", s.angle < PearlCatchSettings.MAX_ANGLE);
        drawValueBar(ctx, fade, aBar, (s.angle - PearlCatchSettings.MIN_ANGLE) / (float) (PearlCatchSettings.MAX_ANGLE - PearlCatchSettings.MIN_ANGLE),
                Text.translatable("bimbimbambam.gui.pearlcatch.angle.value", s.angle));

        tuneT = approach(tuneT, s.autoTune ? 1f : 0f, dtMs);
        float drop = s.dropFor(PearlCatchModule.serverKey(MinecraftClient.getInstance()), PearlCatchMode.INSTANT.windDrop);
        drawRowBase(ctx, fade, mx, my, rowTune, "bimbimbambam.gui.pearlcatch.autotune", "bimbimbambam.gui.pearlcatch.autotune.desc");
        String now = Text.translatable("bimbimbambam.gui.pearlcatch.autotune.value", String.format("%.0f", drop)).getString();
        ctx.drawText(textRenderer, f(now), tuneSwitch.x() - 8 - width(textRenderer, now), tuneSwitch.y() + 2, argb(SUBTEXT, fade), false);
        drawSwitch(ctx, fade, tuneSwitch, tuneT);

        float df = s.mode == PearlCatchMode.FAR ? fade : fade * DIM; // distance only steers Far
        drawRowBase(ctx, df, mx, my, rowDistance, "bimbimbambam.gui.pearlcatch.distance", "bimbimbambam.gui.pearlcatch.distance.desc");
        drawStepper(ctx, df, mx, my, dMinus, "-", s.distance > PearlCatchSettings.MIN_DISTANCE);
        drawStepper(ctx, df, mx, my, dPlus, "+", s.distance < PearlCatchSettings.MAX_DISTANCE);
        drawValueBar(ctx, df, dBar, (s.distance - PearlCatchSettings.MIN_DISTANCE) / (float) (PearlCatchSettings.MAX_DISTANCE - PearlCatchSettings.MIN_DISTANCE),
                Text.translatable("bimbimbambam.gui.pearlcatch.distance.value", s.distance));

        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.PEARLCATCH_TOGGLE);
        drawRowBase(ctx, fade, mx, my, rowNote, "bimbimbambam.gui.pearlcatch.note", "bimbimbambam.gui.pearlcatch.note.desc");
    }
}
