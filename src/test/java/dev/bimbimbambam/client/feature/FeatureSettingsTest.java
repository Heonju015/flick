package dev.bimbimbambam.client.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;

import dev.bimbimbambam.client.ModSettings;

class FeatureSettingsTest {
    @Test
    void freshConfigShowsTheHud() {
        FeatureSettings f = new FeatureSettings().sanitize();
        assertTrue(f.watermark.enabled);
        assertTrue(f.fps.enabled);
        assertTrue(f.keystrokes.enabled);
        assertTrue(f.targetHud.enabled);
        assertTrue(f.zoom.enabled);
        // Gameplay-changing or very personal ones stay off.
        assertFalse(f.fullbright.enabled);
        assertFalse(f.crosshair.enabled);
        assertFalse(f.autoSprint.enabled);
    }

    @Test
    void oldAllOffConfigGetsDefaultsOnce() {
        String allOff = "{\"features\":{\"fps\":{\"enabled\":false},\"watermark\":{\"enabled\":false}}}";
        ModSettings s = new Gson().fromJson(allOff, ModSettings.class).sanitize();
        assertTrue(s.features.fps.enabled);
        assertEquals(FeatureSettings.DEFAULTS_REV, s.features.defaultsRev);

        // Turned off again by the player afterwards: stays off.
        s.features.fps.enabled = false;
        ModSettings again = new Gson().fromJson(new Gson().toJson(s), ModSettings.class).sanitize();
        assertFalse(again.features.fps.enabled);
    }

    @Test
    void configWithSomethingOnIsLeftAlone() {
        ModSettings s = new Gson().fromJson("{\"features\":{\"clock\":{\"enabled\":true}}}", ModSettings.class).sanitize();
        assertTrue(s.features.clock.enabled);
        assertFalse(s.features.fps.enabled);
    }

    @Test
    void oldConfigWithoutFeaturesGetsDefaults() {
        // A 1.0.2 config file: no "features" or "theme" objects.
        ModSettings s = new Gson().fromJson("{\"menuKey\":80,\"flick\":{},\"spear\":{}}", ModSettings.class).sanitize();
        assertNotNull(s.features);
        assertNotNull(s.features.keystrokes);
        assertNotNull(s.theme);
        assertEquals(67, s.features.zoom.key); // C
    }

    @Test
    void partialFeatureObjectsAreRepaired() {
        ModSettings s = new Gson().fromJson(
                "{\"features\":{\"fps\":{\"enabled\":true,\"x\":7.5,\"y\":-2,\"scale\":5},\"crosshair\":null,"
                        + "\"zoom\":{\"factor\":99},\"timeChanger\":{\"time\":-5}}}",
                ModSettings.class).sanitize();
        assertEquals(true, s.features.fps.enabled);
        assertEquals(1f, s.features.fps.x);
        assertEquals(0f, s.features.fps.y);
        assertEquals(FeatureSettings.HudConfig.MIN_SCALE, s.features.fps.scale);
        assertNotNull(s.features.crosshair);
        assertNotNull(s.features.crosshair.style);
        assertEquals(FeatureSettings.ZoomConfig.MAX_FACTOR, s.features.zoom.factor);
        assertEquals(0, s.features.timeChanger.time);
        assertNotNull(s.features.watermark); // missing entirely → default
    }

    @Test
    void nanPositionResets() {
        FeatureSettings.HudConfig c = new FeatureSettings.HudConfig();
        c.x = Float.NaN;
        c.sanitize();
        assertEquals(0f, c.x);
    }
}
