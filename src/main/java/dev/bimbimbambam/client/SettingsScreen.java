package dev.bimbimbambam.client;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/** Right Shift settings panel. Custom-drawn; all hit-testing uses the rects computed in {@link #layout()}. */
public final class SettingsScreen extends Screen {
    // Palette (RGB; alpha applied at draw time so the whole panel can fade in).
    private static final int ACCENT = 0x7FD67F;
    private static final int ACCENT_2 = 0x4FB3A8;
    private static final int PANEL = 0x14151B;
    private static final int SURFACE = 0xFFFFFF;   // drawn at low alpha
    private static final int TEXT = 0xECECF1;
    private static final int SUBTEXT = 0x8B8D98;
    private static final int TRACK_OFF = 0x3A3C46;
    private static final int ON_ACCENT = 0x0F1A12;
    private static final int WARN = 0xFF6B6B;

    private static final int PANEL_W = 300;
    private static final int HEADER_H = 38;
    private static final int ROW_H = 26;
    private static final int ROWS = 6;
    private static final int FOOTER_H = 24;
    private static final int PANEL_H = HEADER_H + ROWS * ROW_H + 8 + FOOTER_H;
    private static final int PAD = 14;

    private static final long FADE_MS = 160;
    /** Ignore menu-key repeat from the press that opened the screen. */
    private static final long CLOSE_GUARD_MS = 300;
    private static final long NOTICE_MS = 2200;

    private enum Binding { MENU, DRAG_HIT, TOGGLE_MODE }

    private record Rect(int x, int y, int w, int h) {
        boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    private final ModSettings settings;
    private final SettingsStore store;
    private final long openedAt = Util.getMeasuringTimeMs();

    private Binding listening;
    private Text notice;
    private long noticeAt;
    private float knobT;
    private long lastFrameMs = openedAt;

    // Layout (recomputed in init(), which also runs on resize).
    private int px, py;
    private Rect rowEnabled, rowMode, rowMenu, rowDrag, rowToggle, rowRadius;
    private Rect switchRect, segWeb, segPull, menuKeyRect, dragKeyRect, toggleKeyRect, minusRect, plusRect, barRect;

    public SettingsScreen(ModSettings settings, SettingsStore store) {
        super(Text.translatable("bimbimbambam.gui.title"));
        this.settings = settings;
        this.store = store;
        this.knobT = settings.enabled ? 1f : 0f;
    }

    @Override
    protected void init() {
        layout();
    }

    private void layout() {
        px = (width - PANEL_W) / 2;
        py = (height - PANEL_H) / 2;
        int rowX = px + 6;
        int rowW = PANEL_W - 12;
        int y = py + HEADER_H;
        int right = px + PANEL_W - PAD;

        rowEnabled = new Rect(rowX, y, rowW, ROW_H);
        switchRect = new Rect(right - 26, y + 7, 26, 12);
        y += ROW_H;

        rowMode = new Rect(rowX, y, rowW, ROW_H);
        segPull = new Rect(right - 62, y + 5, 62, 16);
        segWeb = new Rect(right - 124, y + 5, 62, 16);
        y += ROW_H;

        rowMenu = new Rect(rowX, y, rowW, ROW_H);
        menuKeyRect = new Rect(right - 90, y + 5, 90, 16);
        y += ROW_H;

        rowDrag = new Rect(rowX, y, rowW, ROW_H);
        dragKeyRect = new Rect(right - 90, y + 5, 90, 16);
        y += ROW_H;

        rowToggle = new Rect(rowX, y, rowW, ROW_H);
        toggleKeyRect = new Rect(right - 90, y + 5, 90, 16);
        y += ROW_H;

        rowRadius = new Rect(rowX, y, rowW, ROW_H);
        plusRect = new Rect(right - 16, y + 5, 16, 16);
        barRect = new Rect(right - 16 - 4 - 70, y + 5, 70, 16);
        minusRect = new Rect(barRect.x - 4 - 16, y + 5, 16, 16);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        store.save(settings);
        super.close();
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (listening != null) {
            handleRebind(key);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE
                || (key == settings.menuKey && Util.getMeasuringTimeMs() - openedAt > CLOSE_GUARD_MS)) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    private void handleRebind(int key) {
        Binding target = listening;
        listening = null;
        switch (key) {
            case GLFW.GLFW_KEY_ESCAPE -> { return; }
            case GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_DELETE -> {
                if (target == Binding.MENU) {
                    // Unbinding the menu key would make this screen unreachable.
                    showNotice(Text.translatable("bimbimbambam.gui.notice.menu_required"));
                } else {
                    setKey(target, ModSettings.UNBOUND);
                }
                return;
            }
            default -> { }
        }
        if (!ModSettings.isAssignable(key)) return;

        // Key already used by another binding: swap instead of silently double-binding.
        // The menu key can't end up unbound: if the displaced feature key was unbound, refuse.
        for (Binding other : Binding.values()) {
            if (other == target || getKey(other) != key) continue;
            int displaced = getKey(target);
            if (other == Binding.MENU && displaced == ModSettings.UNBOUND) {
                showNotice(Text.translatable("bimbimbambam.gui.notice.menu_required"));
                return;
            }
            setKey(other, displaced);
            showNotice(Text.translatable("bimbimbambam.gui.notice.swapped"));
        }
        setKey(target, key);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (listening != null) {
            listening = null;
            return true;
        }
        if (click.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseClicked(click, doubled);
        double mx = click.x(), my = click.y();

        if (rowEnabled.contains(mx, my)) {
            settings.enabled = !settings.enabled;
        } else if (segWeb.contains(mx, my)) {
            settings.mode = HitMode.WEB;
        } else if (segPull.contains(mx, my)) {
            settings.mode = HitMode.PULL;
        } else if (menuKeyRect.contains(mx, my)) {
            listening = Binding.MENU;
        } else if (dragKeyRect.contains(mx, my)) {
            listening = Binding.DRAG_HIT;
        } else if (toggleKeyRect.contains(mx, my)) {
            listening = Binding.TOGGLE_MODE;
        } else if (minusRect.contains(mx, my)) {
            stepRadius(-1);
        } else if (plusRect.contains(mx, my)) {
            stepRadius(1);
        } else if (barRect.contains(mx, my)) {
            double t = (mx - barRect.x) / (double) barRect.w;
            int span = ModSettings.MAX_WEB_RADIUS - ModSettings.MIN_WEB_RADIUS;
            settings.webSearchRadius = ModSettings.MIN_WEB_RADIUS + (int) Math.round(t * span);
            settings.sanitize();
        } else {
            return super.mouseClicked(click, doubled);
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (rowRadius.contains(mx, my) && vertical != 0) {
            stepRadius(vertical > 0 ? 1 : -1);
            return true;
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    private void stepRadius(int delta) {
        settings.webSearchRadius += delta;
        settings.sanitize();
    }

    private int getKey(Binding b) {
        return switch (b) {
            case MENU -> settings.menuKey;
            case DRAG_HIT -> settings.dragHitKey;
            case TOGGLE_MODE -> settings.toggleModeKey;
        };
    }

    private void setKey(Binding b, int key) {
        switch (b) {
            case MENU -> settings.menuKey = key;
            case DRAG_HIT -> settings.dragHitKey = key;
            case TOGGLE_MODE -> settings.toggleModeKey = key;
        }
    }

    private Text keyName(int key) {
        return InputUtil.Type.KEYSYM.createFromCode(key).getLocalizedText();
    }

    private void showNotice(Text text) {
        notice = text;
        noticeAt = Util.getMeasuringTimeMs();
    }

    // ---------------------------------------------------------------- render

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        long now = Util.getMeasuringTimeMs();
        float fade = easeOut(Math.min(1f, (now - openedAt) / (float) FADE_MS));
        float dtMs = Math.min(100f, now - lastFrameMs);
        lastFrameMs = now;
        float knobTarget = settings.enabled ? 1f : 0f;
        knobT += (knobTarget - knobT) * Math.min(1f, dtMs / 70f);

        // Slide up a few pixels while fading in. Rects stay at their final position;
        // the offset is gone within FADE_MS, before a click is realistically possible.
        int slide = Math.round((1f - fade) * 8f);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(0f, slide);

        drawPanel(ctx, fade);
        drawHeader(ctx, fade);
        drawEnabledRow(ctx, fade, mouseX, mouseY);
        drawModeRow(ctx, fade, mouseX, mouseY);
        drawKeyRow(ctx, fade, mouseX, mouseY, rowMenu, menuKeyRect, Binding.MENU,
                "bimbimbambam.gui.menu_key", "bimbimbambam.gui.menu_key.desc");
        drawKeyRow(ctx, fade, mouseX, mouseY, rowDrag, dragKeyRect, Binding.DRAG_HIT,
                "bimbimbambam.gui.drag_key", "bimbimbambam.gui.drag_key.desc");
        drawKeyRow(ctx, fade, mouseX, mouseY, rowToggle, toggleKeyRect, Binding.TOGGLE_MODE,
                "bimbimbambam.gui.toggle_key", "bimbimbambam.gui.toggle_key.desc");
        drawRadiusRow(ctx, fade, mouseX, mouseY);
        drawFooter(ctx, fade, now);

        ctx.getMatrices().popMatrix();
        super.render(ctx, mouseX, mouseY, delta);
    }

    private void drawPanel(DrawContext ctx, float fade) {
        // Soft drop shadow, then body, then a hairline border.
        roundRect(ctx, px - 3, py - 1, PANEL_W + 6, PANEL_H + 6, argb(0x000000, 0.35f * fade));
        roundRect(ctx, px - 1, py - 1, PANEL_W + 2, PANEL_H + 2, argb(SURFACE, 0.10f * fade));
        roundRect(ctx, px, py, PANEL_W, PANEL_H, argb(PANEL, 0.94f * fade));
        // Faint top glow behind the header.
        ctx.fillGradient(px + 2, py + 2, px + PANEL_W - 2, py + HEADER_H,
                argb(ACCENT, 0.10f * fade), argb(ACCENT, 0f));
    }

    private void drawHeader(DrawContext ctx, float fade) {
        hGradient(ctx, px + 2, py, PANEL_W - 4, 2, ACCENT, ACCENT_2, fade);

        ctx.drawText(textRenderer, Text.literal("bimbimbambam"), px + PAD, py + 10, argb(ACCENT, fade), true);
        ctx.drawText(textRenderer, Text.translatable("bimbimbambam.gui.subtitle"),
                px + PAD, py + 22, argb(SUBTEXT, fade), false);

        // Current-mode badge, top right.
        Text badge = Text.translatable(settings.mode.translationKey());
        int bw = textRenderer.getWidth(badge) + 12;
        int bx = px + PANEL_W - PAD - bw;
        roundRect(ctx, bx, py + 11, bw, 14, argb(ACCENT, 0.16f * fade));
        ctx.drawText(textRenderer, badge, bx + 6, py + 14, argb(ACCENT, fade), false);

        ctx.fill(px + PAD, py + HEADER_H - 3, px + PANEL_W - PAD, py + HEADER_H - 2, argb(SURFACE, 0.06f * fade));
    }

    private void drawRowBase(DrawContext ctx, float fade, int mx, int my, Rect row, String label, String desc) {
        if (row.contains(mx, my)) roundRect(ctx, row.x, row.y + 1, row.w, row.h - 2, argb(SURFACE, 0.04f * fade));
        ctx.drawText(textRenderer, Text.translatable(label), px + PAD, row.y + 5, argb(TEXT, fade), false);
        ctx.drawText(textRenderer, Text.translatable(desc), px + PAD, row.y + 15, argb(SUBTEXT, 0.85f * fade), false);
    }

    private void drawEnabledRow(DrawContext ctx, float fade, int mx, int my) {
        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.enabled.desc");
        Rect s = switchRect;
        int track = lerpRgb(TRACK_OFF, ACCENT, knobT);
        roundRect(ctx, s.x, s.y, s.w, s.h, argb(track, fade));
        int knobX = s.x + 1 + Math.round(knobT * (s.w - 12));
        roundRect(ctx, knobX, s.y + 1, 10, 10, argb(0xFFFFFF, fade));
    }

    private void drawModeRow(DrawContext ctx, float fade, int mx, int my) {
        drawRowBase(ctx, fade, mx, my, rowMode, "bimbimbambam.gui.mode", "bimbimbambam.gui.mode.desc");
        roundRect(ctx, segWeb.x - 1, segWeb.y - 1, segWeb.w + segPull.w + 2, segWeb.h + 2, argb(SURFACE, 0.08f * fade));
        drawSegment(ctx, fade, mx, my, segWeb, "bimbimbambam.gui.mode.web", settings.mode == HitMode.WEB);
        drawSegment(ctx, fade, mx, my, segPull, "bimbimbambam.gui.mode.pull", settings.mode == HitMode.PULL);
    }

    private void drawSegment(DrawContext ctx, float fade, int mx, int my, Rect r, String key, boolean selected) {
        if (selected) {
            roundRect(ctx, r.x, r.y, r.w, r.h, argb(ACCENT, fade));
        } else if (r.contains(mx, my)) {
            roundRect(ctx, r.x, r.y, r.w, r.h, argb(SURFACE, 0.10f * fade));
        }
        Text t = Text.translatable(key);
        int color = selected ? argb(ON_ACCENT, fade) : argb(TEXT, 0.8f * fade);
        ctx.drawText(textRenderer, t, r.x + (r.w - textRenderer.getWidth(t)) / 2, r.y + 4, color, false);
    }

    private void drawKeyRow(DrawContext ctx, float fade, int mx, int my, Rect row, Rect box,
                            Binding binding, String label, String desc) {
        drawRowBase(ctx, fade, mx, my, row, label, desc);
        boolean active = listening == binding;
        boolean hover = box.contains(mx, my);

        if (active) {
            float pulse = 0.55f + 0.45f * (float) Math.sin(Util.getMeasuringTimeMs() / 140.0);
            roundRect(ctx, box.x - 1, box.y - 1, box.w + 2, box.h + 2, argb(ACCENT, pulse * fade));
            roundRect(ctx, box.x, box.y, box.w, box.h, argb(PANEL, fade));
        } else {
            roundRect(ctx, box.x, box.y, box.w, box.h, argb(SURFACE, (hover ? 0.16f : 0.08f) * fade));
        }

        Text text;
        int color;
        if (active) {
            text = Text.translatable("bimbimbambam.gui.press_key");
            color = argb(ACCENT, fade);
        } else if (getKey(binding) == ModSettings.UNBOUND) {
            text = Text.translatable("bimbimbambam.gui.unbound");
            color = argb(SUBTEXT, fade);
        } else {
            text = keyName(getKey(binding));
            color = argb(TEXT, fade);
        }
        String s = textRenderer.trimToWidth(text.getString(), box.w - 8);
        ctx.drawText(textRenderer, Text.literal(s), box.x + (box.w - textRenderer.getWidth(s)) / 2, box.y + 4, color, false);
    }

    private void drawRadiusRow(DrawContext ctx, float fade, int mx, int my) {
        drawRowBase(ctx, fade, mx, my, rowRadius, "bimbimbambam.gui.radius", "bimbimbambam.gui.radius.desc");
        drawStepButton(ctx, fade, mx, my, minusRect, "-", settings.webSearchRadius > ModSettings.MIN_WEB_RADIUS);
        drawStepButton(ctx, fade, mx, my, plusRect, "+", settings.webSearchRadius < ModSettings.MAX_WEB_RADIUS);

        Rect b = barRect;
        roundRect(ctx, b.x, b.y, b.w, b.h, argb(SURFACE, 0.08f * fade));
        float t = (settings.webSearchRadius - ModSettings.MIN_WEB_RADIUS)
                / (float) (ModSettings.MAX_WEB_RADIUS - ModSettings.MIN_WEB_RADIUS);
        int fillW = Math.max(4, Math.round(t * b.w));
        hGradient(ctx, b.x, b.y, fillW, b.h, ACCENT_2, ACCENT, 0.45f * fade);
        Text value = Text.translatable("bimbimbambam.gui.radius.value", settings.webSearchRadius);
        ctx.drawText(textRenderer, value, b.x + (b.w - textRenderer.getWidth(value)) / 2, b.y + 4, argb(TEXT, fade), true);
    }

    private void drawStepButton(DrawContext ctx, float fade, int mx, int my, Rect r, String label, boolean usable) {
        float bg = !usable ? 0.04f : r.contains(mx, my) ? 0.18f : 0.08f;
        roundRect(ctx, r.x, r.y, r.w, r.h, argb(SURFACE, bg * fade));
        int color = argb(usable ? TEXT : SUBTEXT, (usable ? 1f : 0.5f) * fade);
        ctx.drawText(textRenderer, label, r.x + (r.w - textRenderer.getWidth(label)) / 2 + 1, r.y + 4, color, false);
    }

    private void drawFooter(DrawContext ctx, float fade, long now) {
        int fy = py + PANEL_H - FOOTER_H;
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
            line = Text.translatable("bimbimbambam.gui.hint", keyName(settings.menuKey));
            color = argb(SUBTEXT, fade);
        }
        ctx.drawText(textRenderer, line, px + (PANEL_W - textRenderer.getWidth(line)) / 2, fy + 9, color, false);
    }

    // ---------------------------------------------------------------- drawing helpers

    /** Rectangle with 2px-cut corners: reads as rounded at GUI scale without textures. */
    private static void roundRect(DrawContext ctx, int x, int y, int w, int h, int color) {
        if (w < 4 || h < 4) {
            ctx.fill(x, y, x + w, y + h, color);
            return;
        }
        ctx.fill(x + 2, y, x + w - 2, y + h, color);
        ctx.fill(x + 1, y + 1, x + 2, y + h - 1, color);
        ctx.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, color);
        ctx.fill(x, y + 2, x + 1, y + h - 2, color);
        ctx.fill(x + w - 1, y + 2, x + w, y + h - 2, color);
    }

    /** Left-to-right gradient built from 2px vertical slices (DrawContext only has vertical gradients). */
    private static void hGradient(DrawContext ctx, int x, int y, int w, int h, int fromRgb, int toRgb, float alpha) {
        for (int i = 0; i < w; i += 2) {
            float t = w <= 2 ? 0f : i / (float) (w - 2);
            ctx.fill(x + i, y, Math.min(x + i + 2, x + w), y + h, argb(lerpRgb(fromRgb, toRgb, t), alpha));
        }
    }

    private static int argb(int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    private static int lerpRgb(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static float easeOut(float t) {
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }
}
