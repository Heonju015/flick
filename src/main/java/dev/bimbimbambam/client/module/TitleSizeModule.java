package dev.bimbimbambam.client.module;

import java.util.List;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.TitleSizeSettings;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;

/** Title Size. Scales the title / subtitle around the screen centre (InGameHud.renderTitleAndSubtitle). */
public final class TitleSizeModule extends SimpleModule<TitleSizeSettings> {
    private static TitleSizeModule instance;

    public TitleSizeModule(ModSettings root, SettingsStore store) {
        super(root, store, "titlesize", Category.RENDER, s -> s.titlesize, KeySlot.TITLESIZE_TOGGLE);
        instance = this;
    }

    @Override
    protected List<Opt> options() {
        return List.of(
                new Opt.Slider(key("scale"), key("scale.desc"), 0.2, 1.5, 0.05, "%.2fx",
                        () -> settings().scale, v -> settings().scale = v),
                new Opt.Slider(key("offset"), key("offset.desc"), -120, 120, 5, "%.0f",
                        () -> settings().offsetY, v -> settings().offsetY = (int) v));
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    /** Title HEAD: always pushes (RETURN pops). */
    public static void begin(DrawContext ctx) {
        ctx.getMatrices().pushMatrix();
        TitleSizeModule m = instance;
        if (m == null || !m.settings().enabled) return;
        float s = (float) m.settings().scale;
        float cx = ctx.getScaledWindowWidth() / 2f, cy = ctx.getScaledWindowHeight() / 2f;
        ctx.getMatrices().translate(cx, cy + m.settings().offsetY);
        ctx.getMatrices().scale(s, s);
        ctx.getMatrices().translate(-cx, -cy);
    }

    public static void end(DrawContext ctx) {
        ctx.getMatrices().popMatrix();
    }
}
