package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Settings pane built from a list of {@link Opt} rows, so a module with plain toggles, sliders,
 * choices and keys doesn't need its own hand-laid-out screen. Same widgets and behaviour as the
 * hand-written screens: click/scroll steppers, click the bar to jump, click a key box to rebind.
 */
public final class OptionsScreen extends BaseScreen {
    private static final int BAR_W = 66;
    private static final int VALUE_W = 42;
    private static final int CHOICE_W = 96;

    private final List<Opt> opts;
    private final String subtitleKey;
    private final float[] knobT;
    private Rect[] rows, controls, values;
    /** Slider being dragged (index), -1 for none. */
    private int dragging = -1;

    public OptionsScreen(Screen parent, ModSettings root, SettingsStore store, Text title, String subtitleKey, List<Opt> opts) {
        super(title, parent, root, store);
        this.opts = List.copyOf(opts);
        this.subtitleKey = subtitleKey;
        this.knobT = new float[this.opts.size()];
        for (int i = 0; i < knobT.length; i++) {
            if (this.opts.get(i) instanceof Opt.Toggle t) knobT[i] = t.get().getAsBoolean() ? 1f : 0f;
        }
    }

    @Override
    protected int contentHeight() {
        return opts.size() * ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        int n = opts.size();
        rows = new Rect[n];
        controls = new Rect[n];
        values = new Rect[n];
        for (int i = 0; i < n; i++) {
            Rect row = rowAt(top + i * ROW_H);
            rows[i] = row;
            switch (opts.get(i)) {
                case Opt.Toggle t -> controls[i] = controlAt(row, 26, 12);
                case Opt.Slider s -> {
                    values[i] = controlAt(row, VALUE_W, 14);
                    controls[i] = new Rect(values[i].x() - 8 - BAR_W, row.y() + (ROW_H - 16) / 2, BAR_W, 16);
                }
                case Opt.Choice<?> c -> controls[i] = controlAt(row, CHOICE_W, 16);
                case Opt.Key k -> controls[i] = controlAt(row, CHOICE_W, 16);
                case Opt.Note note -> controls[i] = null;
            }
        }
    }

    @Override
    protected Text subtitle() {
        return Text.translatable(subtitleKey);
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        boolean left = button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
        boolean right = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
        if (!left && !right) return false;
        for (int i = 0; i < opts.size(); i++) {
            if (!rows[i].contains(mx, my)) continue;
            switch (opts.get(i)) {
                case Opt.Toggle t -> {
                    if (!left) return false;
                    t.set().accept(!t.get().getAsBoolean());
                }
                case Opt.Slider s -> {
                    if (controls[i].contains(mx, my) && left) {
                        dragging = i;
                        setFromMouse(s, controls[i], mx);
                    } else if (values[i].contains(mx, my)) {
                        step(s, right ? -1 : 1); // click the value: +1 step, right-click: -1
                    } else return false;
                }
                case Opt.Choice<?> c -> {
                    boolean back = right || (controls[i].contains(mx, my) && mx < controls[i].x() + controls[i].w() * 0.4);
                    c.cycle(back ? -1 : 1);
                }
                case Opt.Key k -> {
                    if (!left || !controls[i].contains(mx, my)) return false;
                    listen(k.slot());
                }
                case Opt.Note note -> {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        for (int i = 0; i < opts.size(); i++) {
            if (!rows[i].contains(mx, my)) continue;
            if (opts.get(i) instanceof Opt.Slider s) {
                step(s, vertical > 0 ? 1 : -1);
                return true;
            }
            if (opts.get(i) instanceof Opt.Choice<?> c) {
                c.cycle(vertical > 0 ? -1 : 1);
                return true;
            }
        }
        return false;
    }

    private static void setFromMouse(Opt.Slider s, Rect bar, double mx) {
        double t = Math.max(0, Math.min(1, (mx - bar.x() - 5) / (double) (bar.w() - 10)));
        s.set().accept(s.clamp(s.min() + t * (s.max() - s.min())));
    }

    /** Polled each frame: keep following the cursor while the left button stays down. */
    private void updateDrag(int mx) {
        if (dragging < 0) return;
        long window = net.minecraft.client.MinecraftClient.getInstance().getWindow().getHandle();
        if (GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS) {
            dragging = -1;
            return;
        }
        if (mx >= 0 && opts.get(dragging) instanceof Opt.Slider s) setFromMouse(s, controls[dragging], mx);
    }

    private static void step(Opt.Slider s, int dir) {
        s.set().accept(s.clamp(s.get().getAsDouble() + dir * s.step()));
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        updateDrag(mx);
        for (int i = 0; i < opts.size(); i++) {
            Rect row = rows[i];
            switch (opts.get(i)) {
                case Opt.Toggle t -> {
                    knobT[i] = approach(knobT[i], t.get().getAsBoolean() ? 1f : 0f, dtMs);
                    drawRowBase(ctx, fade, mx, my, row, t.label(), t.desc());
                    drawSwitch(ctx, fade, controls[i], knobT[i]);
                }
                case Opt.Slider s -> {
                    drawRowBase(ctx, fade, mx, my, row, s.label(), s.desc());
                    double v = s.get().getAsDouble();
                    float frac = (float) ((v - s.min()) / (s.max() - s.min()));
                    drawSlider(ctx, fade, mx, my, controls[i], frac, dragging == i);
                    drawValuePill(ctx, fade, mx, my, values[i], String.format(Locale.ROOT, s.format(), v));
                }
                case Opt.Choice<?> c -> {
                    drawRowBase(ctx, fade, mx, my, row, c.label(), c.desc());
                    drawChoice(ctx, fade, mx, my, controls[i], c);
                }
                case Opt.Key k -> drawKeyRow(ctx, fade, mx, my, row, controls[i], k.slot());
                case Opt.Note note -> drawRowBase(ctx, fade, mx, my, row, note.label(), note.desc());
            }
        }
    }

    /** Thin rounded track, gradient fill, round knob that grows while held. */
    private void drawSlider(DrawContext ctx, float fade, int mx, int my, Rect bar, float t, boolean held) {
        t = Math.max(0f, Math.min(1f, t));
        boolean hover = bar.contains(mx, my) || held;
        int ty = bar.y() + bar.h() / 2 - 2;
        int x0 = bar.x() + 5, w = bar.w() - 10;
        roundRect(ctx, x0, ty, w, 4, 2, argb(TRACK_OFF, fade));
        int fill = Math.round(w * t);
        if (fill > 0) roundRectHGradient(ctx, x0, ty, fill, 4, 2, argb(ACCENT, fade), argb(ACCENT_2, fade), true, true);
        int knob = held ? 12 : hover ? 11 : 10;
        int kx = x0 + fill - knob / 2, ky = bar.y() + (bar.h() - knob) / 2;
        if (hover) roundRect(ctx, kx - 3, ky - 3, knob + 6, knob + 6, (knob + 6) / 2, argb(ACCENT_2, 0.18f * fade));
        roundRect(ctx, kx, ky + 1, knob, knob, knob / 2, argb(0x000000, 0.2f * fade));
        roundRect(ctx, kx, ky, knob, knob, knob / 2, argb(0xFFFFFF, fade));
    }

    private void drawValuePill(DrawContext ctx, float fade, int mx, int my, Rect r, String value) {
        boolean hover = r.contains(mx, my);
        roundRect(ctx, r.x(), r.y(), r.w(), r.h(), r.h() / 2, argb(hover ? ACCENT : SURFACE, (hover ? 0.3f : 0.07f) * fade));
        String s = trim(textRenderer, value, r.w() - 6);
        ctx.drawText(textRenderer, f(s), r.x() + (r.w() - width(textRenderer, s)) / 2, r.y() + 3, argb(TEXT, fade), false);
    }

    /** "‹ value ›": click the left part for the previous value, anywhere else for the next. */
    private void drawChoice(DrawContext ctx, float fade, int mx, int my, Rect box, Opt.Choice<?> c) {
        boolean hover = box.contains(mx, my);
        boolean leftHalf = hover && mx < box.x() + box.w() * 0.4;
        roundRect(ctx, box.x(), box.y(), box.w(), box.h(), box.h() / 2, argb(SURFACE, (hover ? 0.11f : 0.06f) * fade));
        Enum<?> value = c.get().get();
        String name = value.name().toLowerCase(Locale.ROOT);
        Text text = Text.translatableWithFallback(c.label() + "." + name, name.replace('_', ' '));
        String s = trim(textRenderer, text.getString(), box.w() - 28);
        ctx.drawText(textRenderer, f(Text.literal(s)), box.x() + (box.w() - width(textRenderer, s)) / 2,
                box.y() + 4, argb(TEXT, fade), false);
        ctx.drawText(textRenderer, f("‹"), box.x() + 6, box.y() + 4, argb(leftHalf ? ACCENT_2 : SUBTEXT, fade), false);
        ctx.drawText(textRenderer, f("›"), box.x() + box.w() - 6 - width(textRenderer, "›"), box.y() + 4,
                argb(hover && !leftHalf ? ACCENT_2 : SUBTEXT, fade), false);
    }
}
