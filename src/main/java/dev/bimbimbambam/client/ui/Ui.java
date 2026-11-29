package dev.bimbimbambam.client.ui;

import net.minecraft.client.gui.DrawContext;

/** Shared palette and texture-free drawing helpers for the mod's screens. */
public final class Ui {
    private Ui() {}

    // Palette (RGB; alpha applied at draw time so panels can fade in).
    public static final int ACCENT = 0x8C7CFF;    // violet
    public static final int ACCENT_2 = 0x5AC8FA;  // cyan, end of accent gradients
    public static final int PANEL = 0x12131A;     // main window
    public static final int SIDEBAR = 0x0C0D12;   // module list column
    public static final int SURFACE = 0xFFFFFF;   // drawn at low alpha for hovers / fields
    public static final int TEXT = 0xEDEEF3;
    public static final int SUBTEXT = 0x868A9E;
    public static final int TRACK_OFF = 0x2C2E3C;
    public static final int ON_ACCENT = 0x16122E;
    public static final int GOOD = 0x5EE3A1;
    public static final int WARN = 0xFF6B81;

    public record Rect(int x, int y, int w, int h) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    /** Rounded rectangle built from horizontal fills; radius shrinks for small rects. */
    public static void roundRect(DrawContext ctx, int x, int y, int w, int h, int radius, int color) {
        if (w <= 0 || h <= 0) return;
        int r = Math.min(radius, Math.min(w, h) / 2);
        if (r <= 0) {
            ctx.fill(x, y, x + w, y + h, color);
            return;
        }
        ctx.fill(x, y + r, x + w, y + h - r, color);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            ctx.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            ctx.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
        }
    }

    public static void roundRect(DrawContext ctx, int x, int y, int w, int h, int color) {
        roundRect(ctx, x, y, w, h, 3, color);
    }

    public static void roundRect(DrawContext ctx, Rect r, int color) {
        roundRect(ctx, r.x(), r.y(), r.w(), r.h(), 3, color);
    }

    /** Soft drop shadow: a few expanding translucent rounded rects. */
    public static void shadow(DrawContext ctx, int x, int y, int w, int h, float alpha) {
        for (int i = 1; i <= 4; i++) {
            roundRect(ctx, x - i, y - i + 2, w + 2 * i, h + 2 * i, 4 + i, argb(0x000000, alpha * 0.09f));
        }
    }

    /** Left-to-right gradient built from 2px vertical slices (DrawContext only has vertical gradients). */
    public static void hGradient(DrawContext ctx, int x, int y, int w, int h, int fromRgb, int toRgb, float alpha) {
        for (int i = 0; i < w; i += 2) {
            float t = w <= 2 ? 0f : i / (float) (w - 2);
            ctx.fill(x + i, y, Math.min(x + i + 2, x + w), y + h, argb(lerpRgb(fromRgb, toRgb, t), alpha));
        }
    }

    public static int argb(int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    public static int lerpRgb(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    public static float easeOut(float t) {
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }
}
