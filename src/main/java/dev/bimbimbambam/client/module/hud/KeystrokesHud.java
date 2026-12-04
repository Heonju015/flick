package dev.bimbimbambam.client.module.hud;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.List;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.ClientState;
import dev.bimbimbambam.client.feature.FeatureSettings.KeystrokesConfig;
import dev.bimbimbambam.client.module.option.Option;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.Util;

/** Movement keys, mouse buttons with CPS, and jump; pressed keys fade to the theme color. */
public final class KeystrokesHud extends HudModule<KeystrokesConfig> {
    private static final int K = 22, GAP = 2, W = 3 * K + 2 * GAP, MOUSE_H = 18, SPACE_H = 10;
    private static final float FADE_MS = 90f;

    /** W, A, S, D, LMB, RMB, SPACE */
    private final float[] press = new float[7];
    private long lastFrame = Util.getMeasuringTimeMs();

    public KeystrokesHud(ModSettings root, SettingsStore store) {
        super("keystrokes", root, store, s -> s.features.keystrokes);
    }

    @Override
    protected List<Option> extraOptions(KeystrokesConfig c) {
        return List.of(
                Option.bool("bimbimbambam.opt.mouse", () -> c.mouse, v -> c.mouse = v),
                Option.bool("bimbimbambam.opt.space", () -> c.space, v -> c.space = v));
    }

    @Override
    public Size measure(MinecraftClient client, TextRenderer tr, boolean preview) {
        int h = 2 * K + GAP;
        if (config().mouse) h += GAP + MOUSE_H;
        if (config().space) h += GAP + SPACE_H;
        return new Size(W, h);
    }

    @Override
    public void render(DrawContext ctx, MinecraftClient client, TextRenderer tr, Size size, boolean preview) {
        long now = Util.getMeasuringTimeMs();
        float dt = Math.min(100f, now - lastFrame);
        lastFrame = now;

        GameOptions o = client.options;
        boolean[] down = {
                o.forwardKey.isPressed(), o.leftKey.isPressed(), o.backKey.isPressed(), o.rightKey.isPressed(),
                o.attackKey.isPressed(), o.useKey.isPressed(), o.jumpKey.isPressed()};
        for (int i = 0; i < press.length; i++) {
            float target = down[i] && client.currentScreen == null ? 1f : 0f;
            press[i] += (target - press[i]) * Math.min(1f, dt / FADE_MS);
        }

        key(ctx, tr, K + GAP, 0, K, K, label(o.forwardKey), press[0], 0f);
        key(ctx, tr, 0, K + GAP, K, K, label(o.leftKey), press[1], 0.1f);
        key(ctx, tr, K + GAP, K + GAP, K, K, label(o.backKey), press[2], 0.2f);
        key(ctx, tr, 2 * (K + GAP), K + GAP, K, K, label(o.rightKey), press[3], 0.3f);

        int y = 2 * K + GAP;
        if (config().mouse) {
            y += GAP;
            int mw = (W - GAP) / 2;
            long ms = now;
            mouseKey(ctx, tr, 0, y, mw, "LMB", ClientState.LEFT_CPS.get(ms), press[4], 0.4f);
            mouseKey(ctx, tr, mw + GAP, y, W - mw - GAP, "RMB", ClientState.RIGHT_CPS.get(ms), press[5], 0.5f);
            y += MOUSE_H;
        }
        if (config().space) {
            y += GAP;
            drawKeyBg(ctx, 0, y, W, SPACE_H, press[6], 0.6f);
            int bar = argb(press[6] > 0.5f ? PANEL : TEXT, 0.9f);
            ctx.fill(W / 2 - 12, y + SPACE_H / 2, W / 2 + 12, y + SPACE_H / 2 + 1, bar);
        }
    }

    private static String label(KeyBinding binding) {
        String s = binding.getBoundKeyLocalizedText().getString();
        return s.length() > 3 ? s.substring(0, 3) : s;
    }

    private void key(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, String text, float t, float off) {
        drawKeyBg(ctx, x, y, w, h, t, off);
        int color = lerpRgb(TEXT, PANEL, t);
        ctx.drawText(tr, text, x + (w - tr.getWidth(text)) / 2 + 1, y + (h - 8) / 2, argb(color, 1f), false);
    }

    private void mouseKey(DrawContext ctx, TextRenderer tr, int x, int y, int w, String name, int cps, float t,
                          float off) {
        drawKeyBg(ctx, x, y, w, MOUSE_H, t, off);
        int color = argb(lerpRgb(TEXT, PANEL, t), 1f);
        String text = cps > 0 ? cps + " CPS" : name;
        ctx.drawText(tr, text, x + (w - tr.getWidth(text)) / 2 + 1, y + 5, color, false);
    }

    private void drawKeyBg(DrawContext ctx, int x, int y, int w, int h, float t, float off) {
        float bgAlpha = config().background ? 0.62f : 0.25f;
        roundRect(ctx, x, y, w, h, argb(lerpRgb(PANEL, themeColor(off), t), bgAlpha + (0.9f - bgAlpha) * t));
    }
}
