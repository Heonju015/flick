package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.UiTheme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Theme page: preset swatches (each drawn in its own colours; click to apply), and "make your own":
 * two hue sliders and a light/dark switch that build the CUSTOM theme live.
 */
public final class ThemeScreen extends BaseScreen {
    private static final int SECTION_H = 18;
    private static final int SWATCH_H = 42;
    private static final int SWATCH_GAP = 6;
    private static final int COLS = 3;
    private static final UiTheme[] PRESETS = {UiTheme.BLUEBERRY, UiTheme.MILKTEA, UiTheme.MINTCHOCO,
            UiTheme.PEACH, UiTheme.LAVENDER, UiTheme.CLOUD};

    private final Rect[] swatches = new Rect[PRESETS.length];
    private Rect hue1Row, hue1Bar, hue2Row, hue2Bar, lightRow, lightSwitch;
    private float lightT;
    private int dragging; // 0 none, 1 hue 1, 2 hue 2

    public ThemeScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.gui.theme"), parent, root, store);
        lightT = root.customLight ? 1f : 0f;
    }

    @Override
    protected int contentHeight() {
        int rows = (PRESETS.length + COLS - 1) / COLS;
        return SECTION_H + rows * (SWATCH_H + SWATCH_GAP) + 6 + SECTION_H + 3 * ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        int innerW = PANEL_W - 2 * PAD;
        int sw = (innerW - (COLS - 1) * SWATCH_GAP) / COLS;
        int y = top + SECTION_H;
        for (int i = 0; i < PRESETS.length; i++) {
            swatches[i] = new Rect(px + PAD + (i % COLS) * (sw + SWATCH_GAP), y + (i / COLS) * (SWATCH_H + SWATCH_GAP), sw, SWATCH_H);
        }
        int rows = (PRESETS.length + COLS - 1) / COLS;
        int cy = y + rows * (SWATCH_H + SWATCH_GAP) + 6 + SECTION_H;
        hue1Row = rowAt(cy);
        hue1Bar = controlAt(hue1Row, 130, 14);
        hue2Row = rowAt(cy + ROW_H);
        hue2Bar = controlAt(hue2Row, 130, 14);
        lightRow = rowAt(cy + 2 * ROW_H);
        lightSwitch = controlAt(lightRow, 26, 12);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.theme.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    private void apply(UiTheme theme) {
        root.theme = theme;
        theme.apply(root);
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        for (int i = 0; i < PRESETS.length; i++) {
            if (swatches[i].contains(mx, my)) {
                apply(PRESETS[i]);
                UiFx.page();
                return true;
            }
        }
        if (hue1Row.contains(mx, my)) {
            dragging = 1;
            setHue(mx);
            return true;
        }
        if (hue2Row.contains(mx, my)) {
            dragging = 2;
            setHue(mx);
            return true;
        }
        if (lightRow.contains(mx, my)) {
            root.customLight = !root.customLight;
            apply(UiTheme.CUSTOM);
            UiFx.page();
            return true;
        }
        return false;
    }

    private void setHue(double mx) {
        Rect bar = dragging == 1 ? hue1Bar : hue2Bar;
        double t = Math.max(0, Math.min(1, (mx - bar.x()) / (double) bar.w()));
        double hue = Math.round(t * 359);
        if (dragging == 1) root.customHue1 = hue;
        else root.customHue2 = hue;
        apply(UiTheme.CUSTOM);
    }

    private void updateDrag(int mx) {
        if (dragging == 0) return;
        long window = MinecraftClient.getInstance().getWindow().getHandle();
        if (GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
            dragging = 0;
            store.save(root);
            return;
        }
        if (mx >= 0) setHue(mx);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        updateDrag(mx);
        drawSectionLabel(ctx, fade, swatches[0].y() - SECTION_H, Text.translatable("bimbimbambam.gui.theme.presets"));
        for (int i = 0; i < PRESETS.length; i++) drawSwatch(ctx, fade, mx, my, swatches[i], PRESETS[i]);

        drawSectionLabel(ctx, fade, hue1Row.y() - SECTION_H, Text.translatable("bimbimbambam.gui.theme.custom"));
        drawRowBase(ctx, fade, mx, my, hue1Row, "bimbimbambam.gui.theme.hue1", "bimbimbambam.gui.theme.hue1.desc");
        drawHueBar(ctx, fade, hue1Bar, root.customHue1, dragging == 1);
        drawRowBase(ctx, fade, mx, my, hue2Row, "bimbimbambam.gui.theme.hue2", "bimbimbambam.gui.theme.hue2.desc");
        drawHueBar(ctx, fade, hue2Bar, root.customHue2, dragging == 2);
        lightT = approach(lightT, root.customLight ? 1f : 0f, dtMs);
        drawRowBase(ctx, fade, mx, my, lightRow, "bimbimbambam.gui.theme.light", "bimbimbambam.gui.theme.light.desc");
        drawSwitch(ctx, fade, lightSwitch, lightT);
    }

    /** A mini window in the preset's own colours: panel, sidebar strip, two accent dots, its name. */
    private void drawSwatch(DrawContext ctx, float fade, int mx, int my, Rect r, UiTheme theme) {
        UiTheme.Palette p = theme.palette(root);
        boolean sel = root.theme == theme, hover = r.contains(mx, my);
        if (sel) roundRect(ctx, r.x() - 2, r.y() - 2, r.w() + 4, r.h() + 4, 10, argb(ACCENT, fade));
        else if (hover) roundRect(ctx, r.x() - 1, r.y() - 1, r.w() + 2, r.h() + 2, 9, argb(SURFACE, 0.25f * fade));
        roundRect(ctx, r.x(), r.y(), r.w(), r.h(), 8, argb(p.panel(), fade));
        roundRect(ctx, r.x(), r.y(), 12, r.h(), 8, argb(p.sidebar(), fade));
        ctx.fill(r.x() + 8, r.y(), r.x() + 12, r.y() + r.h(), argb(p.sidebar(), fade));
        roundRect(ctx, r.x() + 18, r.y() + 8, 8, 8, 4, argb(p.accent(), fade));
        roundRect(ctx, r.x() + 24, r.y() + 8, 8, 8, 4, argb(p.accent2(), fade));
        roundRectHGradient(ctx, r.x() + 18, r.y() + 20, r.w() - 26, 4, 2, argb(p.accent(), fade), argb(p.accent2(), fade), true, true);
        String name = Text.translatable("bimbimbambam.gui.theme." + theme.name().toLowerCase(Locale.ROOT)).getString();
        name = trim(textRenderer, name, r.w() - 24);
        ctx.drawText(textRenderer, f(name), r.x() + 18, r.y() + 29, argb(p.text(), fade), false);
        if (sel) ctx.drawText(textRenderer, f("✓"), r.x() + r.w() - 12, r.y() + 6, argb(p.accent2(), fade), false);
    }

    /** Rainbow track with a white knob ringed in the picked colour. */
    private void drawHueBar(DrawContext ctx, float fade, Rect b, double hue, boolean held) {
        int ty = b.y() + b.h() / 2 - 3;
        for (int i = 0; i < b.w(); i += 2) {
            float h = i / (float) b.w();
            int c = java.awt.Color.HSBtoRGB(h, 0.45f, 1f) & 0xFFFFFF;
            int inset = i < 3 || i > b.w() - 4 ? 1 : 0;
            ctx.fill(b.x() + i, ty + inset, Math.min(b.x() + i + 2, b.x() + b.w()), ty + 6 - inset, argb(c, fade));
        }
        int kx = b.x() + (int) Math.round(hue / 359.0 * b.w());
        int k = held ? 12 : 10;
        int ring = java.awt.Color.HSBtoRGB((float) (hue / 360.0), 0.45f, 1f) & 0xFFFFFF;
        roundRect(ctx, kx - k / 2 - 2, b.y() + (b.h() - k) / 2 - 2, k + 4, k + 4, (k + 4) / 2, argb(ring, fade));
        roundRect(ctx, kx - k / 2, b.y() + (b.h() - k) / 2, k, k, k / 2, argb(0xFFFFFF, fade));
    }
}
