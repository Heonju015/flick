package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.AutoMaceSettings;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * AutoMace's Stun Slam options, opened by right-clicking the Stun slam row of the AutoMace screen.
 * "Only stun slam" needs Stun slam on (turning it on switches Stun slam on) and makes the chance unused.
 */
public final class StunSlamSettingsScreen extends BaseScreen {
    private static final int ROWS = 4;
    private static final float DIM = 0.45f;

    private float enabledT, onlyT;
    private Rect rowEnabled, rowOnly, rowChance, rowNote;
    private Rect enabledSwitch, onlySwitch, chanceMinus, chancePlus, chanceBar;

    public StunSlamSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.gui.stunslam.title"), parent, root, store);
        this.enabledT = am().stunSlam ? 1f : 0f;
        this.onlyT = am().stunSlamOnly ? 1f : 0f;
    }

    private AutoMaceSettings am() {
        return root.automace;
    }

    private boolean onlyActive() {
        return am().stunSlam && am().stunSlamOnly;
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

        rowOnly = rowAt(y);
        onlySwitch = controlAt(rowOnly, 26, 12);
        y += ROW_H;

        rowChance = rowAt(y);
        chancePlus = controlAt(rowChance, 16, 16);
        chanceBar = new Rect(chancePlus.x() - 4 - 70, chancePlus.y(), 70, 16);
        chanceMinus = new Rect(chanceBar.x() - 4 - 16, chancePlus.y(), 16, 16);
        y += ROW_H;

        rowNote = rowAt(y);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.stunslam.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        AutoMaceSettings s = am();
        if (rowEnabled.contains(mx, my)) {
            s.stunSlam = !s.stunSlam;
        } else if (rowOnly.contains(mx, my)) {
            s.stunSlamOnly = !s.stunSlamOnly;
            if (s.stunSlamOnly) s.stunSlam = true; // "only stun slam" means nothing with stun slam off
        } else if (onlyActive() && rowChance.contains(mx, my)) {
            return true; // chance is unused in only mode; swallow the click
        } else if (chanceMinus.contains(mx, my)) {
            stepChance(-1);
        } else if (chancePlus.contains(mx, my)) {
            stepChance(1);
        } else if (chanceBar.contains(mx, my)) {
            double t = (mx - chanceBar.x()) / (double) chanceBar.w();
            s.stunSlamChance = Math.max(0, Math.min(100, (int) Math.round(t * 100)));
        } else {
            return false;
        }
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        if (onlyActive() || !rowChance.contains(mx, my)) return false;
        stepChance(vertical > 0 ? 1 : -1);
        return true;
    }

    private void stepChance(int steps) {
        am().stunSlamChance = Math.max(0, Math.min(100, am().stunSlamChance + steps * 5));
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        AutoMaceSettings s = am();
        enabledT = approach(enabledT, s.stunSlam ? 1f : 0f, dtMs);
        onlyT = approach(onlyT, s.stunSlamOnly ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.automace.stunslam", "bimbimbambam.gui.stunslam.enabled.desc");
        drawSwitch(ctx, fade, enabledSwitch, enabledT);

        float onlyFade = s.stunSlam ? fade : fade * DIM;
        drawRowBase(ctx, onlyFade, mx, my, rowOnly, "bimbimbambam.gui.stunslam.only", "bimbimbambam.gui.stunslam.only.desc");
        drawSwitch(ctx, onlyFade, onlySwitch, onlyT);

        boolean chanceUsed = !onlyActive();
        float chanceFade = chanceUsed ? fade : fade * DIM;
        drawRowBase(ctx, chanceFade, mx, my, rowChance, "bimbimbambam.gui.automace.chance", "bimbimbambam.gui.automace.chance.desc");
        int chance = s.stunSlamChance;
        drawStepper(ctx, chanceFade, mx, my, chanceMinus, "-", chanceUsed && chance > 0);
        drawStepper(ctx, chanceFade, mx, my, chancePlus, "+", chanceUsed && chance < 100);
        drawValueBar(ctx, chanceFade, chanceBar, chance / 100f, Text.translatable("bimbimbambam.gui.automace.chance.value", chance));

        drawRowBase(ctx, fade, mx, my, rowNote, "bimbimbambam.gui.stunslam.note", "bimbimbambam.gui.stunslam.note.desc");
    }
}
