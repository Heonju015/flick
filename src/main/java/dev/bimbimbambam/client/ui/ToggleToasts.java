package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayList;
import java.util.List;

import dev.bimbimbambam.client.module.Module;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Formatting;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/**
 * Little pills at the top right when a module is toggled by its key: bounce in from the right, the
 * mini switch slides over, a sparkle pops on "on", then they slide back out. Newest on top.
 */
public final class ToggleToasts {
    private static final long IN_MS = 280, HOLD_MS = 1300, OUT_MS = 220;
    private static final int H = 18, GAP = 4, MARGIN = 6, SW = 16, SH = 8;
    private static final int MAX = 5;

    private record Toast(String name, boolean on, int accent, long at) {}

    private static final List<Toast> TOASTS = new ArrayList<>();

    private ToggleToasts() {}

    public static void show(Module module) {
        synchronized (TOASTS) {
            TOASTS.removeIf(t -> t.name.equals(module.name().getString()));
            TOASTS.add(0, new Toast(module.name().getString(), module.isEnabled(), module.category().color,
                    Util.getMeasuringTimeMs()));
            while (TOASTS.size() > MAX) TOASTS.remove(TOASTS.size() - 1);
        }
    }

    public static void render(DrawContext ctx, RenderTickCounter counter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.options.hudHidden) return;
        long now = Util.getMeasuringTimeMs();
        TextRenderer tr = client.textRenderer;
        int sw = ctx.getScaledWindowWidth();
        List<Toast> list;
        synchronized (TOASTS) {
            TOASTS.removeIf(t -> now - t.at > IN_MS + HOLD_MS + OUT_MS);
            list = List.copyOf(TOASTS);
        }
        float y = MARGIN;
        for (Toast t : list) {
            long age = now - t.at;
            float in = UiFx.backOut(age / (float) IN_MS);
            float out = age > IN_MS + HOLD_MS ? Math.min(1f, (age - IN_MS - HOLD_MS) / (float) OUT_MS) : 0f;
            float alpha = Math.min(1f, age / 120f) * (1f - out);
            if (alpha <= 0.01f) continue;

            Text label = Text.literal(t.name).formatted(Formatting.BOLD);
            String state = Text.translatable(t.on ? "bimbimbambam.gui.on" : "bimbimbambam.gui.off").getString();
            int w = 10 + 4 + 6 + width(tr, label) + 6 + width(tr, state) + 8 + SW + 8;
            int x = Math.round(sw - MARGIN - w + (1f - in) * (w + MARGIN) + out * out * (w + MARGIN));
            int yy = Math.round(y);

            roundRect(ctx, x - 1, yy - 1, w + 2, H + 2, 8, argb(SURFACE, 0.07f * alpha));
            roundRect(ctx, x, yy, w, H, 7, argb(PANEL, 0.94f * alpha));
            int cx = x + 10;
            roundRect(ctx, cx - 2, yy + H / 2 - 4, 8, 8, 4, argb(t.accent, 0.22f * alpha));
            roundRect(ctx, cx, yy + H / 2 - 2, 4, 4, 2, argb(t.accent, alpha));
            int tx = cx + 10;
            ctx.drawText(tr, f(label), tx, yy + 6, argb(TEXT, alpha), false);
            tx += width(tr, label) + 6;
            ctx.drawText(tr, f(state), tx, yy + 6, argb(t.on ? GOOD : SUBTEXT, alpha), false);

            // Mini switch slides over during the first part of the hold.
            float k = UiFx.backOut(Math.min(1f, Math.max(0f, (age - 60) / 260f)));
            float pos = t.on ? k : 1f - k;
            int sx = x + w - 8 - SW, sy = yy + (H - SH) / 2;
            roundRect(ctx, sx, sy, SW, SH, SH / 2, argb(lerpRgb(TRACK_OFF, t.accent, Math.max(0f, Math.min(1f, pos))), alpha));
            int knob = SH - 2;
            int kx = sx + 1 + Math.round(Math.max(-0.1f, Math.min(1.1f, pos)) * (SW - knob - 2));
            roundRect(ctx, kx, sy + 1, knob, knob, knob / 2, argb(0xFFFFFF, alpha));

            // Sparkle burst on "on".
            if (t.on && age < 700) {
                float p = age / 700f;
                for (int i = 0; i < 5; i++) {
                    double ang = -Math.PI / 2 + (i - 2) * 0.55;
                    float d = 4f + 14f * UiFx.backOut(Math.min(1f, p * 1.6f));
                    int px = Math.round(sx + SW / 2f + (float) Math.cos(ang) * d) - 2;
                    int py = Math.round(sy + SH / 2f + (float) Math.sin(ang) * d + p * p * 6f) - 4;
                    String g = i % 2 == 0 ? "✦" : "♥";
                    ctx.drawText(tr, Text.literal(g), px, py,
                            argb(i % 2 == 0 ? t.accent : 0xFF9EC8, (1f - p) * alpha), false);
                }
            }
            y += (H + GAP) * Math.min(1f, in) * (1f - out);
        }
    }
}
