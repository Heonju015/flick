package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.SpinSettings;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Settings of the Spin module, opened by right-clicking its card. */
public final class SpinSettingsScreen extends BaseScreen {
    private static final int ROWS = 3;

    private float knobT;
    private Rect rowEnabled, rowSpeed, rowToggle, switchRect, speedMinus, speedPlus, speedBar, toggleKeyBox;

    public SpinSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.spin"), parent, root, store);
        this.knobT = spin().enabled ? 1f : 0f;
    }

    private SpinSettings spin() {
        return root.spin;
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

        rowSpeed = rowAt(y);
        speedPlus = controlAt(rowSpeed, 16, 16);
        speedBar = new Rect(speedPlus.x() - 4 - 70, speedPlus.y(), 70, 16);
        speedMinus = new Rect(speedBar.x() - 4 - 16, speedPlus.y(), 16, 16);
        y += ROW_H;

        rowToggle = rowAt(y);
        toggleKeyBox = controlAt(rowToggle, 90, 16);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.spin.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (rowEnabled.contains(mx, my)) {
            spin().enabled = !spin().enabled;
        } else if (speedMinus.contains(mx, my)) {
            stepSpeed(-1);
        } else if (speedPlus.contains(mx, my)) {
            stepSpeed(1);
        } else if (speedBar.contains(mx, my)) {
            double t = (mx - speedBar.x()) / (double) speedBar.w();
            int span = SpinSettings.MAX_SPEED - SpinSettings.MIN_SPEED;
            spin().speed = SpinSettings.clampSpeed(SpinSettings.MIN_SPEED + (int) Math.round(t * span));
        } else if (toggleKeyBox.contains(mx, my)) {
            listen(KeySlot.SPIN_TOGGLE);
        } else {
            return false;
        }
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        if (rowSpeed.contains(mx, my)) {
            stepSpeed(vertical > 0 ? 1 : -1);
            return true;
        }
        return false;
    }

    private void stepSpeed(int steps) {
        spin().speed = SpinSettings.clampSpeed(spin().speed + steps * SpinSettings.SPEED_STEP);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, spin().enabled ? 1f : 0f, dtMs);
        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.spin.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowSpeed, "bimbimbambam.gui.spin.speed", "bimbimbambam.gui.spin.speed.desc");
        int speed = spin().speed;
        drawStepper(ctx, fade, mx, my, speedMinus, "-", speed > SpinSettings.MIN_SPEED);
        drawStepper(ctx, fade, mx, my, speedPlus, "+", speed < SpinSettings.MAX_SPEED);
        float t = (speed - SpinSettings.MIN_SPEED) / (float) (SpinSettings.MAX_SPEED - SpinSettings.MIN_SPEED);
        drawValueBar(ctx, fade, speedBar, t, Text.translatable("bimbimbambam.gui.spin.speed.value", speed));

        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.SPIN_TOGGLE);
    }
}
