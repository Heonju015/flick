package dev.bimbimbambam.client.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class ThemeTest {
    @Test
    void hsvRoundTrip() {
        for (int rgb : Theme.PRESETS) {
            float[] hsv = Theme.rgbToHsv(rgb);
            int back = Theme.hsvToRgb(hsv[0], hsv[1], hsv[2]);
            for (int shift = 0; shift <= 16; shift += 8) {
                int a = (rgb >> shift) & 0xFF, b = (back >> shift) & 0xFF;
                assertEquals(a, b, 1.0, "channel drift for " + Integer.toHexString(rgb));
            }
        }
    }

    @Test
    void primaries() {
        assertEquals(0xFF0000, Theme.hsvToRgb(0f, 1f, 1f));
        assertEquals(0x00FF00, Theme.hsvToRgb(1f / 3f, 1f, 1f));
        assertEquals(0x0000FF, Theme.hsvToRgb(2f / 3f, 1f, 1f));
        assertEquals(0xFF0000, Theme.hsvToRgb(1f, 1f, 1f)); // hue wraps
    }

    @Test
    void staticModeIsAccent() {
        Theme.ThemeSettings t = new Theme.ThemeSettings();
        t.mode = Theme.Mode.STATIC;
        t.accent = 0x123456;
        assertEquals(0x123456, Theme.color(t, 0.3f, 98765));
    }

    @Test
    void gradientStartsAtAccentAndMoves() {
        Theme.ThemeSettings t = new Theme.ThemeSettings();
        t.mode = Theme.Mode.GRADIENT;
        t.speed = 4;
        assertEquals(t.accent, Theme.color(t, 0f, 0));
        assertNotEquals(t.accent, Theme.color(t, 0f, 2000)); // half a cycle later: the partner color
        assertEquals(Theme.partner(t.accent), Theme.color(t, 0f, 2000));
    }

    @Test
    void presetCycleWraps() {
        int last = Theme.PRESETS[Theme.PRESETS.length - 1];
        assertEquals(Theme.PRESETS[0], Theme.nextPreset(last, 1));
        assertEquals(last, Theme.nextPreset(Theme.PRESETS[0], -1));
        assertEquals(Theme.PRESETS[0], Theme.nextPreset(0xABCDEF, 1)); // unknown color → first preset
    }

    @Test
    void sanitizeRepairs() {
        Theme.ThemeSettings t = new Theme.ThemeSettings();
        t.mode = null;
        t.speed = 999;
        t.accent = 0xFF123456;
        t.sanitize();
        assertEquals(Theme.Mode.GRADIENT, t.mode);
        assertEquals(20, t.speed);
        assertEquals(0x123456, t.accent);
    }

    @Test
    void oldDefaultAccentMovesToNewDefaultOnce() {
        Theme.ThemeSettings old = new Theme.ThemeSettings();
        old.accent = Theme.OLD_DEFAULT_ACCENT;
        old.rev = 0;
        old.sanitize();
        assertEquals(Theme.DEFAULT_ACCENT, old.accent);

        Theme.ThemeSettings picked = new Theme.ThemeSettings();
        picked.accent = 0xFF5A5A;
        picked.rev = 0;
        picked.sanitize();
        assertEquals(0xFF5A5A, picked.accent);

        // After migration, choosing mint again sticks.
        picked.accent = Theme.OLD_DEFAULT_ACCENT;
        picked.sanitize();
        assertEquals(Theme.OLD_DEFAULT_ACCENT, picked.accent);
    }
}
