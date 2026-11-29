package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.BackTrackSettings;
import dev.bimbimbambam.client.EspMode;
import dev.bimbimbambam.client.EspSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Settings of the ESP module. The 2D rows only apply in 2D mode and are dimmed otherwise. */
public final class EspSettingsScreen extends BaseScreen {
    private static final int SECTION_H = 16;
    private static final int SEG_W = 48;
    private static final int SWATCH = 12;
    private static final int SWATCH_GAP = 3;

    private final Rect[] modeSegs = new Rect[EspMode.values().length];
    private final Rect[] swatches = new Rect[BackTrackSettings.COLOR_PRESETS.length];
    private Rect rowEnabled, rowMode, rowColor, rowToggle, switchRect, toggleKeyBox;
    private final Rect[] optRows = new Rect[5];
    private final Rect[] optSwitches = new Rect[5];
    private final float[] optT = new float[5];
    private float knobT;
    private int sectionY;

    private static final String[][] OPT_KEYS = {
            {"bimbimbambam.gui.esp.box", "bimbimbambam.gui.esp.box.desc"},
            {"bimbimbambam.gui.esp.health", "bimbimbambam.gui.esp.health.desc"},
            {"bimbimbambam.gui.esp.name", "bimbimbambam.gui.esp.name.desc"},
            {"bimbimbambam.gui.esp.display_name", "bimbimbambam.gui.esp.display_name.desc"},
            {"bimbimbambam.gui.esp.name_bg", "bimbimbambam.gui.esp.name_bg.desc"},
    };

    public EspSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.esp"), parent, root, store);
        knobT = esp().enabled ? 1f : 0f;
        for (int i = 0; i < optT.length; i++) optT[i] = opt(i) ? 1f : 0f;
    }

    private EspSettings esp() {
        return root.esp;
    }

    private boolean opt(int i) {
        EspSettings s = esp();
        return switch (i) {
            case 0 -> s.boundingBox;
            case 1 -> s.healthBar;
            case 2 -> s.name;
            case 3 -> s.useDisplayName;
            default -> s.nameBackground;
        };
    }

    private void flip(int i) {
        EspSettings s = esp();
        switch (i) {
            case 0 -> s.boundingBox = !s.boundingBox;
            case 1 -> s.healthBar = !s.healthBar;
            case 2 -> s.name = !s.name;
            case 3 -> s.useDisplayName = !s.useDisplayName;
            default -> s.nameBackground = !s.nameBackground;
        }
    }

    @Override
    protected int contentHeight() {
        return 4 * ROW_H + SECTION_H + optRows.length * ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        int y = top;
        rowEnabled = rowAt(y);
        switchRect = controlAt(rowEnabled, 24, 12);
        y += ROW_H;

        rowMode = rowAt(y);
        Rect area = controlAt(rowMode, SEG_W * modeSegs.length, 16);
        for (int i = 0; i < modeSegs.length; i++) modeSegs[i] = new Rect(area.x() + i * SEG_W, area.y(), SEG_W, 16);
        y += ROW_H;

        rowColor = rowAt(y);
        int total = swatches.length * SWATCH + (swatches.length - 1) * SWATCH_GAP;
        Rect sw = controlAt(rowColor, total, SWATCH);
        for (int i = 0; i < swatches.length; i++) swatches[i] = new Rect(sw.x() + i * (SWATCH + SWATCH_GAP), sw.y(), SWATCH, SWATCH);
        y += ROW_H;

        rowToggle = rowAt(y);
        toggleKeyBox = controlAt(rowToggle, 90, 16);
        y += ROW_H;

        sectionY = y;
        y += SECTION_H;
        for (int i = 0; i < optRows.length; i++) {
            optRows[i] = rowAt(y);
            optSwitches[i] = controlAt(optRows[i], 24, 12);
            y += ROW_H;
        }
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.esp.subtitle");
    }

    @Override
    protected Text badge() {
        return Text.translatable(esp().mode.translationKey());
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (rowEnabled.contains(mx, my)) {
            esp().enabled = !esp().enabled;
            return true;
        }
        for (int i = 0; i < modeSegs.length; i++) {
            if (modeSegs[i].contains(mx, my)) {
                esp().mode = EspMode.values()[i];
                return true;
            }
        }
        for (int i = 0; i < swatches.length; i++) {
            if (swatches[i].contains(mx, my)) {
                esp().playerColor = BackTrackSettings.COLOR_PRESETS[i];
                return true;
            }
        }
        if (toggleKeyBox.contains(mx, my)) {
            listen(KeySlot.ESP_TOGGLE);
            return true;
        }
        for (int i = 0; i < optRows.length; i++) {
            if (optRows[i].contains(mx, my)) {
                flip(i);
                return true;
            }
        }
        return false;
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, esp().enabled ? 1f : 0f, dtMs);
        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.esp.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowMode, "bimbimbambam.gui.esp.mode", "bimbimbambam.gui.esp.mode.desc");
        roundRect(ctx, modeSegs[0].x() - 1, modeSegs[0].y() - 1, SEG_W * modeSegs.length + 2, 18, argb(SURFACE, 0.07f * fade));
        for (int i = 0; i < modeSegs.length; i++) {
            Rect r = modeSegs[i];
            boolean sel = esp().mode == EspMode.values()[i];
            if (sel) roundRect(ctx, r, argb(ACCENT, fade));
            else if (r.contains(mx, my)) roundRect(ctx, r, argb(SURFACE, 0.10f * fade));
            Text t = Text.translatable(EspMode.values()[i].translationKey());
            ctx.drawText(textRenderer, f(t), r.x() + (r.w() - width(textRenderer, t)) / 2, r.y() + 4,
                    sel ? argb(ON_ACCENT, fade) : argb(TEXT, 0.8f * fade), false);
        }

        drawRowBase(ctx, fade, mx, my, rowColor, "bimbimbambam.gui.esp.color", "bimbimbambam.gui.esp.color.desc");
        for (int i = 0; i < swatches.length; i++) {
            Rect s = swatches[i];
            boolean sel = esp().playerColor == BackTrackSettings.COLOR_PRESETS[i];
            if (sel || s.contains(mx, my)) {
                roundRect(ctx, s.x() - 1, s.y() - 1, s.w() + 2, s.h() + 2, argb(TEXT, (sel ? 1f : 0.4f) * fade));
            }
            roundRect(ctx, s, argb(BackTrackSettings.COLOR_PRESETS[i], fade));
        }

        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.ESP_TOGGLE);

        boolean twoD = esp().mode == EspMode.BOX_2D;
        float optFade = fade * (twoD ? 1f : 0.45f);
        drawSectionLabel(ctx, optFade, sectionY, Text.translatable("bimbimbambam.gui.esp.section.2d"));
        for (int i = 0; i < optRows.length; i++) {
            optT[i] = approach(optT[i], opt(i) ? 1f : 0f, dtMs);
            drawRowBase(ctx, optFade, mx, my, optRows[i], OPT_KEYS[i][0], OPT_KEYS[i][1]);
            drawSwitch(ctx, optFade, optSwitches[i], optT[i]);
        }
    }
}
