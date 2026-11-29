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

/** Settings of the View Model module: first-person item offset / scale and swing speed. */
public final class ViewModelSettingsScreen extends BaseScreen {
    private static final int ROWS = 9;

    private float knobT, positionT, swingT;
    private Rect rowEnabled, rowPosition, rowOffX, rowOffY, rowOffZ, rowScale, rowSwing, rowTicks, rowToggle;
    private Rect switchRect, positionSwitch, swingSwitch, toggleKeyBox;
    private Rect xMinus, xBar, xPlus, yMinus, yBar, yPlus, zMinus, zBar, zPlus;
    private Rect sMinus, sBar, sPlus, tMinus, tBar, tPlus;

    public ViewModelSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.viewmodel"), parent, root, store);
        knobT = vm().enabled ? 1f : 0f;
        positionT = vm().position ? 1f : 0f;
        swingT = vm().swing ? 1f : 0f;
    }

    private ViewModelSettings vm() {
        return root.viewmodel;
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
        Rect[] rx = stepperRow(y); rowOffX = rx[0]; xMinus = rx[1]; xBar = rx[2]; xPlus = rx[3]; y += ROW_H;
        Rect[] ry = stepperRow(y); rowOffY = ry[0]; yMinus = ry[1]; yBar = ry[2]; yPlus = ry[3]; y += ROW_H;
        Rect[] rz = stepperRow(y); rowOffZ = rz[0]; zMinus = rz[1]; zBar = rz[2]; zPlus = rz[3]; y += ROW_H;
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
        else if (rowPosition.contains(mx, my)) vm().position = !vm().position;
        else if (rowSwing.contains(mx, my)) vm().swing = !vm().swing;
        else if (xMinus.contains(mx, my)) setOffX(vm().offX - ViewModelSettings.OFFSET_STEP);
        else if (xPlus.contains(mx, my)) setOffX(vm().offX + ViewModelSettings.OFFSET_STEP);
        else if (xBar.contains(mx, my)) setOffX(offsetAt(xBar, mx));
        else if (yMinus.contains(mx, my)) setOffY(vm().offY - ViewModelSettings.OFFSET_STEP);
        else if (yPlus.contains(mx, my)) setOffY(vm().offY + ViewModelSettings.OFFSET_STEP);
        else if (yBar.contains(mx, my)) setOffY(offsetAt(yBar, mx));
        else if (zMinus.contains(mx, my)) setOffZ(vm().offZ - ViewModelSettings.OFFSET_STEP);
        else if (zPlus.contains(mx, my)) setOffZ(vm().offZ + ViewModelSettings.OFFSET_STEP);
        else if (zBar.contains(mx, my)) setOffZ(offsetAt(zBar, mx));
        else if (sMinus.contains(mx, my)) setScale(vm().scale - ViewModelSettings.SCALE_STEP);
        else if (sPlus.contains(mx, my)) setScale(vm().scale + ViewModelSettings.SCALE_STEP);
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
        if (rowOffX.contains(mx, my)) setOffX(vm().offX + d * ViewModelSettings.OFFSET_STEP);
        else if (rowOffY.contains(mx, my)) setOffY(vm().offY + d * ViewModelSettings.OFFSET_STEP);
        else if (rowOffZ.contains(mx, my)) setOffZ(vm().offZ + d * ViewModelSettings.OFFSET_STEP);
        else if (rowScale.contains(mx, my)) setScale(vm().scale + d * ViewModelSettings.SCALE_STEP);
        else if (rowTicks.contains(mx, my)) setTicks(vm().swingTicks + d);
        else return false;
        return true;
    }

    private static int offsetAt(Rect bar, double mx) {
        double t = (mx - bar.x()) / (double) bar.w();
        int span = ViewModelSettings.MAX_OFFSET - ViewModelSettings.MIN_OFFSET;
        return ViewModelSettings.MIN_OFFSET + (int) Math.round(t * span);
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

    private void setOffX(int v) { vm().offX = ViewModelSettings.clampOffset(v); }
    private void setOffY(int v) { vm().offY = ViewModelSettings.clampOffset(v); }
    private void setOffZ(int v) { vm().offZ = ViewModelSettings.clampOffset(v); }
    private void setScale(int v) { vm().scale = ViewModelSettings.clampScale(v); }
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

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, vm().enabled ? 1f : 0f, dtMs);
        positionT = approach(positionT, vm().position ? 1f : 0f, dtMs);
        swingT = approach(swingT, vm().swing ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.viewmodel.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowPosition, "bimbimbambam.gui.viewmodel.position", "bimbimbambam.gui.viewmodel.position.desc");
        drawSwitch(ctx, fade, positionSwitch, positionT);

        drawOffsetRow(ctx, fade, mx, my, rowOffX, xMinus, xBar, xPlus, "bimbimbambam.gui.viewmodel.offx", "bimbimbambam.gui.viewmodel.offx.desc", vm().offX);
        drawOffsetRow(ctx, fade, mx, my, rowOffY, yMinus, yBar, yPlus, "bimbimbambam.gui.viewmodel.offy", "bimbimbambam.gui.viewmodel.offy.desc", vm().offY);
        drawOffsetRow(ctx, fade, mx, my, rowOffZ, zMinus, zBar, zPlus, "bimbimbambam.gui.viewmodel.offz", "bimbimbambam.gui.viewmodel.offz.desc", vm().offZ);

        drawRowBase(ctx, fade, mx, my, rowScale, "bimbimbambam.gui.viewmodel.scale", "bimbimbambam.gui.viewmodel.scale.desc");
        int sc = vm().scale;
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
