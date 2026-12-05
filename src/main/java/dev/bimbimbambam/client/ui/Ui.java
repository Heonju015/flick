package dev.bimbimbambam.client.ui;

import dev.bimbimbambam.client.feature.Theme;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Shared palette and texture-free drawing helpers for the mod's screens. */
public final class Ui {
    private Ui() {}

    // Palette (RGB; alpha applied at draw time so panels can fade in).
    // ACCENT / ACCENT_2 follow the theme (see applyTheme); the rest are fixed.
    public static int ACCENT = Theme.DEFAULT_ACCENT;
    public static int ACCENT_2 = Theme.partner(Theme.DEFAULT_ACCENT);
    /** Deep indigo, drawn translucent so the game shows through. */
    public static final int PANEL = 0x0D0C1A;
    /** Sidebar / raised surfaces, a step lighter than PANEL. */
    public static final int PANEL_2 = 0x1A1830;
    public static final int SURFACE = 0xFFFFFF; // drawn at low alpha
    public static final int TEXT = 0xF5F3FF;
    public static final int SUBTEXT = 0x9C98C0;
    public static final int TRACK_OFF = 0x332F52;
    public static final int ON_ACCENT = 0x120B24;
    public static final int WARN = 0xFF6B8B;
    /** Window / panel opacity: dark but see-through. */
    public static final float GLASS = 0.72f;

    /** Points the GUI accent at the theme's accent color; call after the theme changes. */
    public static void applyTheme(Theme.ThemeSettings theme) {
        ACCENT = theme.accent;
        ACCENT_2 = Theme.partner(theme.accent);
        customFont = theme.customFont;
    }

    // ------------------------------------------------------------ font

    /** Pretendard (SIL OFL 1.1), falling back to the vanilla font for missing glyphs. */
    public static final StyleSpriteSource FONT = new StyleSpriteSource.Font(Identifier.of("bimbimbambam", "ui"));
    public static boolean customFont = true;

    /**
     * The same font rasterised at 1-8 screen pixels per GUI pixel (font/ui_N.json). Drawing a glyph with
     * as many texels as screen pixels keeps every stroke sharp; one fixed atlas drawn at another scale
     * blurs or drops thin lines.
     */
    private static final StyleSpriteSource[] SCALED = new StyleSpriteSource[9];

    static {
        for (int k = 1; k <= 8; k++) SCALED[k] = new StyleSpriteSource.Font(Identifier.of("bimbimbambam", "ui_" + k));
    }

    private static StyleSpriteSource font() {
        net.minecraft.client.MinecraftClient client = net.minecraft.client.MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) return FONT;
        int k = (int) Math.round(client.getWindow().getScaleFactor());
        return SCALED[Math.max(1, Math.min(8, k))];
    }

    public static Text styled(String s) {
        return styled(Text.literal(s));
    }

    public static Text styled(Text t) {
        if (!customFont) return t;
        StyleSpriteSource f = font();
        return t.copy().styled(st -> st.withFont(f));
    }

    public static void uiText(DrawContext ctx, TextRenderer tr, String s, int x, int y, int color, boolean shadow) {
        ctx.drawText(tr, styled(s), x, y, color, shadow);
    }

    public static void uiText(DrawContext ctx, TextRenderer tr, Text t, int x, int y, int color, boolean shadow) {
        ctx.drawText(tr, styled(t), x, y, color, shadow);
    }

    public static int uiWidth(TextRenderer tr, String s) {
        return tr.getWidth(styled(s));
    }

    public static int uiWidth(TextRenderer tr, Text t) {
        return tr.getWidth(styled(t));
    }

    /** Longest prefix of {@code s} that fits in {@code w} pixels in the UI font. */
    public static String uiTrim(TextRenderer tr, String s, int w) {
        if (uiWidth(tr, s) <= w) return s;
        int lo = 0, hi = s.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (uiWidth(tr, s.substring(0, mid)) <= w) lo = mid;
            else hi = mid - 1;
        }
        return s.substring(0, lo);
    }

    public record Rect(int x, int y, int w, int h) {
        public boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }

        public Rect inset(int d) {
            return new Rect(x + d, y + d, w - 2 * d, h - 2 * d);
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

    /**
     * Rounded rectangle with corner radius {@code r}, built from non-overlapping horizontal spans
     * so translucent colors stay even.
     */
    public static void round(DrawContext ctx, int x, int y, int w, int h, int r, int color) {
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 1) {
            roundRect(ctx, x, y, w, h, color);
            return;
        }
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = (int) Math.round(r - Math.sqrt(r * r - dy * dy));
            ctx.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            ctx.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
        }
        ctx.fill(x, y + r, x + w, y + h - r, color);
    }

    public static void round(DrawContext ctx, Rect b, int r, int color) {
        round(ctx, b.x(), b.y(), b.w(), b.h(), r, color);
    }

    /** Soft drop shadow: a few expanding, fading rounded rects. */
    public static void shadow(DrawContext ctx, Rect b, int r, float alpha) {
        for (int i = 6; i >= 1; i--) {
            round(ctx, b.x() - i, b.y() - i + 2, b.w() + 2 * i, b.h() + 2 * i, r + i, argb(0x000000, alpha * 0.07f));
        }
    }

    /** 1px rounded outline from a left-to-right gradient. */
    public static void outline(DrawContext ctx, Rect b, int fromRgb, int toRgb, float alpha) {
        hGradient(ctx, b.x() + 2, b.y(), b.w() - 4, 1, fromRgb, toRgb, alpha);
        hGradient(ctx, b.x() + 2, b.y() + b.h() - 1, b.w() - 4, 1, fromRgb, toRgb, alpha);
        ctx.fill(b.x(), b.y() + 2, b.x() + 1, b.y() + b.h() - 2, argb(fromRgb, alpha));
        ctx.fill(b.x() + b.w() - 1, b.y() + 2, b.x() + b.w(), b.y() + b.h() - 2, argb(toRgb, alpha));
        ctx.fill(b.x() + 1, b.y() + 1, b.x() + 2, b.y() + 2, argb(fromRgb, alpha));
        ctx.fill(b.x() + b.w() - 2, b.y() + 1, b.x() + b.w() - 1, b.y() + 2, argb(toRgb, alpha));
        ctx.fill(b.x() + 1, b.y() + b.h() - 2, b.x() + 2, b.y() + b.h() - 1, argb(fromRgb, alpha));
        ctx.fill(b.x() + b.w() - 2, b.y() + b.h() - 2, b.x() + b.w() - 1, b.y() + b.h() - 1, argb(toRgb, alpha));
    }

    /** Left-to-right gradient built from 1px vertical slices (DrawContext only has vertical gradients). */
    public static void hGradient(DrawContext ctx, int x, int y, int w, int h, int fromRgb, int toRgb, float alpha) {
        for (int i = 0; i < w; i++) {
            float t = w <= 1 ? 0f : i / (float) (w - 1);
            ctx.fill(x + i, y, x + i + 1, y + h, argb(lerpRgb(fromRgb, toRgb, t), alpha));
        }
    }

    /** Pill switch; {@code t} 0 = off, 1 = on (animated by the caller). */
    public static void toggle(DrawContext ctx, Rect s, float t, float alpha) {
        int r = s.h() / 2;
        round(ctx, s, r, argb(lerpRgb(TRACK_OFF, ACCENT, t), alpha));
        if (t > 0.02f) hGradient(ctx, s.x() + r, s.y() + 1, Math.round((s.w() - 2 * r) * t), 1, 0xFFFFFF, 0xFFFFFF, 0.25f * t * alpha);
        int k = s.h() - 4;
        int kx = s.x() + 2 + Math.round(t * (s.w() - k - 4));
        round(ctx, kx, s.y() + 2, k, k, k / 2, argb(lerpRgb(0xC8CAD2, 0xFFFFFF, t), alpha));
    }

    // ------------------------------------------------------------ pixel icons

    /** 8x8 icons, '#' = pixel. */
    public enum Icon {
        COMBAT(".......#", "......#.", ".....#..", "#...#...", ".#.#....", "..#.....", ".#.#....", "#...#..."),
        MOVEMENT("....#...", ".....#..", "######.#", ".....#..", "....#...", ".#......", "#.#.....", "...#...."),
        HUD("########", "#......#", "#.##...#", "#.##...#", "#......#", "#...##.#", "#......#", "########"),
        VISUAL("........", "..####..", ".#....#.", "#..##..#", "#..##..#", ".#....#.", "..####..", "........"),
        UTILITY("....##..", "...##...", "..##....", ".######.", "....##..", "...##...", "..##....", ".##....."),
        CLIENT("...##...", ".#.##.#.", "..####..", "###..###", "###..###", "..####..", ".#.##.#.", "...##..."),
        SEARCH(".####...", "#....#..", "#....#..", "#....#..", ".####...", ".....#..", "......#.", ".......#"),
        DOTS("........", "........", "........", "##.##.##", "##.##.##", "........", "........", "........"),
        BACK("....#...", "...#....", "..#.....", ".#######", "..#.....", "...#....", "....#...", "........"),
        MOVE("...#....", "..###...", "...#....", "#..#..#.", "#######.", "#..#..#.", "...#....", "..###...");

        private final String[] rows;

        Icon(String... rows) {
            this.rows = rows;
        }
    }

    public static void icon(DrawContext ctx, Icon icon, int x, int y, int color) {
        for (int row = 0; row < 8; row++) {
            String line = icon.rows[row];
            int start = -1;
            for (int col = 0; col <= 8; col++) {
                boolean on = col < 8 && line.charAt(col) == '#';
                if (on && start < 0) start = col;
                if (!on && start >= 0) {
                    ctx.fill(x + start, y + row, x + col, y + row + 1, color);
                    start = -1;
                }
            }
        }
    }

    // ------------------------------------------------------------ color / easing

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
