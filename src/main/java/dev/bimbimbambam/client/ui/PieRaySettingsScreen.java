package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.PieRaySettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Settings of the PieRay module. */
public final class PieRaySettingsScreen extends BaseScreen {
    private static final int ROWS = 7;

    private float knobT, boxesT, hudT, belowT;
    private Rect rowEnabled, rowRadius, rowBoxes, rowHud, rowBelow, rowToggle, rowNote;
    private Rect switchRect, boxesSwitch, hudSwitch, belowSwitch, minusRect, plusRect, barRect, toggleKeyBox;

    public PieRaySettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.pieray"), parent, root, store);
        knobT = pr().enabled ? 1f : 0f;
        boxesT = pr().boxes ? 1f : 0f;
        hudT = pr().hud ? 1f : 0f;
        belowT = pr().belowY0Only ? 1f : 0f;
    }

    private PieRaySettings pr() {
        return root.pieray;
    }

    @Override
    protected int contentHeight() {
        return ROWS * ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        int y = top;
        rowEnabled = rowAt(y); switchRect = controlAt(rowEnabled, 24, 12); y += ROW_H;
        rowRadius = rowAt(y);
        plusRect = controlAt(rowRadius, 16, 16);
        barRect = new Rect(plusRect.x() - 4 - 70, plusRect.y(), 70, 16);
        minusRect = new Rect(barRect.x() - 4 - 16, plusRect.y(), 16, 16);
        y += ROW_H;
        rowBoxes = rowAt(y); boxesSwitch = controlAt(rowBoxes, 24, 12); y += ROW_H;
        rowHud = rowAt(y); hudSwitch = controlAt(rowHud, 24, 12); y += ROW_H;
        rowBelow = rowAt(y); belowSwitch = controlAt(rowBelow, 24, 12); y += ROW_H;
        rowToggle = rowAt(y); toggleKeyBox = controlAt(rowToggle, 90, 16); y += ROW_H;
        rowNote = rowAt(y);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.pieray.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (rowEnabled.contains(mx, my)) pr().enabled = !pr().enabled;
        else if (minusRect.contains(mx, my)) step(-1);
        else if (plusRect.contains(mx, my)) step(1);
        else if (barRect.contains(mx, my)) {
            double t = (mx - barRect.x()) / (double) barRect.w();
            int span = PieRaySettings.MAX_RADIUS - PieRaySettings.MIN_RADIUS;
            pr().radius = PieRaySettings.clampRadius(PieRaySettings.MIN_RADIUS + (int) Math.round(t * span));
        } else if (rowBoxes.contains(mx, my)) pr().boxes = !pr().boxes;
        else if (rowHud.contains(mx, my)) pr().hud = !pr().hud;
        else if (rowBelow.contains(mx, my)) pr().belowY0Only = !pr().belowY0Only;
        else if (toggleKeyBox.contains(mx, my)) listen(KeySlot.PIERAY_TOGGLE);
        else return false;
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        if (!rowRadius.contains(mx, my)) return false;
        step(vertical > 0 ? 1 : -1);
        return true;
    }

    private void step(int d) {
        pr().radius = PieRaySettings.clampRadius(pr().radius + d * PieRaySettings.RADIUS_STEP);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, pr().enabled ? 1f : 0f, dtMs);
        boxesT = approach(boxesT, pr().boxes ? 1f : 0f, dtMs);
        hudT = approach(hudT, pr().hud ? 1f : 0f, dtMs);
        belowT = approach(belowT, pr().belowY0Only ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.pieray.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowRadius, "bimbimbambam.gui.pieray.radius", "bimbimbambam.gui.pieray.radius.desc");
        int r = pr().radius;
        drawStepper(ctx, fade, mx, my, minusRect, "-", r > PieRaySettings.MIN_RADIUS);
        drawStepper(ctx, fade, mx, my, plusRect, "+", r < PieRaySettings.MAX_RADIUS);
        float t = (r - PieRaySettings.MIN_RADIUS) / (float) (PieRaySettings.MAX_RADIUS - PieRaySettings.MIN_RADIUS);
        drawValueBar(ctx, fade, barRect, t, Text.translatable("bimbimbambam.gui.pieray.radius.value", r));

        drawRowBase(ctx, fade, mx, my, rowBoxes, "bimbimbambam.gui.pieray.boxes", "bimbimbambam.gui.pieray.boxes.desc");
        drawSwitch(ctx, fade, boxesSwitch, boxesT);
        drawRowBase(ctx, fade, mx, my, rowHud, "bimbimbambam.gui.pieray.hud", "bimbimbambam.gui.pieray.hud.desc");
        drawSwitch(ctx, fade, hudSwitch, hudT);
        drawRowBase(ctx, fade, mx, my, rowBelow, "bimbimbambam.gui.pieray.below", "bimbimbambam.gui.pieray.below.desc");
        drawSwitch(ctx, fade, belowSwitch, belowT);
        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.PIERAY_TOGGLE);
        drawRowBase(ctx, fade, mx, my, rowNote, "bimbimbambam.gui.pieray.note", "bimbimbambam.gui.pieray.note.desc");
    }
}
