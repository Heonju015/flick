package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.Theme;
import dev.bimbimbambam.client.module.option.Option;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/**
 * Panel chrome shared by every mod screen: fade-in, header (with Back when there is a parent),
 * footer hint/notice line, key-binding fields, and navigation.
 *
 * ESC goes back one level; the menu key closes everything. Settings are saved on every exit.
 */
public abstract class BaseScreen extends Screen {
    protected static final int PANEL_W = 300;
    protected static final int HEADER_H = 38;
    protected static final int ROW_H = 26;
    protected static final int FOOTER_H = 24;
    protected static final int PAD = 14;

    private static final long FADE_MS = 160;
    /** Ignore menu-key repeat from the press that opened the GUI. */
    private static final long CLOSE_GUARD_MS = 300;
    private static final long NOTICE_MS = 2200;

    protected final Screen parent;
    protected final ModSettings root;
    protected final SettingsStore store;

    private final long openedAt = Util.getMeasuringTimeMs();
    private long lastFrameMs = openedAt;
    private Text notice;
    private long noticeAt;
    private KeySlot listening;
    private Rect backRect;

    protected int px, py, panelH;
    /** Visible content height and scroll offset, for content taller than the window. */
    private int viewH, scroll, maxScroll;

    protected BaseScreen(Text title, Screen parent, ModSettings root, SettingsStore store) {
        super(title);
        this.parent = parent;
        this.root = root;
        this.store = store;
    }

    // ---------------------------------------------------------------- subclass hooks

    /** Height of the content area between header and footer. */
    protected abstract int contentHeight();

    /** Lay out content rects; {@code top} is the first y below the header. */
    protected abstract void layoutContent(int top);

    protected abstract void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs);

    /** @return true if the click was handled */
    protected abstract boolean clickContent(double mx, double my, int button);

    protected boolean scrollContent(double mx, double my, double vertical) {
        return false;
    }

    protected abstract Text subtitle();

    /** Small pill at the top right, or null for none. */
    protected Text badge() {
        return null;
    }

    protected abstract Text hint();

    // ---------------------------------------------------------------- lifecycle / navigation

    @Override
    protected void init() {
        int full = contentHeight();
        viewH = Math.max(ROW_H, Math.min(full, height - HEADER_H - FOOTER_H - 16));
        maxScroll = Math.max(0, full - viewH);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        panelH = HEADER_H + viewH + FOOTER_H;
        px = (width - PANEL_W) / 2;
        py = (height - panelH) / 2;
        backRect = parent != null ? new Rect(px + PAD - 4, py + 10, 14, 22) : null;
        layoutContent(py + HEADER_H - scroll);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** Back one level (to the parent screen), or out of the GUI from the top level. */
    @Override
    public void close() {
        store.save(root);
        if (parent != null && client != null) client.setScreen(parent);
        else {
            dev.bimbimbambam.client.feature.UiSounds.close();
            super.close();
        }
    }

    protected void closeAll() {
        store.save(root);
        dev.bimbimbambam.client.feature.UiSounds.close();
        if (client != null) client.setScreen(null);
    }

    protected void open(Screen screen) {
        if (client != null) client.setScreen(screen);
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (listening != null) {
            finishListening(key);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        if (key == root.menuKey && Util.getMeasuringTimeMs() - openedAt > CLOSE_GUARD_MS) {
            closeAll();
            return true;
        }
        return super.keyPressed(input);
    }

    private void finishListening(int key) {
        KeySlot slot = listening;
        listening = null;
        if (key == GLFW.GLFW_KEY_ESCAPE) return;

        ModSettings.RebindResult result = (key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE)
                ? root.unbind(slot)
                : root.rebind(slot, key);
        switch (result) {
            case SWAPPED -> showNotice(Text.translatable("bimbimbambam.gui.notice.swapped"));
            case REJECTED_REQUIRED -> showNotice(Text.translatable("bimbimbambam.gui.notice.menu_required"));
            default -> { }
        }
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (listening != null) {
            listening = null;
            return true;
        }
        double mx = click.x(), my = click.y();
        if (backRect != null && click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && backRect.contains(mx, my)) {
            close();
            return true;
        }
        if (inView(my) && clickContent(mx, my, click.button())) return true;
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (vertical != 0 && inView(my) && scrollContent(mx, my, vertical)) return true;
        if (vertical != 0 && maxScroll > 0) {
            scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.signum(vertical) * ROW_H));
            layoutContent(py + HEADER_H - scroll);
            return true;
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    private boolean inView(double my) {
        return maxScroll == 0 || my >= py + HEADER_H && my < py + HEADER_H + viewH;
    }

    protected void showNotice(Text text) {
        notice = text;
        noticeAt = Util.getMeasuringTimeMs();
    }

    protected void listen(KeySlot slot) {
        listening = slot;
    }

    protected KeySlot listening() {
        return listening;
    }

    /** The current notice, or null once it has expired. */
    protected Text notice() {
        return notice != null && Util.getMeasuringTimeMs() - noticeAt < NOTICE_MS ? notice : null;
    }

    protected long openedAt() {
        return openedAt;
    }

    protected Text keyName(int key) {
        return InputUtil.Type.KEYSYM.createFromCode(key).getLocalizedText();
    }

    // ---------------------------------------------------------------- render

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        long now = Util.getMeasuringTimeMs();
        float fade = easeOut(Math.min(1f, (now - openedAt) / (float) FADE_MS));
        float dtMs = Math.min(100f, now - lastFrameMs);
        lastFrameMs = now;

        // Slide up a few pixels while fading in. Hit rects stay at their final position;
        // the offset is gone within FADE_MS, before a click is realistically possible.
        int slide = Math.round((1f - fade) * 8f);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(0f, slide);

        drawPanel(ctx, fade);
        drawHeader(ctx, fade, mouseX, mouseY);
        if (maxScroll > 0) {
            ctx.enableScissor(px, py + HEADER_H, px + PANEL_W, py + HEADER_H + viewH);
            drawContent(ctx, fade, mouseX, inView(mouseY) ? mouseY : -1000, dtMs);
            ctx.disableScissor();
            int trackH = viewH - 8, thumbH = Math.max(12, trackH * viewH / (viewH + maxScroll));
            int thumbY = py + HEADER_H + 4 + (trackH - thumbH) * scroll / maxScroll;
            ctx.fill(px + PANEL_W - 5, py + HEADER_H + 4, px + PANEL_W - 3, py + HEADER_H + 4 + trackH,
                    argb(SURFACE, 0.06f * fade));
            ctx.fill(px + PANEL_W - 5, thumbY, px + PANEL_W - 3, thumbY + thumbH, argb(ACCENT, 0.7f * fade));
        } else {
            drawContent(ctx, fade, mouseX, mouseY, dtMs);
        }
        drawFooter(ctx, fade, now);

        ctx.getMatrices().popMatrix();
        super.render(ctx, mouseX, mouseY, delta);
    }

    private void drawPanel(DrawContext ctx, float fade) {
        Rect panel = new Rect(px, py, PANEL_W, panelH);
        shadow(ctx, panel, 8, fade);
        round(ctx, panel, 8, argb(PANEL, GLASS * fade));
        outline(ctx, panel, ACCENT, ACCENT_2, 0.25f * fade);
        ctx.fillGradient(px + 2, py + 2, px + PANEL_W - 2, py + HEADER_H,
                argb(ACCENT, 0.08f * fade), argb(ACCENT, 0f));
    }

    private void drawHeader(DrawContext ctx, float fade, int mx, int my) {
        int textX = px + PAD;
        if (backRect != null) {
            boolean hover = backRect.contains(mx, my);
            if (hover) roundRect(ctx, backRect, argb(SURFACE, 0.10f * fade));
            icon(ctx, Icon.BACK, backRect.x() + 3, backRect.y() + 7, argb(hover ? ACCENT : SUBTEXT, fade));
            textX += 14;
        }
        uiText(ctx, textRenderer, title, textX, py + 10, argb(ACCENT, fade), true);
        uiText(ctx, textRenderer, subtitle(), textX, py + 22, argb(SUBTEXT, fade), false);

        Text badge = badge();
        if (badge != null) {
            int bw = uiWidth(textRenderer, badge) + 12;
            int bx = px + PANEL_W - PAD - bw;
            round(ctx, bx, py + 11, bw, 14, 7, argb(ACCENT, 0.16f * fade));
            uiText(ctx, textRenderer, badge, bx + 6, py + 14, argb(ACCENT, fade), false);
        }
        ctx.fill(px + PAD, py + HEADER_H - 3, px + PANEL_W - PAD, py + HEADER_H - 2, argb(SURFACE, 0.06f * fade));
    }

    private void drawFooter(DrawContext ctx, float fade, long now) {
        int fy = py + panelH - FOOTER_H;
        ctx.fill(px + PAD, fy, px + PANEL_W - PAD, fy + 1, argb(SURFACE, 0.06f * fade));

        Text line;
        int color;
        if (notice != null && now - noticeAt < NOTICE_MS) {
            line = notice;
            color = argb(WARN, fade);
        } else if (listening != null) {
            line = Text.translatable("bimbimbambam.gui.hint.listening");
            color = argb(ACCENT, 0.9f * fade);
        } else {
            line = hint();
            color = argb(SUBTEXT, fade);
        }
        // Long translations get trimmed rather than spilling past the panel.
        int maxW = PANEL_W - 2 * PAD;
        String str = line.getString();
        if (uiWidth(textRenderer, str) > maxW) str = uiTrim(textRenderer, str, maxW - uiWidth(textRenderer, "…")) + "…";
        uiText(ctx, textRenderer, str, px + (PANEL_W - uiWidth(textRenderer, str)) / 2, fy + 9, color, false);
    }

    // ---------------------------------------------------------------- shared widgets

    protected void drawSectionLabel(DrawContext ctx, float fade, int y, Text label) {
        uiText(ctx, textRenderer, label, px + PAD, y + 3, argb(SUBTEXT, 0.9f * fade), false);
    }

    protected void drawRowBase(DrawContext ctx, float fade, int mx, int my, Rect row, String label, String desc) {
        if (row.contains(mx, my)) round(ctx, row.x(), row.y() + 1, row.w(), row.h() - 2, 5, argb(SURFACE, 0.04f * fade));
        uiText(ctx, textRenderer, Text.translatable(label), row.x() + 8, row.y() + 5, argb(TEXT, fade), false);
        uiText(ctx, textRenderer, Text.translatable(desc), row.x() + 8, row.y() + 15, argb(SUBTEXT, 0.85f * fade), false);
    }

    /** Row rect spanning the panel's inner width. */
    protected Rect rowAt(int y) {
        return new Rect(px + 6, y, PANEL_W - 12, ROW_H);
    }

    /** Right-aligned control rect inside a row. */
    protected Rect controlAt(Rect row, int w, int h) {
        return new Rect(row.x() + row.w() - 8 - w, row.y() + (row.h() - h) / 2, w, h);
    }

    protected void drawKeyRow(DrawContext ctx, float fade, int mx, int my, Rect row, Rect box, KeySlot slot) {
        drawRowBase(ctx, fade, mx, my, row, slot.labelKey(), slot.descKey());
        boolean active = listening == slot;
        boolean hover = box.contains(mx, my);

        if (active) {
            float pulse = 0.55f + 0.45f * (float) Math.sin(Util.getMeasuringTimeMs() / 140.0);
            round(ctx, box.x() - 1, box.y() - 1, box.w() + 2, box.h() + 2, 5, argb(ACCENT, pulse * fade));
            round(ctx, box, 4, argb(PANEL, fade));
        } else {
            round(ctx, box, 4, argb(SURFACE, (hover ? 0.14f : 0.07f) * fade));
        }

        int key = slot.get(root);
        Text text;
        int color;
        if (active) {
            text = Text.translatable("bimbimbambam.gui.press_key");
            color = argb(ACCENT, fade);
        } else if (key == ModSettings.UNBOUND) {
            text = Text.translatable("bimbimbambam.gui.unbound");
            color = argb(SUBTEXT, fade);
        } else {
            text = keyName(key);
            color = argb(TEXT, fade);
        }
        String s = uiTrim(textRenderer, text.getString(), box.w() - 8);
        uiText(ctx, textRenderer, Text.literal(s), box.x() + (box.w() - uiWidth(textRenderer, s)) / 2,
                box.y() + 4, color, false);
    }

    /** @param t knob position, 0 = off, 1 = on (animated by the caller) */
    protected void drawSwitch(DrawContext ctx, float fade, Rect s, float t) {
        toggle(ctx, s, t, fade);
    }

    // ---------------------------------------------------------------- generic option rows

    private static final int BAR_W = 70, STEP = 16, PILL_W = 96;

    /**
     * Draws one {@link Option} row. {@code knob} is the animated switch position for a Bool row
     * (ignored otherwise); returns its next value so callers can keep animating it.
     */
    protected float drawOption(DrawContext ctx, float fade, int mx, int my, Rect row, Option o, float knob, float dtMs) {
        if (o instanceof Option.Key k) {
            drawKeyRow(ctx, fade, mx, my, row, controlAt(row, 90, 16), k.slot());
            return knob;
        }
        if (o instanceof Option.Note n && n.desc() != null) {
            drawRowBase(ctx, fade, mx, my, row, n.label(), n.desc());
            return knob;
        }
        if (row.contains(mx, my)) round(ctx, row.x(), row.y() + 1, row.w(), row.h() - 2, 5, argb(SURFACE, 0.04f * fade));
        uiText(ctx, textRenderer, Text.translatable(o.label()), row.x() + 8, row.y() + (row.h() - 8) / 2,
                argb(TEXT, fade), false);
        switch (o) {
            case Option.Bool b -> {
                knob = approach(knob, b.get().getAsBoolean() ? 1f : 0f, dtMs);
                drawSwitch(ctx, fade, controlAt(row, 24, 12), knob);
            }
            case Option.Slider n -> drawSlider(ctx, fade, mx, my, row, n);
            case Option.Note n -> { }
            case Option.Choice<?> c -> drawPill(ctx, fade, mx, my, controlAt(row, PILL_W, 16),
                    Text.translatable(c.currentKey()));
            case Option.Color c -> drawColor(ctx, fade, mx, my, controlAt(row, 40, 14), c.get().getAsInt());
            case Option.Key k -> { }
        }
        return knob;
    }

    /** Left-click steps forward, right-click back. @return true if handled */
    protected boolean clickOption(Rect row, Option o, double mx, double my, int button) {
        boolean left = button == GLFW.GLFW_MOUSE_BUTTON_LEFT, right = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
        if ((!left && !right) || !row.contains(mx, my)) return false;
        int dir = left ? 1 : -1;
        switch (o) {
            case Option.Bool b -> {
                if (!left) return false;
                b.set().accept(!b.get().getAsBoolean());
            }
            case Option.Note n -> {
                return false;
            }
            case Option.Slider n -> {
                Rect bar = barRect(row);
                if (minusRect(row).contains(mx, my)) n.stepBy(-1);
                else if (plusRect(row).contains(mx, my)) n.stepBy(1);
                else if (bar.contains(mx, my) && left) n.setFraction((mx - bar.x()) / (double) bar.w());
                else return false;
            }
            case Option.Choice<?> c -> c.cycle(dir);
            case Option.Color c -> c.set().accept(Theme.nextPreset(c.get().getAsInt(), dir));
            case Option.Key k -> {
                if (!left) return false;
                listen(k.slot());
            }
        }
        return true;
    }

    /** The wheel adjusts sliders. @return true if handled */
    protected boolean scrollOption(Rect row, Option o, double mx, double my, double vertical) {
        if (!(o instanceof Option.Slider n)) return false;
        Rect bar = barRect(row);
        if (!new Rect(bar.x() - 4 - STEP, bar.y() - 4, BAR_W + 2 * STEP + 8, STEP + 8).contains(mx, my)) return false;
        n.stepBy(vertical > 0 ? 1 : -1);
        return true;
    }

    private Rect plusRect(Rect row) {
        return controlAt(row, STEP, STEP);
    }

    private Rect barRect(Rect row) {
        Rect plus = plusRect(row);
        return new Rect(plus.x() - 4 - BAR_W, plus.y(), BAR_W, STEP);
    }

    private Rect minusRect(Rect row) {
        Rect bar = barRect(row);
        return new Rect(bar.x() - 4 - STEP, bar.y(), STEP, STEP);
    }

    private void drawSlider(DrawContext ctx, float fade, int mx, int my, Rect row, Option.Slider n) {
        drawStep(ctx, fade, mx, my, minusRect(row), "-", !n.atMin());
        drawStep(ctx, fade, mx, my, plusRect(row), "+", !n.atMax());
        Rect b = barRect(row);
        round(ctx, b, 4, argb(SURFACE, 0.06f * fade));
        int fill = Math.round(n.fraction() * b.w());
        if (fill >= 8) round(ctx, b.x(), b.y(), fill, b.h(), 4, argb(ACCENT, 0.22f * fade));
        // Thin gradient track along the bottom with a knob at the value.
        round(ctx, b.x() + 3, b.y() + b.h() - 3, b.w() - 6, 2, 1, argb(SURFACE, 0.10f * fade));
        hGradient(ctx, b.x() + 3, b.y() + b.h() - 3, Math.max(0, Math.min(b.w() - 6, fill - 3)), 2, ACCENT_2, ACCENT, fade);
        int kx = b.x() + 3 + Math.round(n.fraction() * (b.w() - 6));
        round(ctx, kx - 2, b.y() + b.h() - 5, 4, 6, 2, argb(0xFFFFFF, fade));
        Text t = n.display();
        uiText(ctx, textRenderer, t, b.x() + (b.w() - uiWidth(textRenderer, t)) / 2, b.y() + 4, argb(TEXT, fade), true);
    }

    private void drawStep(DrawContext ctx, float fade, int mx, int my, Rect r, String label, boolean usable) {
        float bg = !usable ? 0.03f : r.contains(mx, my) ? 0.16f : 0.07f;
        round(ctx, r, 4, argb(SURFACE, bg * fade));
        int color = argb(usable ? TEXT : SUBTEXT, (usable ? 1f : 0.5f) * fade);
        uiText(ctx, textRenderer, label, r.x() + (r.w() - uiWidth(textRenderer, label)) / 2 + 1, r.y() + 4, color, false);
    }

    protected void drawPill(DrawContext ctx, float fade, int mx, int my, Rect r, Text value) {
        round(ctx, r, 4, argb(SURFACE, (r.contains(mx, my) ? 0.14f : 0.07f) * fade));
        uiText(ctx, textRenderer, "‹", r.x() + 4, r.y() + 4, argb(SUBTEXT, fade), false);
        uiText(ctx, textRenderer, "›", r.x() + r.w() - 7, r.y() + 4, argb(SUBTEXT, fade), false);
        String s = uiTrim(textRenderer, value.getString(), r.w() - 20);
        uiText(ctx, textRenderer, s, r.x() + (r.w() - uiWidth(textRenderer, s)) / 2, r.y() + 4, argb(ACCENT, fade), false);
    }

    private void drawColor(DrawContext ctx, float fade, int mx, int my, Rect r, int rgb) {
        if (r.contains(mx, my)) round(ctx, r.x() - 1, r.y() - 1, r.w() + 2, r.h() + 2, 5, argb(SURFACE, 0.5f * fade));
        round(ctx, r, 4, argb(rgb, fade));
    }

    protected static float approach(float current, float target, float dtMs) {
        return current + (target - current) * Math.min(1f, dtMs / 70f);
    }
}
