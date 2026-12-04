package dev.bimbimbambam.client.module.hud;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.FeatureSettings.ArrayListConfig;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.module.Module;
import dev.bimbimbambam.client.module.option.Option;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Util;

/**
 * Enabled modules, longest name first, sliding in and out. Aligns to the right edge when the
 * element sits on the right half of the screen.
 */
public final class ArrayListHud extends HudModule<ArrayListConfig> {
    private static final int ROW = 11;
    private static final float SLIDE_MS = 140f;

    private final Supplier<List<Module>> modules;
    /** Slide-in progress per module, 0 = hidden, 1 = fully shown. */
    private final Map<Module, Float> anim = new IdentityHashMap<>();
    private final List<Module> visible = new ArrayList<>();
    private long lastFrame = Util.getMeasuringTimeMs();

    public ArrayListHud(ModSettings root, SettingsStore store, Supplier<List<Module>> modules) {
        super("array_list", root, store, s -> s.features.arrayList);
        this.modules = modules;
    }

    @Override
    protected List<Option> extraOptions(ArrayListConfig c) {
        return List.of(Option.bool("bimbimbambam.opt.include_hud", () -> c.includeHud, v -> c.includeHud = v));
    }

    @Override
    public Size measure(MinecraftClient client, TextRenderer tr, boolean preview) {
        long now = Util.getMeasuringTimeMs();
        float dt = Math.min(100f, now - lastFrame);
        lastFrame = now;

        visible.clear();
        for (Module m : modules.get()) {
            if (m == this) continue;
            boolean show = m.isEnabled() && (config().includeHud || m.category() != Category.HUD);
            float t = anim.getOrDefault(m, 0f);
            t += ((show ? 1f : 0f) - t) * Math.min(1f, dt / SLIDE_MS);
            if (!show && t < 0.02f) t = 0f;
            anim.put(m, t);
            if (t > 0f) visible.add(m);
        }
        visible.sort(Comparator.comparingInt((Module m) -> tr.getWidth(m.name())).reversed());
        if (visible.isEmpty()) return preview ? new Size(60, ROW) : null;

        int w = 0;
        for (Module m : visible) w = Math.max(w, tr.getWidth(m.name()) + 2 * PAD + 2);
        float h = 0;
        for (Module m : visible) h += ROW * anim.get(m);
        return new Size(w, Math.max(ROW, Math.round(h)));
    }

    @Override
    public void render(DrawContext ctx, MinecraftClient client, TextRenderer tr, Size size, boolean preview) {
        if (visible.isEmpty()) {
            ctx.drawText(tr, "Modules", PAD, 2, argb(SUBTEXT, 1f), true);
            return;
        }
        boolean right = config().x >= 0.5f;
        float y = 0;
        for (int i = 0; i < visible.size(); i++) {
            Module m = visible.get(i);
            float t = anim.get(m);
            int textW = tr.getWidth(m.name());
            int rowW = textW + 2 * PAD + 2;
            int slide = Math.round((1f - t) * rowW);
            int x = right ? size.w() - rowW + slide : -slide;
            int ry = Math.round(y);
            int color = themeColor(i / (float) Math.max(1, visible.size()) * 0.6f);
            if (config().background) ctx.fill(x, ry, x + rowW, ry + ROW, argb(PANEL, 0.62f * t));
            int stripeX = right ? x + rowW - 1 : x;
            ctx.fill(stripeX, ry, stripeX + 1, ry + ROW, argb(color, t));
            ctx.drawText(tr, m.name(), x + PAD + (right ? 0 : 2), ry + 2, argb(color, t), true);
            y += ROW * t;
        }
    }
}
