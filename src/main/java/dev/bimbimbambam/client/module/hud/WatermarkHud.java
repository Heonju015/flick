package dev.bimbimbambam.client.module.hud;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.FeatureSettings.WatermarkConfig;
import dev.bimbimbambam.client.module.option.Option;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** Client name in an animated gradient, plus optional FPS and time. */
public final class WatermarkHud extends HudModule<WatermarkConfig> {
    public static final String NAME = "bambam";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private String info = "";

    public WatermarkHud(ModSettings root, SettingsStore store) {
        super("watermark", root, store, s -> s.features.watermark);
    }

    @Override
    protected List<Option> extraOptions(WatermarkConfig c) {
        return List.of(
                Option.bool("bimbimbambam.opt.show_fps", () -> c.fps, v -> c.fps = v),
                Option.bool("bimbimbambam.opt.show_time", () -> c.time, v -> c.time = v));
    }

    @Override
    public Size measure(MinecraftClient client, TextRenderer tr, boolean preview) {
        StringBuilder sb = new StringBuilder();
        if (config().fps) sb.append(" | ").append(client.getCurrentFps()).append(" fps");
        if (config().time) sb.append(" | ").append(LocalTime.now().format(TIME));
        info = sb.toString();
        return new Size(PAD + 2 + tr.getWidth(NAME) + tr.getWidth(info) + PAD, 16);
    }

    @Override
    public void render(DrawContext ctx, MinecraftClient client, TextRenderer tr, Size size, boolean preview) {
        if (config().background) {
            roundRect(ctx, 0, 0, size.w(), size.h(), argb(PANEL, 0.72f));
            hGradient(ctx, 2, 0, size.w() - 4, 1, themeColor(0f), themeColor(0.5f), 1f);
        }
        int x = PAD + 2;
        for (int i = 0; i < NAME.length(); i++) {
            String ch = String.valueOf(NAME.charAt(i));
            ctx.drawText(tr, ch, x, 4, argb(themeColor(i / (float) NAME.length() * 0.5f), 1f), true);
            x += tr.getWidth(ch);
        }
        ctx.drawText(tr, info, x, 4, argb(SUBTEXT, 1f), true);
    }
}
