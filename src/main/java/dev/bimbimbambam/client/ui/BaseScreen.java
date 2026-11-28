package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.HashMap;
import java.util.Map;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

/**
 * Panel chrome shared by every mod screen: fade-in, header (with Back when there is a parent),
 * footer hint/notice line, key-binding fields, scrolling, and navigation.
 *
 * ESC goes back one level; the menu key closes everything. Settings are saved on every exit.
 *
 * Text: every string goes through {@link #label}/{@link #width}, which apply the mod's smooth
 * TTF font ({@code assets/bimbimbambam/font/smooth.json}) when {@link ModSettings#smoothFont} is on.
 * Glyphs the font lacks fall back to the vanilla font.
 *
 * Scrolling: when the content is taller than the window allows, the panel is capped to the
 * window, the content is clipped, and the wheel scrolls it (unless a hovered control uses the
 * wheel itself, like a value bar).
 */
public abstract class BaseScreen extends Screen {
    protected static final int PANEL_W = 320;
    protected static final int HEADER_H = 40;
    protected static final int ROW_H = 28;
    protected static final int FOOTER_H = 24;
    protected static final int PAD = 14;

    /** Width kept free for a row's control when nothing was registered for that row. */
    private static final int DEFAULT_CONTROL_W = 124;
    /** Gap between the panel and the window edge when the panel has to be capped. */
    private static final int SCREEN_MARGIN = 10;
    private static final int SCROLL_STEP = 24;
    private static final long FADE_MS = 160;
    /** Ignore menu-key repeat from the press that opened the GUI. */
    private static final long CLOSE_GUARD_MS = 300;
    private static final long NOTICE_MS = 2200;

    private static final StyleSpriteSource SMOOTH_FONT =
            new StyleSpriteSource.Font(Identifier.of("bimbimbambam", "smooth"));

    protected final Screen parent;
    protected final ModSettings root;
    protected final SettingsStore store;

    private final long openedAt = Util.getMeasuringTimeMs();
    private long lastFrameMs = openedAt;
    private Text notice;
    private long noticeAt;
    private KeySlot listening;
    private Rect backRect;
    /** Left edge of the leftmost control in each row (keyed by row y), so descriptions stop before it. */
    private final Map<Integer, Integer> controlLeft = new HashMap<>();

    protected int px, py, panelH;
    /** Visible content area: y of its top and its height. */
    private int contentTop, viewH;
    private int scroll, maxScroll;

    protected BaseScreen(Text title, Screen parent, ModSettings root, SettingsStore store) {
        super(title);
        this.parent = parent;
        this.root = root;
        this.store = store;
    }

    // ---------------------------------------------------------------- subclass hooks

    /** Full height of the content area between header and footer (before any scrolling). */
    protected abstract int contentHeight();

    /** Lay out content rects; {@code top} is the first y below the header, already scrolled. */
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
        int maxView = Math.max(ROW_H, height - 2 * SCREEN_MARGIN - HEADER_H - FOOTER_H);
        viewH = Math.min(full, maxView);
        maxScroll = full - viewH;
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        panelH = HEADER_H + viewH + FOOTER_H;
        px = (width - PANEL_W) / 2;
        py = (height - panelH) / 2;
        contentTop = py + HEADER_H;
        backRect = parent != null ? new Rect(px + PAD - 4, py + 10, 14, 22) : null;
        relayout();
    }

    private void relayout() {
        controlLeft.clear();
        layoutContent(contentTop - scroll);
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
        else super.close();
    }

    protected void closeAll() {
        store.save(root);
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
        // Rows scrolled out of view sit under the header/footer; they must not take clicks.
        if (inContentView(mx, my) && clickContent(mx, my, click.button())) return true;
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (vertical == 0) return super.mouseScrolled(mx, my, horizontal, vertical);
        if (inContentView(mx, my) && scrollContent(mx, my, vertical)) return true;
        if (maxScroll > 0) {
            int next = Math.max(0, Math.min(maxScroll, scroll - (int) Math.signum(vertical) * SCROLL_STEP));
            if (next != scroll) {
                scroll = next;
                relayout();
            }
            return true;
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    private boolean inContentView(double mx, double my) {
        return mx >= px && mx < px + PANEL_W && my >= contentTop && my < contentTop + viewH;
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

    // ---------------------------------------------------------------- text

    /** {@code text} in the GUI font (smooth TTF when enabled). */
    protected Text styled(Text text) {
        return root.smoothFont ? text.copy().styled(s -> s.withFont(SMOOTH_FONT)) : text;
    }

    protected int width(Text text) {
        return textRenderer.getWidth(styled(text));
    }

    protected int width(String text) {
        return width(Text.literal(text));
    }

    /** Draws {@code text} in the GUI font. Shadows are skipped for the smooth font: it reads cleaner flat. */
    protected void label(DrawContext ctx, Text text, int x, int y, int color, boolean shadow) {
        ctx.drawText(textRenderer, styled(text), x, y, color, shadow && !root.smoothFont);
    }

    protected void label(DrawContext ctx, String text, int x, int y, int color, boolean shadow) {
        label(ctx, Text.literal(text), x, y, color, shadow);
    }

    /** {@code text}, cut with an ellipsis if wider than {@code maxW}. */
    protected Text fit(Text text, int maxW) {
        if (width(text) <= maxW) return text;
        int ellipsis = width("…");
        StringVisitable cut = textRenderer.trimToWidth(styled(text), Math.max(0, maxW - ellipsis));
        return Text.literal(cut.getString() + "…");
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

        // Hover only counts inside the visible content, so clipped rows don't light up.
        boolean mouseInView = inContentView(mouseX, mouseY);
        int cmx = mouseInView ? mouseX : Integer.MIN_VALUE;
        int cmy = mouseInView ? mouseY : Integer.MIN_VALUE;
        ctx.enableScissor(px, contentTop, px + PANEL_W, contentTop + viewH);
        drawContent(ctx, fade, cmx, cmy, dtMs);
        ctx.disableScissor();
        drawScrollbar(ctx, fade);

        drawFooter(ctx, fade, now);

        ctx.getMatrices().popMatrix();
        super.render(ctx, mouseX, mouseY, delta);
    }

    private void drawPanel(DrawContext ctx, float fade) {
        roundRect(ctx, px - 3, py - 1, PANEL_W + 6, panelH + 6, argb(0x000000, 0.40f * fade));
        roundRect(ctx, px - 1, py - 1, PANEL_W + 2, panelH + 2, argb(SURFACE, 0.12f * fade));
        roundRect(ctx, px, py, PANEL_W, panelH, argb(PANEL, 0.97f * fade));
        ctx.fillGradient(px + 2, py + 2, px + PANEL_W - 2, py + HEADER_H,
                argb(ACCENT, 0.10f * fade), argb(ACCENT, 0f));
    }

    private void drawHeader(DrawContext ctx, float fade, int mx, int my) {
        hGradient(ctx, px + 2, py, PANEL_W - 4, 2, ACCENT, ACCENT_2, fade);

        int textX = px + PAD;
        if (backRect != null) {
            boolean hover = backRect.contains(mx, my);
            if (hover) roundRect(ctx, backRect, argb(SURFACE, 0.10f * fade));
            label(ctx, "‹", backRect.x() + 4, backRect.y() + 7, argb(hover ? ACCENT : SUBTEXT, fade), false);
            textX += 14;
        }

        Text badge = badge();
        int badgeW = badge == null ? 0 : width(badge) + 12;
        int titleMaxW = px + PANEL_W - PAD - textX - (badgeW > 0 ? badgeW + 8 : 0);
        label(ctx, fit(title, titleMaxW), textX, py + 10, argb(ACCENT, fade), true);
        label(ctx, fit(subtitle(), titleMaxW), textX, py + 23, argb(SUBTEXT, fade), false);

        if (badge != null) {
            int bx = px + PANEL_W - PAD - badgeW;
            roundRect(ctx, bx, py + 12, badgeW, 14, argb(ACCENT, 0.16f * fade));
            label(ctx, badge, bx + 6, py + 15, argb(ACCENT, fade), false);
        }
        ctx.fill(px + PAD, py + HEADER_H - 3, px + PANEL_W - PAD, py + HEADER_H - 2, argb(SURFACE, 0.07f * fade));
    }

    private void drawScrollbar(DrawContext ctx, float fade) {
        if (maxScroll <= 0) return;
        // Fade the clipped edges so a cut-off row reads as "more this way".
        int edge = 10;
        if (scroll > 0) {
            ctx.fillGradient(px + 2, contentTop, px + PANEL_W - 2, contentTop + edge, argb(PANEL, 0.97f * fade), argb(PANEL, 0f));
        }
        if (scroll < maxScroll) {
            int bottom = contentTop + viewH;
            ctx.fillGradient(px + 2, bottom - edge, px + PANEL_W - 2, bottom, argb(PANEL, 0f), argb(PANEL, 0.97f * fade));
        }
        int trackX = px + PANEL_W - 5;
        int thumbH = Math.max(16, viewH * viewH / (viewH + maxScroll));
        int thumbY = contentTop + Math.round((viewH - thumbH) * (scroll / (float) maxScroll));
        ctx.fill(trackX, contentTop, trackX + 2, contentTop + viewH, argb(SURFACE, 0.06f * fade));
        ctx.fill(trackX, thumbY, trackX + 2, thumbY + thumbH, argb(ACCENT, 0.7f * fade));
    }

    private void drawFooter(DrawContext ctx, float fade, long now) {
        int fy = py + panelH - FOOTER_H;
        ctx.fill(px + PAD, fy, px + PANEL_W - PAD, fy + 1, argb(SURFACE, 0.07f * fade));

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
        Text shown = fit(line, PANEL_W - 2 * PAD);
        label(ctx, shown, px + (PANEL_W - width(shown)) / 2, fy + 9, color, false);
    }

    // ---------------------------------------------------------------- shared widgets

    protected void drawSectionLabel(DrawContext ctx, float fade, int y, Text label) {
        label(ctx, label, px + PAD, y + 4, argb(ACCENT_2, 0.95f * fade), false);
    }

    /** Row label and description; the description is cut before the row's control. */
    protected void drawRowBase(DrawContext ctx, float fade, int mx, int my, Rect row, String label, String desc) {
        if (row.contains(mx, my)) roundRect(ctx, row.x(), row.y() + 1, row.w(), row.h() - 2, argb(SURFACE, 0.06f * fade));
        int maxW = controlLeft.getOrDefault(row.y(), px + PANEL_W - PAD - DEFAULT_CONTROL_W) - 8 - (px + PAD);
        label(ctx, fit(Text.translatable(label), maxW), px + PAD, row.y() + 5, argb(TEXT, fade), false);
        label(ctx, fit(Text.translatable(desc), maxW), px + PAD, row.y() + 16, argb(SUBTEXT, fade), false);
    }

    /** Row rect spanning the panel's inner width. */
    protected Rect rowAt(int y) {
        return new Rect(px + 6, y, PANEL_W - 12, ROW_H);
    }

    /** Right-aligned control rect inside a row; also reserves its width from the row's text. */
    protected Rect controlAt(Rect row, int w, int h) {
        Rect r = new Rect(px + PANEL_W - PAD - w, row.y() + (ROW_H - h) / 2, w, h);
        claim(row, r);
        return r;
    }

    /** Reserves {@code control}'s horizontal span in {@code row}, for controls placed beside controlAt ones. */
    protected void claim(Rect row, Rect control) {
        controlLeft.merge(row.y(), control.x(), Math::min);
    }

    protected void drawKeyRow(DrawContext ctx, float fade, int mx, int my, Rect row, Rect box, KeySlot slot) {
        drawRowBase(ctx, fade, mx, my, row, slot.labelKey(), slot.descKey());
        boolean active = listening == slot;
        boolean hover = box.contains(mx, my);

        if (active) {
            float pulse = 0.55f + 0.45f * (float) Math.sin(Util.getMeasuringTimeMs() / 140.0);
            roundRect(ctx, box.x() - 1, box.y() - 1, box.w() + 2, box.h() + 2, argb(ACCENT, pulse * fade));
            roundRect(ctx, box, argb(PANEL, fade));
        } else {
            roundRect(ctx, box, argb(SURFACE, (hover ? 0.16f : 0.08f) * fade));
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
        Text shown = fit(text, box.w() - 8);
        label(ctx, shown, box.x() + (box.w() - width(shown)) / 2, box.y() + 4, color, false);
    }

    /** @param t knob position, 0 = off, 1 = on (animated by the caller) */
    protected void drawSwitch(DrawContext ctx, float fade, Rect s, float t) {
        roundRect(ctx, s, argb(lerpRgb(TRACK_OFF, ACCENT, t), fade));
        int knobX = s.x() + 1 + Math.round(t * (s.w() - 12));
        roundRect(ctx, knobX, s.y() + 1, 10, 10, argb(0xFFFFFF, fade));
    }

    /** Value bar: gradient fill to {@code t} (0..1) with the value centered on it. */
    protected void drawValueBar(DrawContext ctx, float fade, Rect b, float t, Text value) {
        roundRect(ctx, b, argb(SURFACE, 0.08f * fade));
        hGradient(ctx, b.x(), b.y(), Math.max(4, Math.round(t * b.w())), b.h(), ACCENT_2, ACCENT, 0.45f * fade);
        label(ctx, value, b.x() + (b.w() - width(value)) / 2, b.y() + 4, argb(TEXT, fade), true);
    }

    /** Small +/- button; dimmed when {@code usable} is false. */
    protected void drawStepper(DrawContext ctx, float fade, int mx, int my, Rect r, String label, boolean usable) {
        float bg = !usable ? 0.04f : r.contains(mx, my) ? 0.18f : 0.08f;
        roundRect(ctx, r, argb(SURFACE, bg * fade));
        int color = argb(usable ? TEXT : SUBTEXT, (usable ? 1f : 0.5f) * fade);
        label(ctx, label, r.x() + (r.w() - width(label)) / 2 + 1, r.y() + 4, color, false);
    }

    /** One option of a segmented control: accent fill when selected. */
    protected void drawSegment(DrawContext ctx, float fade, int mx, int my, Rect r, Text text, boolean selected) {
        if (selected) {
            roundRect(ctx, r, argb(ACCENT, fade));
        } else if (r.contains(mx, my)) {
            roundRect(ctx, r, argb(SURFACE, 0.10f * fade));
        }
        int color = selected ? argb(ON_ACCENT, fade) : argb(TEXT, 0.85f * fade);
        Text shown = fit(text, r.w() - 4);
        label(ctx, shown, r.x() + (r.w() - width(shown)) / 2, r.y() + 4, color, false);
    }

    protected static float approach(float current, float target, float dtMs) {
        return current + (target - current) * Math.min(1f, dtMs / 70f);
    }
}
