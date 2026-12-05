package dev.bimbimbambam.client.feature;

/**
 * Client-wide colors. The GUI uses {@link ThemeSettings#accent}; HUD elements also follow
 * the gradient / rainbow mode. Pure math, no Minecraft or AWT classes, so it is unit-testable.
 */
public final class Theme {
    private Theme() {}

    /** Violet; its gradient partner is pink. */
    public static final int DEFAULT_ACCENT = 0xA77BFF;
    /** The default accent before 1.0.9, moved to the new default on load. */
    static final int OLD_DEFAULT_ACCENT = 0x7FD67F;

    /** Accent presets the GUI cycles through. */
    public static final int[] PRESETS = {
            DEFAULT_ACCENT, // violet
            0xFF6FB5, // pink
            0x5AB0FF, // sky
            0x7FD67F, // mint
            0xFF5A5A, // red
            0xFFA94D, // orange
            0xFFD84D, // gold
            0x4FE0D0, // cyan
            0xECECF1, // white
    };

    public enum Mode implements FeatureSettings.Labeled {
        STATIC("bimbimbambam.opt.theme.static"),
        GRADIENT("bimbimbambam.opt.theme.gradient"),
        RAINBOW("bimbimbambam.opt.theme.rainbow");

        private final String key;

        Mode(String key) { this.key = key; }

        @Override
        public String translationKey() { return key; }
    }

    /** Nested under "theme" in the config file. */
    public static final class ThemeSettings {
        public int accent = DEFAULT_ACCENT;
        public Mode mode = Mode.GRADIENT;
        /** Seconds per full color cycle. */
        public int speed = 4;
        /** Smooth Pretendard font in the menu and HUD; off = the vanilla pixel font. */
        public boolean customFont = true;
        /** Config revision; 0 = written before 1.0.9. */
        public int rev;

        public ThemeSettings sanitize() {
            accent &= 0xFFFFFF;
            if (rev < 1) {
                // New look in 1.0.9: move the old default accent to the new one, keep custom picks.
                if (accent == OLD_DEFAULT_ACCENT) accent = DEFAULT_ACCENT;
                rev = 1;
            }
            if (mode == null) mode = Mode.GRADIENT;
            speed = FeatureSettings.clamp(speed, 1, 20);
            return this;
        }
    }

    /**
     * Color for an element at {@code offset} (0..1 along a list or a line of text) at {@code timeMs}.
     * STATIC: the accent. GRADIENT: accent → its hue-shifted partner and back. RAINBOW: full hue cycle.
     */
    public static int color(ThemeSettings t, float offset, long timeMs) {
        float period = t.speed * 1000f;
        float phase = ((timeMs % (long) period) / period + offset) % 1f;
        return switch (t.mode) {
            case STATIC -> t.accent;
            case GRADIENT -> lerpRgb(t.accent, partner(t.accent), 0.5f - 0.5f * (float) Math.cos(phase * 2 * Math.PI));
            case RAINBOW -> hsvToRgb(phase, 0.55f, 1f);
        };
    }

    /** The accent rotated 40° in hue: the second stop of the gradient. */
    public static int partner(int rgb) {
        float[] hsv = rgbToHsv(rgb);
        return hsvToRgb((hsv[0] + 40f / 360f) % 1f, hsv[1], hsv[2]);
    }

    public static int nextPreset(int rgb, int dir) {
        int idx = -1;
        for (int i = 0; i < PRESETS.length; i++) if (PRESETS[i] == (rgb & 0xFFFFFF)) idx = i;
        if (idx < 0) return PRESETS[0];
        return PRESETS[Math.floorMod(idx + dir, PRESETS.length)];
    }

    public static int lerpRgb(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    /** h, s, v in 0..1. */
    public static int hsvToRgb(float h, float s, float v) {
        float hh = (h - (float) Math.floor(h)) * 6f;
        int sector = (int) hh;
        float f = hh - sector;
        float p = v * (1 - s), q = v * (1 - s * f), u = v * (1 - s * (1 - f));
        float r, g, b;
        switch (sector) {
            case 0 -> { r = v; g = u; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = u; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = u; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
    }

    /** @return {h, s, v} in 0..1 */
    public static float[] rgbToHsv(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255f, g = ((rgb >> 8) & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        float h;
        if (d == 0) h = 0;
        else if (max == r) h = ((g - b) / d + 6) % 6;
        else if (max == g) h = (b - r) / d + 2;
        else h = (r - g) / d + 4;
        return new float[] {h / 6f, max == 0 ? 0 : d / max, max};
    }
}
