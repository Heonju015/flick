package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.ReachSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Settings of the Reach module, opened by right-clicking its card. */
public final class ReachSettingsScreen extends BaseScreen {
    private static final int ROWS = 4;

    private float knobT;
    private Rect rowEnabled, rowDistance, rowToggle, rowNote, switchRect, distMinus, distPlus, distBar, toggleKeyBox;

    public ReachSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.reach"), parent, root, store);
        this.knobT = reach().enabled ? 1f : 0f;
    }

    private ReachSettings reach() {
        return root.reach;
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

        rowDistance = rowAt(y);
        distPlus = controlAt(rowDistance, 16, 16);
        distBar = new Rect(distPlus.x() - 4 - 70, distPlus.y(), 70, 16);
        distMinus = new Rect(distBar.x() - 4 - 16, distPlus.y(), 16, 16);
        y += ROW_H;

        rowToggle = rowAt(y);
        toggleKeyBox = controlAt(rowToggle, 90, 16);
        y += ROW_H;

        rowNote = rowAt(y);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.reach.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (rowEnabled.contains(mx, my)) {
            reach().enabled = !reach().enabled;
        } else if (distMinus.contains(mx, my)) {
            stepDistance(-1);
        } else if (distPlus.contains(mx, my)) {
            stepDistance(1);
        } else if (distBar.contains(mx, my)) {
            double t = (mx - distBar.x()) / (double) distBar.w();
            double span = ReachSettings.MAX_DISTANCE - ReachSettings.MIN_DISTANCE;
            reach().distance = ReachSettings.clampDistance(ReachSettings.MIN_DISTANCE + t * span);
        } else if (toggleKeyBox.contains(mx, my)) {
            listen(KeySlot.REACH_TOGGLE);
        } else {
            return false;
        }
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        if (rowDistance.contains(mx, my)) {
            stepDistance(vertical > 0 ? 1 : -1);
            return true;
        }
        return false;
    }

    private void stepDistance(int steps) {
        reach().distance = ReachSettings.clampDistance(reach().distance + steps * ReachSettings.DISTANCE_STEP);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, reach().enabled ? 1f : 0f, dtMs);
        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.reach.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowDistance, "bimbimbambam.gui.reach.distance", "bimbimbambam.gui.reach.distance.desc");
        double dist = reach().distance;
        drawStepper(ctx, fade, mx, my, distMinus, "-", dist > ReachSettings.MIN_DISTANCE);
        drawStepper(ctx, fade, mx, my, distPlus, "+", dist < ReachSettings.MAX_DISTANCE);
        float t = (float) ((dist - ReachSettings.MIN_DISTANCE) / (ReachSettings.MAX_DISTANCE - ReachSettings.MIN_DISTANCE));
        drawValueBar(ctx, fade, distBar, t, Text.translatable("bimbimbambam.gui.reach.distance.value", String.format("%.1f", dist)));

        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.REACH_TOGGLE);
        drawRowBase(ctx, fade, mx, my, rowNote, "bimbimbambam.gui.reach.note", "bimbimbambam.gui.reach.note.desc");
    }
}
