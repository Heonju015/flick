package dev.bimbimbambam.client.ui;

import dev.bimbimbambam.client.ModSettings;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

/**
 * Menu sound effects and easing shared by the click GUI and the toggle toasts. Sounds are vanilla UI
 * sounds (master volume, no position), scaled by {@link ModSettings#uiVolume}; 0 mutes them.
 */
public final class UiFx {
    private UiFx() {}

    /** Set once at startup. */
    public static ModSettings settings;

    /** Module on: a high little bell; off: the same bell a fourth lower. */
    public static void toggle(boolean on) {
        play(SoundEvents.BLOCK_NOTE_BLOCK_BELL.value(), on ? 1.9f : 1.4f, 0.55f);
        if (on) play(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.6f, 0.45f);
    }

    /** Settings window opens: a bubble pop. */
    public static void open() {
        play(SoundEvents.UI_HUD_BUBBLE_POP, 1.35f, 0.9f);
    }

    /** Settings window closes: a lower, softer pop. */
    public static void close() {
        play(SoundEvents.UI_HUD_BUBBLE_POP, 0.85f, 0.7f);
    }

    /** Moving between pages inside the settings window. */
    public static void page() {
        play(SoundEvents.UI_HUD_BUBBLE_POP, 1.7f, 0.5f);
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        ModSettings s = settings;
        float scale = s == null ? 0.7f : s.uiVolume / 100f;
        if (scale <= 0f) return;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getSoundManager() == null) return;
        client.getSoundManager().play(PositionedSoundInstance.ui(sound, pitch, volume * scale));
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
