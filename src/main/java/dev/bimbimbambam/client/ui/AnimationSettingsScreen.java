package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.AnimationSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Settings of the Animations module: the first-person swing motion style. */
public final class AnimationSettingsScreen extends BaseScreen {
    private static final int ROWS = 4;

    private float knobT;
    private Rect rowEnabled, rowStyle, rowToggle, rowNote;
    private Rect switchRect, stylePrev, styleBar, styleNext, toggleKeyBox;

    public AnimationSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.animations"), parent, root, store);
        knobT = anim().enabled ? 1f : 0f;
    }

    private AnimationSettings anim() {
        return root.animations;
    }

    @Override
    protected int contentHeight() {
        return ROWS * ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        int y = top;
        rowEnabled = rowAt(y); switchRect = controlAt(rowEnabled, 24, 12); y += ROW_H;
        rowStyle = rowAt(y);
        styleNext = controlAt(rowStyle, 16, 16);
        styleBar = new Rect(styleNext.x() - 4 - 90, styleNext.y(), 90, 16);
        stylePrev = new Rect(styleBar.x() - 4 - 16, styleNext.y(), 16, 16);
        y += ROW_H;
        rowToggle = rowAt(y); toggleKeyBox = controlAt(rowToggle, 90, 16); y += ROW_H;
        rowNote = rowAt(y);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.animations.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (rowEnabled.contains(mx, my)) anim().enabled = !anim().enabled;
        else if (stylePrev.contains(mx, my)) anim().swing = anim().swing.previous();
        else if (styleNext.contains(mx, my) || styleBar.contains(mx, my)) anim().swing = anim().swing.next();
        else if (toggleKeyBox.contains(mx, my)) listen(KeySlot.ANIMATIONS_TOGGLE);
        else return false;
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        if (!rowStyle.contains(mx, my)) return false;
        anim().swing = vertical > 0 ? anim().swing.next() : anim().swing.previous();
        return true;
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, anim().enabled ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.animations.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowStyle, "bimbimbambam.gui.animations.swing", "bimbimbambam.gui.animations.swing.desc");
        drawStepper(ctx, fade, mx, my, stylePrev, "◀", true);
        drawStepper(ctx, fade, mx, my, styleNext, "▶", true);
        drawValueBar(ctx, fade, styleBar, 1f, Text.translatable(anim().swing.translationKey()));

        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.ANIMATIONS_TOGGLE);
        drawRowBase(ctx, fade, mx, my, rowNote, "bimbimbambam.gui.animations.note", "bimbimbambam.gui.animations.note.desc");
    }
}
