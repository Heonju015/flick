package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.AutoMaceSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.MaceSelection;
import dev.bimbimbambam.client.MaceType;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Settings of the AutoMace module, opened by right-clicking its card. Right-click the Stun slam row
 * (or click its arrow) for {@link StunSlamSettingsScreen}.
 */
public final class AutoMaceSettingsScreen extends BaseScreen {
    private static final int ROWS = 16;
    private static final int SEG_W = 56;

    private float enabledT, aimT, silentT, smoothT, attackT, smashT, stunT, elytraT, reequipT;
    private Rect rowEnabled, rowAim, rowSilent, rowSmooth, rowSpeed, rowRange, rowAttack, rowDelay, rowSmash, rowSelection, rowType,
            rowStun, rowElytra, rowReequip, rowToggle, rowTypeKey;
    private Rect enabledSwitch, aimSwitch, silentSwitch, smoothSwitch, attackSwitch, smashSwitch, stunSwitch, elytraSwitch, reequipSwitch;
    private Rect speedMinus, speedPlus, speedBar, rangeMinus, rangePlus, rangeBar, delayMinus, delayPlus, delayBar;
    /** Arrow left of the Stun slam switch; opens the Stun slam screen. */
    private Rect stunMore;
    private Rect toggleKeyBox, typeKeyBox;
    private final Rect[] selectionSegs = new Rect[MaceSelection.values().length];
    private final Rect[] typeSegs = new Rect[MaceType.values().length];

    public AutoMaceSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.automace"), parent, root, store);
        AutoMaceSettings s = am();
        enabledT = s.enabled ? 1f : 0f;
        aimT = s.aim ? 1f : 0f;
        silentT = s.silentAim ? 1f : 0f;
        smoothT = s.smoothAim ? 1f : 0f;
        attackT = s.attack ? 1f : 0f;
        smashT = s.smashOnly ? 1f : 0f;
        stunT = s.stunSlam ? 1f : 0f;
        elytraT = s.autoUnequipElytra ? 1f : 0f;
        reequipT = s.reEquipElytra ? 1f : 0f;
    }

    private AutoMaceSettings am() {
        return root.automace;
    }

    @Override
    protected int contentHeight() {
        return ROWS * ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        int y = top;
        rowEnabled = rowAt(y);
        enabledSwitch = controlAt(rowEnabled, 26, 12);
        y += ROW_H;

        rowAim = rowAt(y);
        aimSwitch = controlAt(rowAim, 26, 12);
        y += ROW_H;

        rowSilent = rowAt(y);
        silentSwitch = controlAt(rowSilent, 26, 12);
        y += ROW_H;

        rowSmooth = rowAt(y);
        smoothSwitch = controlAt(rowSmooth, 26, 12);
        y += ROW_H;

        rowSpeed = rowAt(y);
        speedPlus = controlAt(rowSpeed, 16, 16);
        speedBar = new Rect(speedPlus.x() - 4 - 70, speedPlus.y(), 70, 16);
        speedMinus = new Rect(speedBar.x() - 4 - 16, speedPlus.y(), 16, 16);
        y += ROW_H;

        rowRange = rowAt(y);
        rangePlus = controlAt(rowRange, 16, 16);
        rangeBar = new Rect(rangePlus.x() - 4 - 70, rangePlus.y(), 70, 16);
        rangeMinus = new Rect(rangeBar.x() - 4 - 16, rangePlus.y(), 16, 16);
        y += ROW_H;

        rowAttack = rowAt(y);
        attackSwitch = controlAt(rowAttack, 26, 12);
        y += ROW_H;

        rowDelay = rowAt(y);
        delayPlus = controlAt(rowDelay, 16, 16);
        delayBar = new Rect(delayPlus.x() - 4 - 70, delayPlus.y(), 70, 16);
        delayMinus = new Rect(delayBar.x() - 4 - 16, delayPlus.y(), 16, 16);
        y += ROW_H;

        rowSmash = rowAt(y);
        smashSwitch = controlAt(rowSmash, 26, 12);
        y += ROW_H;

        rowSelection = rowAt(y);
        Rect selArea = controlAt(rowSelection, SEG_W * selectionSegs.length, 16);
        for (int i = 0; i < selectionSegs.length; i++) {
            selectionSegs[i] = new Rect(selArea.x() + i * SEG_W, selArea.y(), SEG_W, 16);
        }
        y += ROW_H;

        rowType = rowAt(y);
        Rect typeArea = controlAt(rowType, SEG_W * typeSegs.length, 16);
        for (int i = 0; i < typeSegs.length; i++) {
            typeSegs[i] = new Rect(typeArea.x() + i * SEG_W, typeArea.y(), SEG_W, 16);
        }
        y += ROW_H;

        rowStun = rowAt(y);
        stunSwitch = controlAt(rowStun, 26, 12);
        stunMore = new Rect(stunSwitch.x() - 20, rowStun.y() + (ROW_H - 16) / 2, 16, 16);
        y += ROW_H;

        rowElytra = rowAt(y);
        elytraSwitch = controlAt(rowElytra, 26, 12);
        y += ROW_H;

        rowReequip = rowAt(y);
        reequipSwitch = controlAt(rowReequip, 26, 12);
        y += ROW_H;

        rowToggle = rowAt(y);
        toggleKeyBox = controlAt(rowToggle, 90, 16);
        y += ROW_H;

        rowTypeKey = rowAt(y);
        typeKeyBox = controlAt(rowTypeKey, 90, 16);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.automace.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && rowStun.contains(mx, my)) {
            open(new StunSlamSettingsScreen(this, root, store));
            return true;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        AutoMaceSettings s = am();
        if (rowEnabled.contains(mx, my)) {
            s.enabled = !s.enabled;
        } else if (rowAim.contains(mx, my)) {
            s.aim = !s.aim;
        } else if (rowSilent.contains(mx, my)) {
            s.silentAim = !s.silentAim;
        } else if (rowSmooth.contains(mx, my)) {
            s.smoothAim = !s.smoothAim;
        } else if (speedMinus.contains(mx, my)) {
            stepSpeed(-1);
        } else if (speedPlus.contains(mx, my)) {
            stepSpeed(1);
        } else if (speedBar.contains(mx, my)) {
            double t = (mx - speedBar.x()) / (double) speedBar.w();
            int span = AutoMaceSettings.MAX_AIM_SPEED - AutoMaceSettings.MIN_AIM_SPEED;
            s.aimSpeed = AutoMaceSettings.clampAimSpeed(AutoMaceSettings.MIN_AIM_SPEED + (int) Math.round(t * span));
        } else if (rangeMinus.contains(mx, my)) {
            stepRange(-1);
        } else if (rangePlus.contains(mx, my)) {
            stepRange(1);
        } else if (rangeBar.contains(mx, my)) {
            double t = (mx - rangeBar.x()) / (double) rangeBar.w();
            double span = AutoMaceSettings.MAX_AIM_RANGE - AutoMaceSettings.MIN_AIM_RANGE;
            s.aimRange = AutoMaceSettings.clampAimRange(AutoMaceSettings.MIN_AIM_RANGE + t * span);
        } else if (rowAttack.contains(mx, my)) {
            s.attack = !s.attack;
        } else if (delayMinus.contains(mx, my)) {
            stepDelay(-1);
        } else if (delayPlus.contains(mx, my)) {
            stepDelay(1);
        } else if (delayBar.contains(mx, my)) {
            double t = (mx - delayBar.x()) / (double) delayBar.w();
            int span = AutoMaceSettings.MAX_EXTRA_DELAY - AutoMaceSettings.MIN_EXTRA_DELAY;
            s.extraDelayTicks = AutoMaceSettings.MIN_EXTRA_DELAY + (int) Math.round(t * span);
        } else if (rowSmash.contains(mx, my)) {
            s.smashOnly = !s.smashOnly;
        } else if (stunMore.contains(mx, my)) {
            open(new StunSlamSettingsScreen(this, root, store));
        } else if (rowStun.contains(mx, my)) {
            s.stunSlam = !s.stunSlam;
        } else if (rowElytra.contains(mx, my)) {
            s.autoUnequipElytra = !s.autoUnequipElytra;
        } else if (rowReequip.contains(mx, my)) {
            s.reEquipElytra = !s.reEquipElytra;
        } else if (toggleKeyBox.contains(mx, my)) {
            listen(KeySlot.AUTOMACE_TOGGLE);
        } else if (typeKeyBox.contains(mx, my)) {
            listen(KeySlot.AUTOMACE_TYPE);
        } else {
            for (int i = 0; i < selectionSegs.length; i++) {
                if (selectionSegs[i].contains(mx, my)) {
                    s.selection = MaceSelection.values()[i];
                    return true;
                }
            }
            for (int i = 0; i < typeSegs.length; i++) {
                if (typeSegs[i].contains(mx, my)) {
                    s.maceType = MaceType.values()[i];
                    return true;
                }
            }
            return false;
        }
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        int dir = vertical > 0 ? 1 : -1;
        if (rowSpeed.contains(mx, my)) stepSpeed(dir);
        else if (rowRange.contains(mx, my)) stepRange(dir);
        else if (rowDelay.contains(mx, my)) stepDelay(dir);
        else return false;
        return true;
    }

    private void stepSpeed(int steps) {
        am().aimSpeed = AutoMaceSettings.clampAimSpeed(am().aimSpeed + steps * AutoMaceSettings.AIM_SPEED_STEP);
    }

    private void stepRange(int steps) {
        am().aimRange = AutoMaceSettings.clampAimRange(am().aimRange + steps * AutoMaceSettings.AIM_RANGE_STEP);
    }

    private void stepDelay(int steps) {
        am().extraDelayTicks = Math.max(AutoMaceSettings.MIN_EXTRA_DELAY,
                Math.min(AutoMaceSettings.MAX_EXTRA_DELAY, am().extraDelayTicks + steps));
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        AutoMaceSettings s = am();
        enabledT = approach(enabledT, s.enabled ? 1f : 0f, dtMs);
        aimT = approach(aimT, s.aim ? 1f : 0f, dtMs);
        silentT = approach(silentT, s.silentAim ? 1f : 0f, dtMs);
        smoothT = approach(smoothT, s.smoothAim ? 1f : 0f, dtMs);
        attackT = approach(attackT, s.attack ? 1f : 0f, dtMs);
        smashT = approach(smashT, s.smashOnly ? 1f : 0f, dtMs);
        stunT = approach(stunT, s.stunSlam ? 1f : 0f, dtMs);
        elytraT = approach(elytraT, s.autoUnequipElytra ? 1f : 0f, dtMs);
        reequipT = approach(reequipT, s.reEquipElytra ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.automace.enabled.desc");
        drawSwitch(ctx, fade, enabledSwitch, enabledT);

        drawRowBase(ctx, fade, mx, my, rowAim, "bimbimbambam.gui.automace.aim", "bimbimbambam.gui.automace.aim.desc");
        drawSwitch(ctx, fade, aimSwitch, aimT);

        drawRowBase(ctx, fade, mx, my, rowSilent, "bimbimbambam.gui.automace.silent", "bimbimbambam.gui.automace.silent.desc");
        drawSwitch(ctx, fade, silentSwitch, silentT);

        drawRowBase(ctx, fade, mx, my, rowSmooth, "bimbimbambam.gui.automace.smooth", "bimbimbambam.gui.automace.smooth.desc");
        drawSwitch(ctx, fade, smoothSwitch, smoothT);

        drawSpeedRow(ctx, fade, mx, my);

        drawRangeRow(ctx, fade, mx, my);

        drawRowBase(ctx, fade, mx, my, rowAttack, "bimbimbambam.gui.automace.attack", "bimbimbambam.gui.automace.attack.desc");
        drawSwitch(ctx, fade, attackSwitch, attackT);

        drawDelayRow(ctx, fade, mx, my);

        drawRowBase(ctx, fade, mx, my, rowSmash, "bimbimbambam.gui.automace.smashonly", "bimbimbambam.gui.automace.smashonly.desc");
        drawSwitch(ctx, fade, smashSwitch, smashT);

        drawRowBase(ctx, fade, mx, my, rowSelection, "bimbimbambam.gui.automace.selection", "bimbimbambam.gui.automace.selection.desc");
        drawSegments(ctx, fade, mx, my, selectionSegs, s.selection.ordinal(), i -> MaceSelection.values()[i].translationKey());

        drawRowBase(ctx, fade, mx, my, rowType, "bimbimbambam.gui.automace.type", "bimbimbambam.gui.automace.type.desc");
        drawSegments(ctx, fade, mx, my, typeSegs, s.maceType.ordinal(), i -> MaceType.values()[i].translationKey());

        drawRowBase(ctx, fade, mx, my, rowStun, "bimbimbambam.gui.automace.stunslam", "bimbimbambam.gui.automace.stunslam.desc");
        drawSwitch(ctx, fade, stunSwitch, stunT);
        boolean moreHover = stunMore.contains(mx, my);
        if (moreHover) roundRect(ctx, stunMore, argb(SURFACE, 0.10f * fade));
        ctx.drawText(textRenderer, f("›"), stunMore.x() + (stunMore.w() - width(textRenderer, "›")) / 2, stunMore.y() + 4,
                argb(moreHover ? ACCENT : SUBTEXT, fade), false);

        drawRowBase(ctx, fade, mx, my, rowElytra, "bimbimbambam.gui.automace.elytra", "bimbimbambam.gui.automace.elytra.desc");
        drawSwitch(ctx, fade, elytraSwitch, elytraT);

        drawRowBase(ctx, fade, mx, my, rowReequip, "bimbimbambam.gui.automace.reequip", "bimbimbambam.gui.automace.reequip.desc");
        drawSwitch(ctx, fade, reequipSwitch, reequipT);

        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.AUTOMACE_TOGGLE);
        drawKeyRow(ctx, fade, mx, my, rowTypeKey, typeKeyBox, KeySlot.AUTOMACE_TYPE);
    }

    private void drawSpeedRow(DrawContext ctx, float fade, int mx, int my) {
        drawRowBase(ctx, fade, mx, my, rowSpeed, "bimbimbambam.gui.automace.speed", "bimbimbambam.gui.automace.speed.desc");
        int speed = am().aimSpeed;
        drawStepper(ctx, fade, mx, my, speedMinus, "-", speed > AutoMaceSettings.MIN_AIM_SPEED);
        drawStepper(ctx, fade, mx, my, speedPlus, "+", speed < AutoMaceSettings.MAX_AIM_SPEED);
        float t = (speed - AutoMaceSettings.MIN_AIM_SPEED)
                / (float) (AutoMaceSettings.MAX_AIM_SPEED - AutoMaceSettings.MIN_AIM_SPEED);
        drawValueBar(ctx, fade, speedBar, t, Text.translatable("bimbimbambam.gui.automace.speed.value", speed));
    }

    private void drawRangeRow(DrawContext ctx, float fade, int mx, int my) {
        drawRowBase(ctx, fade, mx, my, rowRange, "bimbimbambam.gui.automace.aimrange", "bimbimbambam.gui.automace.aimrange.desc");
        double range = am().aimRange;
        drawStepper(ctx, fade, mx, my, rangeMinus, "-", range > AutoMaceSettings.MIN_AIM_RANGE);
        drawStepper(ctx, fade, mx, my, rangePlus, "+", range < AutoMaceSettings.MAX_AIM_RANGE);
        float t = (float) ((range - AutoMaceSettings.MIN_AIM_RANGE)
                / (AutoMaceSettings.MAX_AIM_RANGE - AutoMaceSettings.MIN_AIM_RANGE));
        Text value = Text.translatable("bimbimbambam.gui.automace.aimrange.value", String.format("%.1f", range));
        drawValueBar(ctx, fade, rangeBar, t, value);
    }

    private void drawDelayRow(DrawContext ctx, float fade, int mx, int my) {
        drawRowBase(ctx, fade, mx, my, rowDelay, "bimbimbambam.gui.automace.delay", "bimbimbambam.gui.automace.delay.desc");
        int delay = am().extraDelayTicks;
        drawStepper(ctx, fade, mx, my, delayMinus, "-", delay > AutoMaceSettings.MIN_EXTRA_DELAY);
        drawStepper(ctx, fade, mx, my, delayPlus, "+", delay < AutoMaceSettings.MAX_EXTRA_DELAY);
        float t = (delay - AutoMaceSettings.MIN_EXTRA_DELAY)
                / (float) (AutoMaceSettings.MAX_EXTRA_DELAY - AutoMaceSettings.MIN_EXTRA_DELAY);
        drawValueBar(ctx, fade, delayBar, t, Text.translatable("bimbimbambam.gui.automace.delay.value", delay));
    }

    private interface KeyFn {
        String key(int index);
    }

    private void drawSegments(DrawContext ctx, float fade, int mx, int my, Rect[] segs, int selected, KeyFn label) {
        roundRect(ctx, segs[0].x() - 1, segs[0].y() - 1, SEG_W * segs.length + 2, 18, argb(SURFACE, 0.08f * fade));
        for (int i = 0; i < segs.length; i++) {
            Rect r = segs[i];
            boolean sel = i == selected;
            if (sel) {
                roundRect(ctx, r, argb(ACCENT, fade));
            } else if (r.contains(mx, my)) {
                roundRect(ctx, r, argb(SURFACE, 0.10f * fade));
            }
            Text text = Text.translatable(label.key(i));
            int color = sel ? argb(ON_ACCENT, fade) : argb(TEXT, 0.8f * fade);
            ctx.drawText(textRenderer, f(text), r.x() + (r.w() - width(textRenderer, text)) / 2, r.y() + 4, color, false);
        }
    }
}
