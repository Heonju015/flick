package dev.bimbimbambam.client.module.hud;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.List;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.ClientState;
import dev.bimbimbambam.client.feature.FeatureSettings.TargetHudConfig;
import dev.bimbimbambam.client.module.option.Option;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Util;

/**
 * Name, health bar and hurt flash of the entity you last hit. Health comes from the client's
 * copy of the entity; servers that hide other players' health show whatever they send.
 */
public final class TargetHud extends HudModule<TargetHudConfig> {
    private static final int W = 130, H = 36, MODEL_W = 30;

    private LivingEntity shown;
    private float displayHealth;
    private long lastFrame = Util.getMeasuringTimeMs();

    public TargetHud(ModSettings root, SettingsStore store) {
        super("target_hud", root, store, s -> s.features.targetHud);
    }

    @Override
    protected List<Option> extraOptions(TargetHudConfig c) {
        return List.of(
                Option.bool("bimbimbambam.opt.model", () -> c.model, v -> c.model = v),
                Option.integer("bimbimbambam.opt.hold", 1, 10, 1, "bimbimbambam.opt.value.seconds",
                        () -> c.holdSeconds, v -> c.holdSeconds = v));
    }

    @Override
    public Size measure(MinecraftClient client, TextRenderer tr, boolean preview) {
        LivingEntity t = ClientState.target(config().holdSeconds * 1000L);
        if (t == null && preview) t = client.player;
        if (t == null) {
            shown = null;
            return null;
        }
        if (t != shown) displayHealth = t.getHealth();
        shown = t;
        return new Size(W, H);
    }

    @Override
    public void render(DrawContext ctx, MinecraftClient client, TextRenderer tr, Size size, boolean preview) {
        LivingEntity t = shown;
        if (t == null) return;
        long now = Util.getMeasuringTimeMs();
        float dt = Math.min(100f, now - lastFrame);
        lastFrame = now;

        float max = Math.max(1f, t.getMaxHealth());
        float health = Math.max(0f, Math.min(max, t.getHealth()));
        displayHealth += (health - displayHealth) * Math.min(1f, dt / 120f);

        roundRect(ctx, 0, 0, W, H, argb(PANEL, config().background ? 0.72f : 0.35f));
        if (t.hurtTime > 0) roundRect(ctx, 0, 0, W, H, argb(WARN, 0.18f * t.hurtTime / 10f));

        int x = 5;
        if (config().model) {
            // unverified in-game: entity preview inside a scaled HUD pose
            InventoryScreen.drawEntity(ctx, 2, 2, 2 + MODEL_W, H - 2, 15, 0.0625f, 2 + MODEL_W / 2f, H / 2f, t);
            x = MODEL_W + 6;
        }

        String name = t.getDisplayName().getString();
        name = tr.trimToWidth(name, W - x - 5);
        ctx.drawText(tr, name, x, 5, argb(TEXT, 1f), true);

        String hp = String.format("%.1f", health) + " / " + Math.round(max);
        float absorption = t.getAbsorptionAmount();
        if (absorption > 0) hp += String.format(" +%.0f", absorption);
        ctx.drawText(tr, hp, x, 15, argb(SUBTEXT, 1f), false);

        int barW = W - x - 6, barY = H - 9;
        roundRect(ctx, x, barY, barW, 4, argb(TRACK_OFF, 0.9f));
        int fillW = Math.max(2, Math.round(barW * displayHealth / max));
        hGradient(ctx, x, barY, fillW, 4, themeColor(0f), themeColor(0.3f), 1f);
    }
}
