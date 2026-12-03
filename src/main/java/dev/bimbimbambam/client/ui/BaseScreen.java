package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/**
 * Panel chrome shared by every mod screen: header (with Back when there is a parent), footer
 * hint/notice line, key-binding fields, and navigation.
 *
 * <p>A screen is normally shown as a pane inside {@link ClickGuiScreen} ({@link #embed}); the host
 * forwards input and draws it with {@link #renderPane}. It still works standalone as a centered panel.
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

    /** Receives navigation from an embedded pane. */
    public interface PaneHost {
        void openPane(BaseScreen pane);
        void closePane();
    }

    private PaneHost host;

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

    // ---------------------------------------------------------------- embedding

    /** Lays the pane out at (x, y) inside a host window. {@code showBack} adds the Back arrow. */
    public final void embed(PaneHost host, int x, int y, boolean showBack) {
        this.host = host;
        panelH = paneHeight();
        px = x;
        py = y;
        backRect = showBack ? new Rect(px + PAD - 4, py + 10, 14, 22) : null;
        layoutContent(py + HEADER_H);
    }

    public final int paneHeight() {
        return HEADER_H + contentHeight() + FOOTER_H;
    }

    public final boolean isListening() {
        return listening != null;
    }

    /** Draws header, content and footer without the standalone panel background. */
    public final void renderPane(DrawContext ctx, int mouseX, int mouseY, float fade, float dtMs) {
        drawHeader(ctx, fade, mouseX, mouseY);
        drawContent(ctx, fade, mouseX, mouseY, dtMs);
        drawFooter(ctx, fade, Util.getMeasuringTimeMs());
    }

    /** @return true when the pane consumed the click */
    public final boolean paneClick(double mx, double my, int button) {
        if (listening != null) {
            listening = null;
            return true;
        }
        if (backRect != null && button == GLFW.GLFW_MOUSE_BUTTON_LEFT && backRect.contains(mx, my)) {
            close();
            return true;
        }
        return clickContent(mx, my, button);
    }

    public final boolean paneScroll(double mx, double my, double vertical) {
        return vertical != 0 && scrollContent(mx, my, vertical);
    }

    /** Key input while binding a key. @return true when consumed */
    public final boolean paneKey(int key) {
        if (listening == null) return false;
        finishListening(key);
        return true;
    }

    // ---------------------------------------------------------------- lifecycle / navigation

    @Override
    protected void init() {
        panelH = HEADER_H + contentHeight() + FOOTER_H;
        px = (width - PANEL_W) / 2;
        py = (height - panelH) / 2;
        backRect = parent != null ? new Rect(px + PAD - 4, py + 10, 14, 22) : null;
        layoutContent(py + HEADER_H);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    /** Back one level (to the parent screen), or out of the GUI from the top level. */
    @Override
    public void close() {
        store.save(root);
        if (host != null) {
            host.closePane();
            return;
        }
        if (parent != null && client != null) client.setScreen(parent);
        else super.close();
    }

    protected void closeAll() {
        store.save(root);
        if (client != null) client.setScreen(null);
    }

    protected void open(Screen screen) {
        if (host != null && screen instanceof BaseScreen pane) {
            host.openPane(pane);
            return;
        }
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
        if (clickContent(mx, my, click.button())) return true;
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (vertical != 0 && scrollContent(mx, my, vertical)) return true;
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    protected void showNotice(Text text) {
        notice = text;
        noticeAt = Util.getMeasuringTimeMs();
    }

    protected void listen(KeySlot slot) {
        listening = slot;
    }

    protected Text keyName(int key) {
        return InputUtil.Type.KEYSYM.createFromCode(key).getLocalizedText();
    }

    // ---------------------------------------------------------------- render

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        Ui.smoothFont = root.smoothFont;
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
        drawContent(ctx, fade, mouseX, mouseY, dtMs);
        drawFooter(ctx, fade, now);

        ctx.getMatrices().popMatrix();
        super.render(ctx, mouseX, mouseY, delta);
    }

    private void drawPanel(DrawContext ctx, float fade) {
        shadow(ctx, px, py, PANEL_W, panelH, fade);
        roundRect(ctx, px - 1, py - 1, PANEL_W + 2, panelH + 2, 6, argb(SURFACE, 0.08f * fade));
        roundRect(ctx, px, py, PANEL_W, panelH, 5, argb(PANEL, 0.97f * fade));
    }

    private void drawHeader(DrawContext ctx, float fade, int mx, int my) {
        int textX = px + PAD;
        if (backRect != null) {
            boolean hover = backRect.contains(mx, my);
            if (hover) roundRect(ctx, backRect, argb(SURFACE, 0.10f * fade));
            ctx.drawText(textRenderer, f("‹"), backRect.x() + 4, backRect.y() + 7,
                    argb(hover ? ACCENT : SUBTEXT, fade), false);
            textX += 14;
        }
        // Title at 1.25x, accent underline below it.
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(textX, py + 8);
        ctx.getMatrices().scale(1.25f, 1.25f);
        ctx.drawText(textRenderer, f(title), 0, 0, argb(TEXT, fade), false);
        ctx.getMatrices().popMatrix();
        ctx.drawText(textRenderer, f(subtitle()), textX, py + 23, argb(SUBTEXT, fade), false);

        Text badge = badge();
        if (badge != null) {
            int bw = width(textRenderer, badge) + 14;
            int bx = px + PANEL_W - PAD - bw;
            roundRect(ctx, bx, py + 10, bw, 15, 7, argb(ACCENT, 0.18f * fade));
            ctx.drawText(textRenderer, f(badge), bx + 7, py + 14, argb(lerpRgb(ACCENT, TEXT, 0.35f), fade), false);
        }
        hGradient(ctx, px + PAD, py + HEADER_H - 3, PANEL_W - 2 * PAD, 1, ACCENT, ACCENT_2, 0.35f * fade);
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
        if (width(textRenderer, str) > maxW) str = trim(textRenderer, str, maxW - width(textRenderer, "…")) + "…";
        ctx.drawText(textRenderer, f(str), px + (PANEL_W - width(textRenderer, str)) / 2, fy + 9, color, false);
    }

    // ---------------------------------------------------------------- shared widgets

    /** Section heading: small gradient pill marker + label. */
    protected void drawSectionLabel(DrawContext ctx, float fade, int y, Text label) {
        roundRect(ctx, px + PAD, y + 4, 3, 8, 1, argb(ACCENT_2, 0.9f * fade));
        ctx.drawText(textRenderer, f(label.copy().formatted(net.minecraft.util.Formatting.BOLD)), px + PAD + 7, y + 4,
                argb(lerpRgb(ACCENT, TEXT, 0.25f), fade), false);
    }

    /** Each setting sits on its own soft card; hovering lifts it a touch. */
    protected void drawRowBase(DrawContext ctx, float fade, int mx, int my, Rect row, String label, String desc) {
        boolean hover = row.contains(mx, my);
        roundRect(ctx, row.x(), row.y() + 1, row.w(), row.h() - 2, 7, argb(SURFACE, (hover ? 0.07f : 0.035f) * fade));
        if (hover) roundRect(ctx, row.x(), row.y() + 6, 2, row.h() - 12, 1, argb(ACCENT, 0.9f * fade));
        ctx.drawText(textRenderer, f(Text.translatable(label)), px + PAD, row.y() + 5, argb(TEXT, fade), false);
        ctx.drawText(textRenderer, f(Text.translatable(desc)), px + PAD, row.y() + 15, argb(SUBTEXT, 0.9f * fade), false);
    }

    /** Row rect spanning the panel's inner width. */
    protected Rect rowAt(int y) {
        return new Rect(px + 6, y, PANEL_W - 12, ROW_H);
    }

    /** Right-aligned control rect inside a row. */
    protected Rect controlAt(Rect row, int w, int h) {
        return new Rect(px + PANEL_W - PAD - w, row.y() + (ROW_H - h) / 2, w, h);
    }

    protected void drawKeyRow(DrawContext ctx, float fade, int mx, int my, Rect row, Rect box, KeySlot slot) {
        drawRowBase(ctx, fade, mx, my, row, slot.labelKey(), slot.descKey());
        boolean active = listening == slot;
        boolean hover = box.contains(mx, my);

        if (active) {
            float pulse = 0.55f + 0.45f * (float) Math.sin(Util.getMeasuringTimeMs() / 140.0);
            roundRect(ctx, box.x() - 1, box.y() - 1, box.w() + 2, box.h() + 2, (box.h() + 2) / 2, argb(ACCENT_2, pulse * fade));
            roundRect(ctx, box.x(), box.y(), box.w(), box.h(), box.h() / 2, argb(PANEL, fade));
        } else {
            roundRect(ctx, box.x(), box.y(), box.w(), box.h(), box.h() / 2, argb(hover ? ACCENT : SURFACE, (hover ? 0.3f : 0.06f) * fade));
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
        String s = trim(textRenderer, text.getString(), box.w() - 8);
        ctx.drawText(textRenderer, f(Text.literal(s)), box.x() + (box.w() - width(textRenderer, s)) / 2,
                box.y() + 4, color, false);
    }

    /** @param t knob position, 0 = off, 1 = on (animated by the caller) */
    protected void drawSwitch(DrawContext ctx, float fade, Rect s, float t) {
        roundRect(ctx, s.x(), s.y(), s.w(), s.h(), s.h() / 2, argb(TRACK_OFF, fade));
        if (t > 0.01f) {
            roundRectHGradient(ctx, s.x(), s.y(), s.w(), s.h(), s.h() / 2, argb(ACCENT, t * fade), argb(ACCENT_2, t * fade),
                    true, true);
        }
        int knob = s.h() - 4;
        int knobX = s.x() + 2 + Math.round(t * (s.w() - knob - 4));
        roundRect(ctx, knobX, s.y() + 3, knob, knob, knob / 2, argb(0x000000, 0.18f * fade)); // tiny shadow
        roundRect(ctx, knobX, s.y() + 2, knob, knob, knob / 2, argb(lerpRgb(0xC9C5D8, 0xFFFFFF, t), fade));
    }

    protected void drawStepper(DrawContext ctx, float fade, int mx, int my, Rect r, String label, boolean usable) {
        boolean hover = usable && r.contains(mx, my);
        int rad = Math.min(r.w(), r.h()) / 2;
        if (hover) roundRect(ctx, r.x(), r.y(), r.w(), r.h(), rad, argb(ACCENT, 0.45f * fade));
        else roundRect(ctx, r.x(), r.y(), r.w(), r.h(), rad, argb(SURFACE, (usable ? 0.08f : 0.03f) * fade));
        int color = argb(usable ? TEXT : SUBTEXT, (usable ? 1f : 0.5f) * fade);
        ctx.drawText(textRenderer, f(label), r.x() + (r.w() - width(textRenderer, label)) / 2 + 1, r.y() + 4, color, false);
    }

    /** Filled bar with a centered value; {@code t} is the fill fraction 0..1. */
    protected void drawValueBar(DrawContext ctx, float fade, Rect b, float t, Text value) {
        int rad = b.h() / 2;
        roundRect(ctx, b.x(), b.y(), b.w(), b.h(), rad, argb(TRACK_OFF, 0.85f * fade));
        int fill = Math.max(b.h(), Math.round(Math.max(0f, Math.min(1f, t)) * b.w()));
        roundRectHGradient(ctx, b.x(), b.y(), fill, b.h(), rad, argb(ACCENT, 0.55f * fade), argb(ACCENT_2, 0.55f * fade),
                true, true);
        ctx.drawText(textRenderer, f(value), b.x() + (b.w() - width(textRenderer, value)) / 2, b.y() + 4,
                argb(TEXT, fade), true);
    }

    protected static float approach(float current, float target, float dtMs) {
        return current + (target - current) * Math.min(1f, dtMs / 70f);
    }
}
