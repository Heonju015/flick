package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.PrinterSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Settings of the Printer module, opened by right-clicking its card. */
public final class PrinterSettingsScreen extends BaseScreen {
    private static final int ROWS = 11;
    private static final int BAR_W = 70;

    /** A "- [bar] +" control in a row. */
    private record Stepper(Rect minus, Rect bar, Rect plus) {}

    private float enabledT, rotateT, fluidsT, fetchT, shulkerT;
    private Rect rowEnabled, rowRange, rowPerTick, rowDelay, rowRotate, rowSpeed, rowFluids, rowFetch, rowShulker, rowSlot, rowToggle;
    private Rect enabledSwitch, rotateSwitch, fluidsSwitch, fetchSwitch, shulkerSwitch, toggleKeyBox;
    private Stepper range, perTick, delay, speed, slot;

    public PrinterSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.printer"), parent, root, store);
        PrinterSettings s = pr();
        enabledT = s.enabled ? 1f : 0f;
        rotateT = s.rotate ? 1f : 0f;
        fluidsT = s.fluids ? 1f : 0f;
        fetchT = s.fetchBuckets ? 1f : 0f;
        shulkerT = s.shulkerBuckets ? 1f : 0f;
    }

    private PrinterSettings pr() {
        return root.printer;
    }

    @Override
    protected int contentHeight() {
        return ROWS * ROW_H + 8;
    }

    private Stepper stepperIn(Rect row) {
        Rect plus = controlAt(row, 16, 16);
        Rect bar = new Rect(plus.x() - 4 - BAR_W, plus.y(), BAR_W, 16);
        Rect minus = new Rect(bar.x() - 4 - 16, plus.y(), 16, 16);
        return new Stepper(minus, bar, plus);
    }

    @Override
    protected void layoutContent(int top) {
        int y = top;
        rowEnabled = rowAt(y);
        enabledSwitch = controlAt(rowEnabled, 26, 12);
        y += ROW_H;
        rowRange = rowAt(y);
        range = stepperIn(rowRange);
        y += ROW_H;
        rowPerTick = rowAt(y);
        perTick = stepperIn(rowPerTick);
        y += ROW_H;
        rowDelay = rowAt(y);
        delay = stepperIn(rowDelay);
        y += ROW_H;
        rowRotate = rowAt(y);
        rotateSwitch = controlAt(rowRotate, 26, 12);
        y += ROW_H;
        rowSpeed = rowAt(y);
        speed = stepperIn(rowSpeed);
        y += ROW_H;
        rowFluids = rowAt(y);
        fluidsSwitch = controlAt(rowFluids, 26, 12);
        y += ROW_H;
        rowFetch = rowAt(y);
        fetchSwitch = controlAt(rowFetch, 26, 12);
        y += ROW_H;
        rowShulker = rowAt(y);
        shulkerSwitch = controlAt(rowShulker, 26, 12);
        y += ROW_H;
        rowSlot = rowAt(y);
        slot = stepperIn(rowSlot);
        y += ROW_H;
        rowToggle = rowAt(y);
        toggleKeyBox = controlAt(rowToggle, 90, 16);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.printer.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        PrinterSettings s = pr();
        if (rowEnabled.contains(mx, my)) {
            s.enabled = !s.enabled;
        } else if (stepClick(range, mx, my, this::stepRange, t -> s.range = PrinterSettings.clampRange(
                PrinterSettings.MIN_RANGE + t * (PrinterSettings.MAX_RANGE - PrinterSettings.MIN_RANGE)))) {
            return true;
        } else if (stepClick(perTick, mx, my, this::stepPerTick, t -> s.blocksPerTick = PrinterSettings.MIN_PER_TICK
                + (int) Math.round(t * (PrinterSettings.MAX_PER_TICK - PrinterSettings.MIN_PER_TICK)))) {
            return true;
        } else if (stepClick(delay, mx, my, this::stepDelay, t -> s.delayTicks = PrinterSettings.MIN_DELAY
                + (int) Math.round(t * (PrinterSettings.MAX_DELAY - PrinterSettings.MIN_DELAY)))) {
            return true;
        } else if (stepClick(speed, mx, my, this::stepSpeed, t -> s.aimSpeed = stepSnap(PrinterSettings.MIN_AIM_SPEED
                + t * (PrinterSettings.MAX_AIM_SPEED - PrinterSettings.MIN_AIM_SPEED)))) {
            return true;
        } else if (stepClick(slot, mx, my, this::stepSlot, t -> s.hotbarSlot = 1 + (int) Math.round(t * 8))) {
            return true;
        } else if (rowRotate.contains(mx, my)) {
            s.rotate = !s.rotate;
        } else if (rowFluids.contains(mx, my)) {
            s.fluids = !s.fluids;
        } else if (rowFetch.contains(mx, my)) {
            s.fetchBuckets = !s.fetchBuckets;
        } else if (rowShulker.contains(mx, my)) {
            s.shulkerBuckets = !s.shulkerBuckets;
        } else if (toggleKeyBox.contains(mx, my)) {
            listen(KeySlot.PRINTER_TOGGLE);
        } else {
            return false;
        }
        return true;
    }

    private interface Step {
        void step(int dir);
    }

    private interface BarSet {
        void set(double t);
    }

    private static boolean stepClick(Stepper st, double mx, double my, Step step, BarSet bar) {
        if (st.minus().contains(mx, my)) {
            step.step(-1);
        } else if (st.plus().contains(mx, my)) {
            step.step(1);
        } else if (st.bar().contains(mx, my)) {
            bar.set(Math.max(0, Math.min(1, (mx - st.bar().x()) / (double) st.bar().w())));
        } else {
            return false;
        }
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        int dir = vertical > 0 ? 1 : -1;
        if (rowRange.contains(mx, my)) stepRange(dir);
        else if (rowPerTick.contains(mx, my)) stepPerTick(dir);
        else if (rowDelay.contains(mx, my)) stepDelay(dir);
        else if (rowSpeed.contains(mx, my)) stepSpeed(dir);
        else if (rowSlot.contains(mx, my)) stepSlot(dir);
        else return false;
        return true;
    }

    private void stepRange(int dir) {
        pr().range = PrinterSettings.clampRange(pr().range + dir * PrinterSettings.RANGE_STEP);
    }

    private void stepPerTick(int dir) {
        pr().blocksPerTick = PrinterSettings.clamp(pr().blocksPerTick + dir, PrinterSettings.MIN_PER_TICK, PrinterSettings.MAX_PER_TICK);
    }

    private void stepDelay(int dir) {
        pr().delayTicks = PrinterSettings.clamp(pr().delayTicks + dir, PrinterSettings.MIN_DELAY, PrinterSettings.MAX_DELAY);
    }

    private void stepSpeed(int dir) {
        pr().aimSpeed = stepSnap(pr().aimSpeed + dir * PrinterSettings.AIM_SPEED_STEP);
    }

    private static int stepSnap(double v) {
        int snapped = (int) Math.round(v / PrinterSettings.AIM_SPEED_STEP) * PrinterSettings.AIM_SPEED_STEP;
        return PrinterSettings.clamp(snapped, PrinterSettings.MIN_AIM_SPEED, PrinterSettings.MAX_AIM_SPEED);
    }

    private void stepSlot(int dir) {
        pr().hotbarSlot = PrinterSettings.clamp(pr().hotbarSlot + dir, 1, 9);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        PrinterSettings s = pr();
        enabledT = approach(enabledT, s.enabled ? 1f : 0f, dtMs);
        rotateT = approach(rotateT, s.rotate ? 1f : 0f, dtMs);
        fluidsT = approach(fluidsT, s.fluids ? 1f : 0f, dtMs);
        fetchT = approach(fetchT, s.fetchBuckets ? 1f : 0f, dtMs);
        shulkerT = approach(shulkerT, s.shulkerBuckets ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.printer.enabled.desc");
        drawSwitch(ctx, fade, enabledSwitch, enabledT);

        drawStepperRow(ctx, fade, mx, my, rowRange, range, "bimbimbambam.gui.printer.range", s.range,
                PrinterSettings.MIN_RANGE, PrinterSettings.MAX_RANGE,
                Text.translatable("bimbimbambam.gui.printer.range.value", String.format("%.1f", s.range)));
        drawStepperRow(ctx, fade, mx, my, rowPerTick, perTick, "bimbimbambam.gui.printer.pertick", s.blocksPerTick,
                PrinterSettings.MIN_PER_TICK, PrinterSettings.MAX_PER_TICK, Text.literal(Integer.toString(s.blocksPerTick)));
        drawStepperRow(ctx, fade, mx, my, rowDelay, delay, "bimbimbambam.gui.printer.delay", s.delayTicks,
                PrinterSettings.MIN_DELAY, PrinterSettings.MAX_DELAY,
                Text.translatable("bimbimbambam.gui.printer.delay.value", s.delayTicks));

        drawRowBase(ctx, fade, mx, my, rowRotate, "bimbimbambam.gui.printer.rotate", "bimbimbambam.gui.printer.rotate.desc");
        drawSwitch(ctx, fade, rotateSwitch, rotateT);
        drawStepperRow(ctx, fade, mx, my, rowSpeed, speed, "bimbimbambam.gui.printer.speed", s.aimSpeed,
                PrinterSettings.MIN_AIM_SPEED, PrinterSettings.MAX_AIM_SPEED,
                Text.translatable("bimbimbambam.gui.printer.speed.value", s.aimSpeed));
        drawRowBase(ctx, fade, mx, my, rowFluids, "bimbimbambam.gui.printer.fluids", "bimbimbambam.gui.printer.fluids.desc");
        drawSwitch(ctx, fade, fluidsSwitch, fluidsT);
        drawRowBase(ctx, fade, mx, my, rowFetch, "bimbimbambam.gui.printer.fetch", "bimbimbambam.gui.printer.fetch.desc");
        drawSwitch(ctx, fade, fetchSwitch, fetchT);
        drawRowBase(ctx, fade, mx, my, rowShulker, "bimbimbambam.gui.printer.shulker", "bimbimbambam.gui.printer.shulker.desc");
        drawSwitch(ctx, fade, shulkerSwitch, shulkerT);

        drawStepperRow(ctx, fade, mx, my, rowSlot, slot, "bimbimbambam.gui.printer.slot", s.hotbarSlot, 1, 9,
                Text.literal(Integer.toString(s.hotbarSlot)));

        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.PRINTER_TOGGLE);
    }

    private void drawStepperRow(DrawContext ctx, float fade, int mx, int my, Rect row, Stepper st, String key,
                                double value, double min, double max, Text label) {
        drawRowBase(ctx, fade, mx, my, row, key, key + ".desc");
        drawStepper(ctx, fade, mx, my, st.minus(), "-", value > min);
        drawStepper(ctx, fade, mx, my, st.plus(), "+", value < max);
        drawValueBar(ctx, fade, st.bar(), (float) ((value - min) / (max - min)), label);
    }
}
