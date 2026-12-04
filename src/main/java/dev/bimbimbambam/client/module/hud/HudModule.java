package dev.bimbimbambam.client.module.hud;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.FeatureSettings.HudConfig;
import dev.bimbimbambam.client.feature.Theme;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.module.ConfigModule;
import dev.bimbimbambam.client.module.option.Option;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Util;

/**
 * A movable HUD element. {@link dev.bimbimbambam.client.hud.HudRenderer} positions and scales it;
 * the element draws at (0, 0) in its own unscaled space.
 */
public abstract class HudModule<C extends HudConfig> extends ConfigModule<C> {
    protected static final int PAD = 4;
    protected static final int LINE_H = 14;

    protected HudModule(String id, ModSettings root, SettingsStore store, Function<ModSettings, C> config) {
        super(id, Category.HUD, root, store, config);
    }

    /** Unscaled size, or {@code null} when there is nothing to draw right now. */
    public abstract Size measure(MinecraftClient client, TextRenderer tr, boolean preview);

    /** Draws at (0, 0); {@code size} is what {@link #measure} just returned. */
    public abstract void render(DrawContext ctx, MinecraftClient client, TextRenderer tr, Size size, boolean preview);

    /** Element-specific options; scale and background are added for every HUD element. */
    protected List<Option> extraOptions(C c) {
        return List.of();
    }

    @Override
    public final List<Option> options() {
        C c = config();
        List<Option> list = new ArrayList<>(extraOptions(c));
        list.add(Option.bool("bimbimbambam.opt.background", () -> c.background, v -> c.background = v));
        list.add(Option.integer("bimbimbambam.opt.scale", HudConfig.MIN_SCALE, HudConfig.MAX_SCALE, 10,
                "bimbimbambam.opt.value.percent", () -> c.scale, v -> c.scale = v));
        return list;
    }

    public record Size(int w, int h) {}

    // ------------------------------------------------------------ shared drawing

    protected int themeColor(float offset) {
        return Theme.color(root.theme, offset, Util.getMeasuringTimeMs());
    }

    /** Panel background with a themed stripe on the left edge (when backgrounds are on). */
    protected void drawBox(DrawContext ctx, int w, int h) {
        if (!config().background) return;
        roundRect(ctx, 0, 0, w, h, argb(PANEL, 0.62f));
        ctx.fill(0, 2, 1, h - 2, argb(themeColor(0f), 1f));
    }

    /** "LABEL value" box: label in the theme color, value in text color. */
    protected Size measureLabeled(TextRenderer tr, String label, String value) {
        int w = PAD + (label.isEmpty() ? 0 : tr.getWidth(label) + 4) + tr.getWidth(value) + PAD;
        return new Size(w, LINE_H);
    }

    protected void drawLabeled(DrawContext ctx, TextRenderer tr, Size size, String label, String value) {
        drawBox(ctx, size.w(), size.h());
        int x = PAD;
        if (!label.isEmpty()) {
            ctx.drawText(tr, label, x, 3, argb(themeColor(0f), 1f), true);
            x += tr.getWidth(label) + 4;
        }
        ctx.drawText(tr, value, x, 3, argb(TEXT, 1f), true);
    }
}
