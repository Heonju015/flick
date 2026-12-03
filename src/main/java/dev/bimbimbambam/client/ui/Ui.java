package dev.bimbimbambam.client.ui;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** Shared palette and texture-free drawing helpers for the mod's screens. */
public final class Ui {
    private Ui() {}

    // Palette (RGB; alpha applied at draw time so panels can fade in). Set by UiTheme.apply().
    public static int ACCENT = 0xB8A4FF;    // lavender
    public static int ACCENT_2 = 0xFFA6C9;  // sakura pink, end of accent gradients
    public static int PANEL = 0x18161F;     // panel / window body
    public static int SIDEBAR = 0x110F17;   // headers and title bars
    public static int SURFACE = 0xFFFFFF;   // drawn at low alpha for hovers / fields / hairlines
    public static int TEXT = 0xF5F2FB;
    public static int SUBTEXT = 0x9A95B0;
    public static int TRACK_OFF = 0x34304A;
    public static int ON_ACCENT = 0x1E1630;
    public static int GOOD = 0x8FE3C1;      // mint
    public static int WARN = 0xFF8FA3;

    /**
     * Jua (rounded, assets/bimbimbambam/font/smooth.json); glyphs it lacks come from Pretendard Medium,
     * then the vanilla font.
     */
    /**
     * The smooth font rasterised at 1-8 screen pixels per GUI pixel (font/smooth_N.json). Drawing a glyph
     * with exactly as many texels as screen pixels keeps every stroke; a fixed 4x atlas drawn at 2x / 3x
     * (nearest filtering) drops rows and looks broken.
     */
    private static final StyleSpriteSource[] SMOOTH_FONTS = new StyleSpriteSource[9];

    static {
        for (int k = 1; k <= 8; k++) SMOOTH_FONTS[k] = new StyleSpriteSource.Font(Identifier.of("bimbimbambam", "smooth_" + k));
    }

    /** Set by the menu each frame from {@code ModSettings.smoothFont}. */
    public static volatile boolean smoothFont = true;
    /** Extra scale applied around GUI drawing (the click GUI's menu size); 1 elsewhere. */
    public static float extraScale = 1f;

    /** Screen pixels per GUI pixel for text drawn at {@code mul} times normal size, 1-8. */
    public static int pixelsPer(float mul) {
        double g = 2;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client != null && client.getWindow() != null) g = client.getWindow().getScaleFactor();
        return (int) Math.max(1, Math.min(8, Math.round(g * extraScale * mul)));
    }

    /** Text in the GUI font. */
    public static Text f(Text text) {
        return fAt(text, 1f);
    }

    /** Text in the GUI font, for drawing at {@code mul} times normal size (e.g. 2 for a 2x heading). */
    public static Text fAt(Text text, float mul) {
        if (!smoothFont) return text;
        StyleSpriteSource font = SMOOTH_FONTS[pixelsPer(mul)];
        return text.copy().styled(s -> s.withFont(font));
    }

    public static Text f(String text) {
        return f(Text.literal(text));
    }

    /** Width of {@code text} in the GUI font. */
    public static int width(TextRenderer tr, Text text) {
        return tr.getWidth(f(text));
    }

    public static int width(TextRenderer tr, String text) {
        return tr.getWidth(f(text));
    }

    /** Cuts {@code text} so it fits {@code maxWidth} in the GUI font. */
    public static String trim(TextRenderer tr, String text, int maxWidth) {
        String s = text;
        while (!s.isEmpty() && width(tr, s) > maxWidth) s = s.substring(0, s.length() - 1);
        return s;
    }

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

    /**
     * Rounded rectangle filled left to right from {@code fromArgb} to {@code toArgb} (alpha interpolated too).
     * Built from vertical slices trimmed at the corners: 1px inside the corner arcs, 2px elsewhere.
     * {@code top} / {@code bottom} choose which corners are rounded.
     */
    public static void roundRectHGradient(DrawContext ctx, int x, int y, int w, int h, int radius,
                                          int fromArgb, int toArgb, boolean top, boolean bottom) {
        if (w <= 0 || h <= 0) return;
        int r = Math.min(radius, Math.min(w, h) / 2);
        int i = 0;
        while (i < w) {
            double d = Math.min(i + 0.5, w - i - 0.5); // slice centre's distance from the nearer side
            boolean corner = d < r;
            int sw = corner ? 1 : Math.min(2, w - i);
            int inset = 0;
            if (corner) {
                double dx = r - d;
                inset = r - (int) Math.round(Math.sqrt(Math.max(0.0, r * r - dx * dx)));
            }
            float t = w <= 1 ? 0f : i / (float) (w - 1);
            int y0 = y + (top ? inset : 0);
            int y1 = y + h - (bottom ? inset : 0);
            if (y1 > y0) ctx.fill(x + i, y0, x + i + sw, y1, lerpArgb(fromArgb, toArgb, t));
            i += sw;
        }
    }

    /**
     * Width of {@code text} when drawn one glyph at a time by {@link #gradientText}: each glyph lands on a
     * whole pixel, so this can exceed {@link #width(TextRenderer, Text)} for the smooth (TTF) font.
     */
    public static int glyphRunWidth(TextRenderer tr, Text text) {
        String s = text.getString();
        int w = 0;
        for (int k = 0; k < s.length(); ) {
            int cp = s.codePointAt(k);
            w += width(tr, Text.literal(new String(Character.toChars(cp))).setStyle(text.getStyle()));
            k += Character.charCount(cp);
        }
        return w;
    }

    /** Draws {@code text} one glyph at a time, colored along a left-to-right gradient. @return the drawn width */
    public static int gradientText(DrawContext ctx, TextRenderer tr, Text text, int x, int y,
                                   int fromRgb, int toRgb, float alpha) {
        String s = text.getString();
        int total = glyphRunWidth(tr, text);
        int cx = x;
        for (int k = 0; k < s.length(); ) {
            int cp = s.codePointAt(k);
            Text glyph = Text.literal(new String(Character.toChars(cp))).setStyle(text.getStyle());
            float t = total <= 0 ? 0f : (cx - x) / (float) total;
            ctx.drawText(tr, f(glyph), cx, y, argb(lerpRgb(fromRgb, toRgb, t), alpha), false);
            cx += width(tr, glyph);
            k += Character.charCount(cp);
        }
        return cx - x;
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

    public static int lerpArgb(int a, int b, float t) {
        int alpha = Math.round((a >>> 24) + ((b >>> 24) - (a >>> 24)) * t);
        return (alpha << 24) | lerpRgb(a & 0xFFFFFF, b & 0xFFFFFF, t);
    }

    public static float easeOut(float t) {
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }
}
