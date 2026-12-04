package dev.bimbimbambam.client.ui;

import dev.bimbimbambam.client.feature.Theme;
import net.minecraft.client.gui.DrawContext;

/** Shared palette and texture-free drawing helpers for the mod's screens. */
public final class Ui {
    private Ui() {}

    // Palette (RGB; alpha applied at draw time so panels can fade in).
    // ACCENT / ACCENT_2 follow the theme (see applyTheme); the rest are fixed.
    public static int ACCENT = 0x7FD67F;
    public static int ACCENT_2 = 0x4FB3A8;
    public static final int PANEL = 0x14151B;
    public static final int SURFACE = 0xFFFFFF; // drawn at low alpha
    public static final int TEXT = 0xECECF1;
    public static final int SUBTEXT = 0x8B8D98;
    public static final int TRACK_OFF = 0x3A3C46;
    public static final int ON_ACCENT = 0x0F1A12;
    public static final int WARN = 0xFF6B6B;

    /** Points the GUI accent at the theme's accent color; call after the theme changes. */
    public static void applyTheme(Theme.ThemeSettings theme) {
        ACCENT = theme.accent;
        ACCENT_2 = Theme.partner(theme.accent);
    }

    public record Rect(int x, int y, int w, int h) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    /** Rectangle with 2px-cut corners: reads as rounded at GUI scale without textures. */
    public static void roundRect(DrawContext ctx, int x, int y, int w, int h, int color) {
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

    public static void roundRect(DrawContext ctx, Rect r, int color) {
        roundRect(ctx, r.x(), r.y(), r.w(), r.h(), color);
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
