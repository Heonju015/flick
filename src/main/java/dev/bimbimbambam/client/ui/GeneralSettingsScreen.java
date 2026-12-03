package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.UiTheme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Global settings pane (the menu key). */
public final class GeneralSettingsScreen extends BaseScreen {
    private static final int SECTION_H = 16;

    private Rect menuRow, menuKeyBox, fontRow, fontSwitch, soundRow, soundMinus, soundBar, soundPlus, themeRow, themeBox,
            sizeRow, sizeMinus, sizeBar, sizePlus;
    private float fontKnobT;

    public GeneralSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.gui.section.general"), parent, root, store);
        this.fontKnobT = root.smoothFont ? 1f : 0f;
    }

    @Override
    protected int contentHeight() {
        return 2 * SECTION_H + 5 * ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        menuRow = rowAt(top + SECTION_H);
        menuKeyBox = controlAt(menuRow, 90, 16);
        themeRow = rowAt(top + 2 * SECTION_H + ROW_H);
        themeBox = controlAt(themeRow, 96, 16);
        fontRow = rowAt(top + 2 * SECTION_H + 2 * ROW_H);
        fontSwitch = controlAt(fontRow, 24, 12);
        soundRow = rowAt(top + 2 * SECTION_H + 3 * ROW_H);
        soundPlus = controlAt(soundRow, 16, 16);
        soundBar = new Rect(soundPlus.x() - 4 - 50, soundPlus.y(), 50, 16);
        soundMinus = new Rect(soundBar.x() - 4 - 16, soundPlus.y(), 16, 16);
        sizeRow = rowAt(top + 2 * SECTION_H + 4 * ROW_H);
        sizePlus = controlAt(sizeRow, 16, 16);
        sizeBar = new Rect(sizePlus.x() - 4 - 50, sizePlus.y(), 50, 16);
        sizeMinus = new Rect(sizeBar.x() - 4 - 16, sizePlus.y(), 16, 16);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.main.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.main.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && menuKeyBox.contains(mx, my)) {
            listen(KeySlot.MENU);
            return true;
        }
        if ((button == GLFW.GLFW_MOUSE_BUTTON_LEFT || button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) && themeRow.contains(mx, my)) {
            boolean back = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || (themeBox.contains(mx, my) && mx < themeBox.x() + themeBox.w() * 0.4);
            UiTheme[] all = UiTheme.values();
            root.theme = all[Math.floorMod(root.theme.ordinal() + (back ? -1 : 1), all.length)];
            root.theme.apply(root);
            UiFx.page();
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && fontRow.contains(mx, my)) {
            root.smoothFont = !root.smoothFont;
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && (sizeMinus.contains(mx, my) || sizePlus.contains(mx, my))) {
            double d = sizePlus.contains(mx, my) ? 0.05 : -0.05;
            root.menuScale = Math.round(Math.max(0.6, Math.min(1.2, root.menuScale + d)) * 20.0) / 20.0;
            UiFx.page();
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && (soundMinus.contains(mx, my) || soundPlus.contains(mx, my))) {
            int d = soundPlus.contains(mx, my) ? 10 : -10;
            root.uiVolume = Math.max(0, Math.min(100, root.uiVolume + d));
            UiFx.toggle(true); // preview
            return true;
        }
        return false;
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        drawSectionLabel(ctx, fade, menuRow.y() - SECTION_H, Text.translatable("bimbimbambam.gui.section.keys"));
        drawKeyRow(ctx, fade, mx, my, menuRow, menuKeyBox, KeySlot.MENU);

        drawSectionLabel(ctx, fade, themeRow.y() - SECTION_H, Text.translatable("bimbimbambam.gui.section.look"));
        drawRowBase(ctx, fade, mx, my, themeRow, "bimbimbambam.gui.theme", "bimbimbambam.gui.theme.desc");
        drawThemePicker(ctx, fade, mx, my);
        fontKnobT = approach(fontKnobT, root.smoothFont ? 1f : 0f, dtMs);
        drawRowBase(ctx, fade, mx, my, fontRow, "bimbimbambam.gui.font", "bimbimbambam.gui.font.desc");
        drawSwitch(ctx, fade, fontSwitch, fontKnobT);

        drawRowBase(ctx, fade, mx, my, soundRow, "bimbimbambam.gui.ui_sound", "bimbimbambam.gui.ui_sound.desc");
        drawStepper(ctx, fade, mx, my, soundMinus, "-", root.uiVolume > 0);
        drawValueBar(ctx, fade, soundBar, root.uiVolume / 100f,
                root.uiVolume == 0 ? Text.translatable("bimbimbambam.gui.off") : Text.literal(root.uiVolume + "%"));
        drawStepper(ctx, fade, mx, my, soundPlus, "+", root.uiVolume < 100);

        drawRowBase(ctx, fade, mx, my, sizeRow, "bimbimbambam.gui.menu_scale", "bimbimbambam.gui.menu_scale.desc");
        drawStepper(ctx, fade, mx, my, sizeMinus, "-", root.menuScale > 0.6);
        drawValueBar(ctx, fade, sizeBar, (float) ((root.menuScale - 0.6) / 0.6), Text.literal(Math.round(root.menuScale * 100) + "%"));
        drawStepper(ctx, fade, mx, my, sizePlus, "+", root.menuScale < 1.2);
    }

    /** "‹ 블루베리 ›" with the theme's two accent dots. */
    private void drawThemePicker(DrawContext ctx, float fade, int mx, int my) {
        Rect b = themeBox;
        boolean hover = b.contains(mx, my);
        boolean leftHalf = hover && mx < b.x() + b.w() * 0.4;
        roundRect(ctx, b.x(), b.y(), b.w(), b.h(), b.h() / 2, argb(SURFACE, (hover ? 0.11f : 0.06f) * fade));
        String name = Text.translatable("bimbimbambam.gui.theme." + root.theme.name().toLowerCase(java.util.Locale.ROOT)).getString();
        int nw = width(textRenderer, name);
        int x = b.x() + (b.w() - nw - 14) / 2;
        roundRect(ctx, x, b.y() + 5, 6, 6, 3, argb(ACCENT, fade));
        roundRect(ctx, x + 4, b.y() + 5, 6, 6, 3, argb(ACCENT_2, fade));
        ctx.drawText(textRenderer, f(name), x + 14, b.y() + 4, argb(TEXT, fade), false);
        ctx.drawText(textRenderer, f("‹"), b.x() + 6, b.y() + 4, argb(leftHalf ? ACCENT_2 : SUBTEXT, fade), false);
        ctx.drawText(textRenderer, f("›"), b.x() + b.w() - 6 - width(textRenderer, "›"), b.y() + 4,
                argb(hover && !leftHalf ? ACCENT_2 : SUBTEXT, fade), false);
    }
}
