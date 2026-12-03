package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Global settings pane (the menu key). */
public final class GeneralSettingsScreen extends BaseScreen {
    private static final int SECTION_H = 16;

    private Rect menuRow, menuKeyBox, fontRow, fontSwitch, soundRow, soundMinus, soundBar, soundPlus;
    private float fontKnobT;

    public GeneralSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.gui.section.general"), parent, root, store);
        this.fontKnobT = root.smoothFont ? 1f : 0f;
    }

    @Override
    protected int contentHeight() {
        return 2 * SECTION_H + 3 * ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        menuRow = rowAt(top + SECTION_H);
        menuKeyBox = controlAt(menuRow, 90, 16);
        fontRow = rowAt(top + 2 * SECTION_H + ROW_H);
        fontSwitch = controlAt(fontRow, 24, 12);
        soundRow = rowAt(top + 2 * SECTION_H + 2 * ROW_H);
        soundPlus = controlAt(soundRow, 16, 16);
        soundBar = new Rect(soundPlus.x() - 4 - 50, soundPlus.y(), 50, 16);
        soundMinus = new Rect(soundBar.x() - 4 - 16, soundPlus.y(), 16, 16);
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
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && fontRow.contains(mx, my)) {
            root.smoothFont = !root.smoothFont;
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

        drawSectionLabel(ctx, fade, fontRow.y() - SECTION_H, Text.translatable("bimbimbambam.gui.section.look"));
        fontKnobT = approach(fontKnobT, root.smoothFont ? 1f : 0f, dtMs);
        drawRowBase(ctx, fade, mx, my, fontRow, "bimbimbambam.gui.font", "bimbimbambam.gui.font.desc");
        drawSwitch(ctx, fade, fontSwitch, fontKnobT);

        drawRowBase(ctx, fade, mx, my, soundRow, "bimbimbambam.gui.ui_sound", "bimbimbambam.gui.ui_sound.desc");
        drawStepper(ctx, fade, mx, my, soundMinus, "-", root.uiVolume > 0);
        drawValueBar(ctx, fade, soundBar, root.uiVolume / 100f,
                root.uiVolume == 0 ? Text.translatable("bimbimbambam.gui.off") : Text.literal(root.uiVolume + "%"));
        drawStepper(ctx, fade, mx, my, soundPlus, "+", root.uiVolume < 100);
    }
}
