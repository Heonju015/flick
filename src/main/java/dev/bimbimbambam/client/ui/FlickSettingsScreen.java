package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.FlickSettings;
import dev.bimbimbambam.client.HitMode;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Settings of the Flick module, opened by right-clicking its card. */
public final class FlickSettingsScreen extends BaseScreen {
    private static final int ROWS = 6;

    private float knobT;
    private Rect rowEnabled, rowMode, rowDrag, rowToggle, rowRadius, rowModuleKey;
    private Rect switchRect, segWeb, segPull, dragKeyBox, toggleKeyBox, minusRect, plusRect, barRect, moduleKeyBox;

    public FlickSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.flick"), parent, root, store);
        this.knobT = flick().enabled ? 1f : 0f;
    }

    private FlickSettings flick() {
        return root.flick;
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

        rowMode = rowAt(y);
        segPull = controlAt(rowMode, 62, 16);
        segWeb = new Rect(segPull.x() - 62, segPull.y(), 62, 16);
        y += ROW_H;

        rowDrag = rowAt(y);
        dragKeyBox = controlAt(rowDrag, 90, 16);
        y += ROW_H;

        rowToggle = rowAt(y);
        toggleKeyBox = controlAt(rowToggle, 90, 16);
        y += ROW_H;

        rowRadius = rowAt(y);
        plusRect = controlAt(rowRadius, 16, 16);
        barRect = new Rect(plusRect.x() - 4 - 70, plusRect.y(), 70, 16);
        minusRect = new Rect(barRect.x() - 4 - 16, plusRect.y(), 16, 16);
        y += ROW_H;

        rowModuleKey = rowAt(y);
        moduleKeyBox = controlAt(rowModuleKey, 90, 16);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.subtitle");
    }

    @Override
    protected Text badge() {
        return Text.translatable(flick().mode.translationKey());
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;

        if (rowEnabled.contains(mx, my)) {
            flick().enabled = !flick().enabled;
        } else if (segWeb.contains(mx, my)) {
            flick().mode = HitMode.WEB;
        } else if (segPull.contains(mx, my)) {
            flick().mode = HitMode.PULL;
        } else if (dragKeyBox.contains(mx, my)) {
            listen(KeySlot.FLICK_DRAG_HIT);
        } else if (toggleKeyBox.contains(mx, my)) {
            listen(KeySlot.FLICK_TOGGLE_MODE);
        } else if (moduleKeyBox.contains(mx, my)) {
            listen(KeySlot.FLICK_TOGGLE);
        } else if (minusRect.contains(mx, my)) {
            stepRadius(-1);
        } else if (plusRect.contains(mx, my)) {
            stepRadius(1);
        } else if (barRect.contains(mx, my)) {
            double t = (mx - barRect.x()) / (double) barRect.w();
            int span = FlickSettings.MAX_WEB_RADIUS - FlickSettings.MIN_WEB_RADIUS;
            flick().webSearchRadius = FlickSettings.clampRadius(
                    FlickSettings.MIN_WEB_RADIUS + (int) Math.round(t * span));
        } else {
            return false;
        }
        return true;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        if (!rowRadius.contains(mx, my)) return false;
        stepRadius(vertical > 0 ? 1 : -1);
        return true;
    }

    private void stepRadius(int delta) {
        flick().webSearchRadius = FlickSettings.clampRadius(flick().webSearchRadius + delta);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, flick().enabled ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowMode, "bimbimbambam.gui.mode", "bimbimbambam.gui.mode.desc");
        roundRect(ctx, segWeb.x() - 1, segWeb.y() - 1, segWeb.w() + segPull.w() + 2, segWeb.h() + 2,
                argb(SURFACE, 0.08f * fade));
        drawSegment(ctx, fade, mx, my, segWeb, "bimbimbambam.gui.mode.web", flick().mode == HitMode.WEB);
        drawSegment(ctx, fade, mx, my, segPull, "bimbimbambam.gui.mode.pull", flick().mode == HitMode.PULL);

        drawKeyRow(ctx, fade, mx, my, rowDrag, dragKeyBox, KeySlot.FLICK_DRAG_HIT);
        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.FLICK_TOGGLE_MODE);

        drawRadiusRow(ctx, fade, mx, my);
        drawKeyRow(ctx, fade, mx, my, rowModuleKey, moduleKeyBox, KeySlot.FLICK_TOGGLE);
    }

    private void drawSegment(DrawContext ctx, float fade, int mx, int my, Rect r, String key, boolean selected) {
        if (selected) {
            roundRect(ctx, r, argb(ACCENT, fade));
        } else if (r.contains(mx, my)) {
            roundRect(ctx, r, argb(SURFACE, 0.10f * fade));
        }
        Text t = Text.translatable(key);
        int color = selected ? argb(ON_ACCENT, fade) : argb(TEXT, 0.8f * fade);
        ctx.drawText(textRenderer, t, r.x() + (r.w() - textRenderer.getWidth(t)) / 2, r.y() + 4, color, false);
    }

    private void drawRadiusRow(DrawContext ctx, float fade, int mx, int my) {
        drawRowBase(ctx, fade, mx, my, rowRadius, "bimbimbambam.gui.radius", "bimbimbambam.gui.radius.desc");
        int radius = flick().webSearchRadius;
        drawStepButton(ctx, fade, mx, my, minusRect, "-", radius > FlickSettings.MIN_WEB_RADIUS);
        drawStepButton(ctx, fade, mx, my, plusRect, "+", radius < FlickSettings.MAX_WEB_RADIUS);

        Rect b = barRect;
        roundRect(ctx, b, argb(SURFACE, 0.08f * fade));
        float t = (radius - FlickSettings.MIN_WEB_RADIUS)
                / (float) (FlickSettings.MAX_WEB_RADIUS - FlickSettings.MIN_WEB_RADIUS);
        hGradient(ctx, b.x(), b.y(), Math.max(4, Math.round(t * b.w())), b.h(), ACCENT_2, ACCENT, 0.45f * fade);
        Text value = Text.translatable("bimbimbambam.gui.radius.value", radius);
        ctx.drawText(textRenderer, value, b.x() + (b.w() - textRenderer.getWidth(value)) / 2, b.y() + 4,
                argb(TEXT, fade), true);
    }

    private void drawStepButton(DrawContext ctx, float fade, int mx, int my, Rect r, String label, boolean usable) {
        float bg = !usable ? 0.04f : r.contains(mx, my) ? 0.18f : 0.08f;
        roundRect(ctx, r, argb(SURFACE, bg * fade));
        int color = argb(usable ? TEXT : SUBTEXT, (usable ? 1f : 0.5f) * fade);
        ctx.drawText(textRenderer, label, r.x() + (r.w() - textRenderer.getWidth(label)) / 2 + 1, r.y() + 4, color, false);
    }
}
