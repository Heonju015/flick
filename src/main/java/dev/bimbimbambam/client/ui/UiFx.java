package dev.bimbimbambam.client.ui;

import dev.bimbimbambam.client.ModSettings;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/**
 * Menu sound effects and easing shared by the click GUI and the toggle toasts. Sounds are the mod's own
 * synthesized chimes and bloops (master volume, no position), scaled by {@link ModSettings#uiVolume}; 0 mutes them.
 */
public final class UiFx {
    private UiFx() {}

    /** Set once at startup. */
    public static ModSettings settings;

    private static final SoundEvent TOGGLE_ON = sound("toggle_on");
    private static final SoundEvent TOGGLE_OFF = sound("toggle_off");
    private static final SoundEvent OPEN = sound("open");
    private static final SoundEvent CLOSE = sound("close");
    private static final SoundEvent PAGE = sound("page");

    /** The mod's own sounds (assets/bimbimbambam/sounds/ui, listed in sounds.json); client-side only. */
    private static SoundEvent sound(String name) {
        return SoundEvent.of(Identifier.of("bimbimbambam", "ui." + name));
    }

    /** On: three rising kalimba notes with a sparkle; off: two soft falling notes. */
    public static void toggle(boolean on) {
        play(on ? TOGGLE_ON : TOGGLE_OFF, 1f, 0.8f);
    }

    /** Settings window opens: a bubbly bloop and a tiny chime. */
    public static void open() {
        play(OPEN, 1f, 0.75f);
    }

    /** Settings window closes: a bloop going down. */
    public static void close() {
        play(CLOSE, 1f, 0.7f);
    }

    /** Moving between pages inside the settings window: a tiny pop. */
    public static void page() {
        play(PAGE, 1f, 0.6f);
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        ModSettings s = settings;
        float scale = s == null ? 0.7f : s.uiVolume / 100f;
        if (scale <= 0f) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getSoundManager() == null) return;
        float wobble = 1f + (float) (Math.random() - 0.5) * 0.04f; // a hair of variation so repeats feel alive
        client.getSoundManager().play(PositionedSoundInstance.ui(sound, pitch * wobble, volume * scale));
    }

    /** Ease-out with a small overshoot past 1 before settling (the "pop"). */
    public static float backOut(float t) {
        t = Math.max(0f, Math.min(1f, t));
        float c1 = 1.70158f, c3 = c1 + 1f, u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    /**
     * Underdamped spring step toward {@code target}; returns {position, velocity}. A little overshoot
     * makes switches wobble into place. Sub-stepped so long frames stay stable.
     */
    public static float[] spring(float pos, float vel, float target, float dtMs) {
        float left = Math.min(dtMs, 100f) / 1000f;
        while (left > 0f) {
            float h = Math.min(left, 0.008f);
            float acc = 320f * (target - pos) - 19f * vel;
            vel += acc * h;
            pos += vel * h;
            left -= h;
        }
        if (Math.abs(target - pos) < 0.001f && Math.abs(vel) < 0.01f) {
            pos = target;
            vel = 0f;
        }
        return new float[] {pos, vel};
    }
}
