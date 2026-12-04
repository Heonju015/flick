package dev.bimbimbambam.client.module.hud;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.FeatureSettings.HudConfig;
import dev.bimbimbambam.client.module.option.Option;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;

/** A one-line "LABEL value" element: FPS, CPS, ping, speed, clock, server. */
public final class TextHud<C extends HudConfig> extends HudModule<C> {
    private final String label;
    /** (client, config) → value; {@code null} hides the element (e.g. no world). */
    private final BiFunction<MinecraftClient, C, String> value;
    private final String previewValue;
    private final Function<C, List<Option>> extra;
    private String cached = "";

    public TextHud(String id, String label, ModSettings root, SettingsStore store, Function<ModSettings, C> config,
                   String previewValue, BiFunction<MinecraftClient, C, String> value,
                   Function<C, List<Option>> extra) {
        super(id, root, store, config);
        this.label = label;
        this.value = value;
        this.previewValue = previewValue;
        this.extra = extra;
    }

    public TextHud(String id, String label, ModSettings root, SettingsStore store, Function<ModSettings, C> config,
                   String previewValue, BiFunction<MinecraftClient, C, String> value) {
        this(id, label, root, store, config, previewValue, value, c -> List.of());
    }

    @Override
    protected List<Option> extraOptions(C c) {
        return extra.apply(c);
    }

    @Override
    public Size measure(MinecraftClient client, TextRenderer tr, boolean preview) {
        String v = client.player == null ? null : value.apply(client, config());
        if (v == null) {
            if (!preview) return null;
            v = previewValue;
        }
        cached = v;
        return measureLabeled(tr, label, v);
    }

    @Override
    public void render(DrawContext ctx, MinecraftClient client, TextRenderer tr, Size size, boolean preview) {
        drawLabeled(ctx, tr, size, label, cached);
    }
}
