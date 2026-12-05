package dev.bimbimbambam.client.feature;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/** The mod's own menu sounds (assets/bimbimbambam/sounds/ui). */
public final class UiSounds {
    private UiSounds() {}

    private static final SoundEvent TOGGLE_ON = sound("toggle_on");
    private static final SoundEvent TOGGLE_OFF = sound("toggle_off");
    private static final SoundEvent OPEN = sound("open");
    private static final SoundEvent CLOSE = sound("close");
    private static final SoundEvent PAGE = sound("page");

    private static SoundEvent sound(String name) {
        return SoundEvent.of(Identifier.of("bimbimbambam", "ui." + name));
    }

    public static void toggle(boolean on) {
        play(on ? TOGGLE_ON : TOGGLE_OFF, 0.8f);
    }

    public static void open() {
        play(OPEN, 0.75f);
    }

    public static void close() {
        play(CLOSE, 0.7f);
    }

    public static void page() {
        play(PAGE, 0.6f);
    }

    private static void play(SoundEvent sound, float volume) {
        ModSettings s = BimbimbambamClient.settings();
        if (s == null || !s.features.uiSounds.enabled) return;
        float scale = s.features.uiSounds.volume / 100f;
        MinecraftClient client = MinecraftClient.getInstance();
        if (scale <= 0f || client == null || client.getSoundManager() == null) return;
        float wobble = 1f + (float) (Math.random() - 0.5) * 0.04f;
        client.getSoundManager().play(PositionedSoundInstance.ui(sound, wobble, volume * scale));
    }
}
