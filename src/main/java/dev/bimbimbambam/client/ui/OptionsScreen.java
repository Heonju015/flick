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
    private static final int BAR_W = 70;
    private static final int STEP_W = 16;
    private static final int CHOICE_W = 90;

    private final List<Opt> opts;
    private final String subtitleKey;
    private final float[] knobT;
    private Rect[] rows, controls, minus, plus;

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
        minus = new Rect[n];
        plus = new Rect[n];
        for (int i = 0; i < n; i++) {
            Rect row = rowAt(top + i * ROW_H);
            rows[i] = row;
            switch (opts.get(i)) {
                case Opt.Toggle t -> controls[i] = controlAt(row, 26, 12);
                case Opt.Slider s -> {
                    plus[i] = controlAt(row, STEP_W, 16);
                    controls[i] = new Rect(plus[i].x() - 4 - BAR_W, plus[i].y(), BAR_W, 16);
                    minus[i] = new Rect(controls[i].x() - 4 - STEP_W, plus[i].y(), STEP_W, 16);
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
                    if (!left) return false;
                    if (minus[i].contains(mx, my)) step(s, -1);
                    else if (plus[i].contains(mx, my)) step(s, 1);
                    else if (controls[i].contains(mx, my)) {
                        double t = (mx - controls[i].x()) / (double) controls[i].w();
                        s.set().accept(s.clamp(s.min() + t * (s.max() - s.min())));
                    } else return false;
                }
                case Opt.Choice<?> c -> c.cycle(right ? -1 : 1);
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

    private static void step(Opt.Slider s, int dir) {
        s.set().accept(s.clamp(s.get().getAsDouble() + dir * s.step()));
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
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
                    drawStepper(ctx, fade, mx, my, minus[i], "-", v > s.min());
                    drawStepper(ctx, fade, mx, my, plus[i], "+", v < s.max());
                    float frac = (float) ((v - s.min()) / (s.max() - s.min()));
                    drawValueBar(ctx, fade, controls[i], frac, Text.literal(String.format(Locale.ROOT, s.format(), v)));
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

    private void drawChoice(DrawContext ctx, float fade, int mx, int my, Rect box, Opt.Choice<?> c) {
        boolean hover = box.contains(mx, my);
        roundRect(ctx, box, argb(SURFACE, (hover ? 0.13f : 0.06f) * fade));
        if (hover) roundRect(ctx, box.x(), box.y() + box.h() - 1, box.w(), 1, 0, argb(ACCENT, 0.7f * fade));
        Enum<?> value = c.get().get();
        String name = value.name().toLowerCase(Locale.ROOT);
        Text text = Text.translatableWithFallback(c.label() + "." + name, name.replace('_', ' '));
        String s = trim(textRenderer, text.getString(), box.w() - 8);
        ctx.drawText(textRenderer, f(Text.literal(s)), box.x() + (box.w() - width(textRenderer, s)) / 2,
                box.y() + 4, argb(TEXT, fade), false);
    }
}
