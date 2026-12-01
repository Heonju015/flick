package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ViewModelSettings;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Settings of the View Model module: per-hand first-person item offset / rotation / scale and swing speed. */
public final class ViewModelSettingsScreen extends BaseScreen {
    private static final int ROWS = 13;

    private float knobT, positionT, swingT;
    private boolean editLeft;
    private Rect rowEnabled, rowPosition, rowHand, rowOffX, rowOffY, rowOffZ, rowRotX, rowRotY, rowRotZ, rowScale, rowSwing,
            rowTicks, rowToggle;
    private Rect switchRect, positionSwitch, swingSwitch, toggleKeyBox, handRight, handLeft;
    private Rect xMinus, xBar, xPlus, yMinus, yBar, yPlus, zMinus, zBar, zPlus;
    private Rect sMinus, sBar, sPlus, tMinus, tBar, tPlus;
    private Rect rxMinus, rxBar, rxPlus, ryMinus, ryBar, ryPlus, rzMinus, rzBar, rzPlus;

    public ViewModelSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.viewmodel"), parent, root, store);
        knobT = vm().enabled ? 1f : 0f;
        positionT = vm().position ? 1f : 0f;
        swingT = vm().swing ? 1f : 0f;
    }

    private ViewModelSettings vm() {
        return root.viewmodel;
    }

    private ViewModelSettings.HandOffset hand() {
        return editLeft ? vm().left : vm().right;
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
        rowEnabled = rowAt(y); switchRect = controlAt(rowEnabled, 24, 12); y += ROW_H;
        rowPosition = rowAt(y); positionSwitch = controlAt(rowPosition, 24, 12); y += ROW_H;
        rowHand = rowAt(y);
        handRight = new Rect(px + PANEL_W - PAD - 2 * 44 - 4, rowHand.y() + (ROW_H - 16) / 2, 44, 16);
        handLeft = new Rect(px + PANEL_W - PAD - 44, rowHand.y() + (ROW_H - 16) / 2, 44, 16);
        y += ROW_H;
        Rect[] rx = stepperRow(y); rowOffX = rx[0]; xMinus = rx[1]; xBar = rx[2]; xPlus = rx[3]; y += ROW_H;
        Rect[] ry = stepperRow(y); rowOffY = ry[0]; yMinus = ry[1]; yBar = ry[2]; yPlus = ry[3]; y += ROW_H;
        Rect[] rz = stepperRow(y); rowOffZ = rz[0]; zMinus = rz[1]; zBar = rz[2]; zPlus = rz[3]; y += ROW_H;
        Rect[] ax = stepperRow(y); rowRotX = ax[0]; rxMinus = ax[1]; rxBar = ax[2]; rxPlus = ax[3]; y += ROW_H;
        Rect[] ay = stepperRow(y); rowRotY = ay[0]; ryMinus = ay[1]; ryBar = ay[2]; ryPlus = ay[3]; y += ROW_H;
        Rect[] az = stepperRow(y); rowRotZ = az[0]; rzMinus = az[1]; rzBar = az[2]; rzPlus = az[3]; y += ROW_H;
        Rect[] rs = stepperRow(y); rowScale = rs[0]; sMinus = rs[1]; sBar = rs[2]; sPlus = rs[3]; y += ROW_H;
        rowSwing = rowAt(y); swingSwitch = controlAt(rowSwing, 24, 12); y += ROW_H;
        Rect[] rt = stepperRow(y); rowTicks = rt[0]; tMinus = rt[1]; tBar = rt[2]; tPlus = rt[3]; y += ROW_H;
        rowToggle = rowAt(y); toggleKeyBox = controlAt(rowToggle, 90, 16);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.viewmodel.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (rowEnabled.contains(mx, my)) vm().enabled = !vm().enabled;
        else if (rowPosition.contains(mx, my) && !rowHand.contains(mx, my)) vm().position = !vm().position;
        else if (handRight.contains(mx, my)) editLeft = false;
        else if (handLeft.contains(mx, my)) editLeft = true;
        else if (rowSwing.contains(mx, my)) vm().swing = !vm().swing;
        else if (xMinus.contains(mx, my)) setOffX(hand().offX - ViewModelSettings.OFFSET_STEP);
        else if (xPlus.contains(mx, my)) setOffX(hand().offX + ViewModelSettings.OFFSET_STEP);
        else if (xBar.contains(mx, my)) setOffX(offsetAt(xBar, mx));
        else if (yMinus.contains(mx, my)) setOffY(hand().offY - ViewModelSettings.OFFSET_STEP);
        else if (yPlus.contains(mx, my)) setOffY(hand().offY + ViewModelSettings.OFFSET_STEP);
        else if (yBar.contains(mx, my)) setOffY(offsetAt(yBar, mx));
        else if (zMinus.contains(mx, my)) setOffZ(hand().offZ - ViewModelSettings.OFFSET_STEP);
        else if (zPlus.contains(mx, my)) setOffZ(hand().offZ + ViewModelSettings.OFFSET_STEP);
        else if (zBar.contains(mx, my)) setOffZ(offsetAt(zBar, mx));
        else if (rxMinus.contains(mx, my)) hand().rotX = ViewModelSettings.clampRotation(hand().rotX - ViewModelSettings.ROTATION_STEP);
        else if (rxPlus.contains(mx, my)) hand().rotX = ViewModelSettings.clampRotation(hand().rotX + ViewModelSettings.ROTATION_STEP);
        else if (rxBar.contains(mx, my)) hand().rotX = rotationAt(rxBar, mx);
        else if (ryMinus.contains(mx, my)) hand().rotY = ViewModelSettings.clampRotation(hand().rotY - ViewModelSettings.ROTATION_STEP);
        else if (ryPlus.contains(mx, my)) hand().rotY = ViewModelSettings.clampRotation(hand().rotY + ViewModelSettings.ROTATION_STEP);
        else if (ryBar.contains(mx, my)) hand().rotY = rotationAt(ryBar, mx);
        else if (rzMinus.contains(mx, my)) hand().rotZ = ViewModelSettings.clampRotation(hand().rotZ - ViewModelSettings.ROTATION_STEP);
        else if (rzPlus.contains(mx, my)) hand().rotZ = ViewModelSettings.clampRotation(hand().rotZ + ViewModelSettings.ROTATION_STEP);
        else if (rzBar.contains(mx, my)) hand().rotZ = rotationAt(rzBar, mx);
        else if (sMinus.contains(mx, my)) setScale(hand().scale - ViewModelSettings.SCALE_STEP);
        else if (sPlus.contains(mx, my)) setScale(hand().scale + ViewModelSettings.SCALE_STEP);
        else if (sBar.contains(mx, my)) setScale(scaleAt(sBar, mx));
        else if (tMinus.contains(mx, my)) setTicks(vm().swingTicks - 1);
        else if (tPlus.contains(mx, my)) setTicks(vm().swingTicks + 1);
        else if (tBar.contains(mx, my)) setTicks(ticksAt(tBar, mx));
        else if (toggleKeyBox.contains(mx, my)) listen(KeySlot.VIEWMODEL_TOGGLE);
        else return false;
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        int d = vertical > 0 ? 1 : -1;
        if (rowOffX.contains(mx, my)) setOffX(hand().offX + d * ViewModelSettings.OFFSET_STEP);
        else if (rowOffY.contains(mx, my)) setOffY(hand().offY + d * ViewModelSettings.OFFSET_STEP);
        else if (rowOffZ.contains(mx, my)) setOffZ(hand().offZ + d * ViewModelSettings.OFFSET_STEP);
        else if (rowRotX.contains(mx, my)) hand().rotX = ViewModelSettings.clampRotation(hand().rotX + d * ViewModelSettings.ROTATION_STEP);
        else if (rowRotY.contains(mx, my)) hand().rotY = ViewModelSettings.clampRotation(hand().rotY + d * ViewModelSettings.ROTATION_STEP);
        else if (rowRotZ.contains(mx, my)) hand().rotZ = ViewModelSettings.clampRotation(hand().rotZ + d * ViewModelSettings.ROTATION_STEP);
        else if (rowScale.contains(mx, my)) setScale(hand().scale + d * ViewModelSettings.SCALE_STEP);
        else if (rowTicks.contains(mx, my)) setTicks(vm().swingTicks + d);
        else return false;
        return true;
    }

    private static int offsetAt(Rect bar, double mx) {
        double t = (mx - bar.x()) / (double) bar.w();
        int span = ViewModelSettings.MAX_OFFSET - ViewModelSettings.MIN_OFFSET;
        return ViewModelSettings.MIN_OFFSET + (int) Math.round(t * span);
    }

    private static int rotationAt(Rect bar, double mx) {
        double t = (mx - bar.x()) / (double) bar.w();
        int span = ViewModelSettings.MAX_ROTATION - ViewModelSettings.MIN_ROTATION;
        return ViewModelSettings.clampRotation(ViewModelSettings.MIN_ROTATION + (int) Math.round(t * span));
    }

    private static int scaleAt(Rect bar, double mx) {
        double t = (mx - bar.x()) / (double) bar.w();
        int span = ViewModelSettings.MAX_SCALE - ViewModelSettings.MIN_SCALE;
        return ViewModelSettings.MIN_SCALE + (int) Math.round(t * span);
    }

    private static int ticksAt(Rect bar, double mx) {
        double t = (mx - bar.x()) / (double) bar.w();
        int span = ViewModelSettings.MAX_SWING - ViewModelSettings.MIN_SWING;
        return ViewModelSettings.MIN_SWING + (int) Math.round(t * span);
    }

    private void setOffX(int v) { hand().offX = ViewModelSettings.clampOffset(v); }
    private void setOffY(int v) { hand().offY = ViewModelSettings.clampOffset(v); }
    private void setOffZ(int v) { hand().offZ = ViewModelSettings.clampOffset(v); }
    private void setScale(int v) { hand().scale = ViewModelSettings.clampScale(v); }
    private void setTicks(int v) { vm().swingTicks = ViewModelSettings.clampSwing(v); }

    private static String offsetText(int v) {
        return String.format("%.2f", v / 100f);
    }

    private void drawOffsetRow(DrawContext ctx, float fade, int mx, int my, Rect row, Rect minus, Rect bar, Rect plus,
            String label, String desc, int value) {
        drawRowBase(ctx, fade, mx, my, row, label, desc);
        drawStepper(ctx, fade, mx, my, minus, "-", value > ViewModelSettings.MIN_OFFSET);
        drawStepper(ctx, fade, mx, my, plus, "+", value < ViewModelSettings.MAX_OFFSET);
        float t = (value - ViewModelSettings.MIN_OFFSET) / (float) (ViewModelSettings.MAX_OFFSET - ViewModelSettings.MIN_OFFSET);
        drawValueBar(ctx, fade, bar, t, Text.literal(offsetText(value)));
    }

    private void drawRotationRow(DrawContext ctx, float fade, int mx, int my, Rect row, Rect minus, Rect bar, Rect plus,
            String label, String desc, int value) {
        drawRowBase(ctx, fade, mx, my, row, label, desc);
        drawStepper(ctx, fade, mx, my, minus, "-", value > ViewModelSettings.MIN_ROTATION);
        drawStepper(ctx, fade, mx, my, plus, "+", value < ViewModelSettings.MAX_ROTATION);
        float t = (value - ViewModelSettings.MIN_ROTATION) / (float) (ViewModelSettings.MAX_ROTATION - ViewModelSettings.MIN_ROTATION);
        drawValueBar(ctx, fade, bar, t, Text.translatable("bimbimbambam.gui.viewmodel.rot.value", value));
    }

    private void drawHandTab(DrawContext ctx, float fade, int mx, int my, Rect r, String label, boolean selected) {
        boolean hover = r.contains(mx, my);
        roundRect(ctx, r, argb(selected ? ACCENT : SURFACE, (selected ? 0.5f : hover ? 0.12f : 0.06f) * fade));
        int color = selected ? TEXT : SUBTEXT;
        String s = Text.translatable(label).getString();
        ctx.drawText(textRenderer, f(s), r.x() + (r.w() - width(textRenderer, s)) / 2, r.y() + 4, argb(color, fade), false);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, vm().enabled ? 1f : 0f, dtMs);
        positionT = approach(positionT, vm().position ? 1f : 0f, dtMs);
        swingT = approach(swingT, vm().swing ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.viewmodel.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowPosition, "bimbimbambam.gui.viewmodel.position", "bimbimbambam.gui.viewmodel.position.desc");
        drawSwitch(ctx, fade, positionSwitch, positionT);

        drawRowBase(ctx, fade, mx, my, rowHand, "bimbimbambam.gui.viewmodel.hand", "bimbimbambam.gui.viewmodel.hand.desc");
        drawHandTab(ctx, fade, mx, my, handRight, "bimbimbambam.gui.viewmodel.hand.right", !editLeft);
        drawHandTab(ctx, fade, mx, my, handLeft, "bimbimbambam.gui.viewmodel.hand.left", editLeft);

        ViewModelSettings.HandOffset h = hand();
        drawOffsetRow(ctx, fade, mx, my, rowOffX, xMinus, xBar, xPlus, "bimbimbambam.gui.viewmodel.offx", "bimbimbambam.gui.viewmodel.offx.desc", h.offX);
        drawOffsetRow(ctx, fade, mx, my, rowOffY, yMinus, yBar, yPlus, "bimbimbambam.gui.viewmodel.offy", "bimbimbambam.gui.viewmodel.offy.desc", h.offY);
        drawOffsetRow(ctx, fade, mx, my, rowOffZ, zMinus, zBar, zPlus, "bimbimbambam.gui.viewmodel.offz", "bimbimbambam.gui.viewmodel.offz.desc", h.offZ);

        drawRotationRow(ctx, fade, mx, my, rowRotX, rxMinus, rxBar, rxPlus, "bimbimbambam.gui.viewmodel.rotx", "bimbimbambam.gui.viewmodel.rotx.desc", h.rotX);
        drawRotationRow(ctx, fade, mx, my, rowRotY, ryMinus, ryBar, ryPlus, "bimbimbambam.gui.viewmodel.roty", "bimbimbambam.gui.viewmodel.roty.desc", h.rotY);
        drawRotationRow(ctx, fade, mx, my, rowRotZ, rzMinus, rzBar, rzPlus, "bimbimbambam.gui.viewmodel.rotz", "bimbimbambam.gui.viewmodel.rotz.desc", h.rotZ);

        drawRowBase(ctx, fade, mx, my, rowScale, "bimbimbambam.gui.viewmodel.scale", "bimbimbambam.gui.viewmodel.scale.desc");
        int sc = h.scale;
        drawStepper(ctx, fade, mx, my, sMinus, "-", sc > ViewModelSettings.MIN_SCALE);
        drawStepper(ctx, fade, mx, my, sPlus, "+", sc < ViewModelSettings.MAX_SCALE);
        float st = (sc - ViewModelSettings.MIN_SCALE) / (float) (ViewModelSettings.MAX_SCALE - ViewModelSettings.MIN_SCALE);
        drawValueBar(ctx, fade, sBar, st, Text.translatable("bimbimbambam.gui.viewmodel.scale.value", String.format("%.2f", sc / 100f)));

        drawRowBase(ctx, fade, mx, my, rowSwing, "bimbimbambam.gui.viewmodel.swing", "bimbimbambam.gui.viewmodel.swing.desc");
        drawSwitch(ctx, fade, swingSwitch, swingT);

        drawRowBase(ctx, fade, mx, my, rowTicks, "bimbimbambam.gui.viewmodel.ticks", "bimbimbambam.gui.viewmodel.ticks.desc");
        int tk = vm().swingTicks;
        drawStepper(ctx, fade, mx, my, tMinus, "-", tk > ViewModelSettings.MIN_SWING);
        drawStepper(ctx, fade, mx, my, tPlus, "+", tk < ViewModelSettings.MAX_SWING);
        float tt = (tk - ViewModelSettings.MIN_SWING) / (float) (ViewModelSettings.MAX_SWING - ViewModelSettings.MIN_SWING);
        drawValueBar(ctx, fade, tBar, tt, Text.translatable("bimbimbambam.gui.viewmodel.ticks.value", tk));

        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.VIEWMODEL_TOGGLE);
    }
}
