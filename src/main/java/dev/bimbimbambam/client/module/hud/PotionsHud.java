package dev.bimbimbambam.client.module.hud;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayList;
import java.util.List;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.FeatureSettings.HudConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.text.Text;

/** Active status effects as "Name II  1:23", sorted by remaining time. */
public final class PotionsHud extends HudModule<HudConfig> {
    private static final String[] ROMAN = {"", " II", " III", " IV", " V", " VI", " VII", " VIII", " IX", " X"};

    private final List<String[]> lines = new ArrayList<>();
    private final List<Boolean> beneficial = new ArrayList<>();

    public PotionsHud(ModSettings root, SettingsStore store) {
        super("potions", root, store, s -> s.features.potions);
    }

    @Override
    public Size measure(MinecraftClient client, TextRenderer tr, boolean preview) {
        lines.clear();
        beneficial.clear();
        if (client.player != null) {
            List<StatusEffectInstance> effects = new ArrayList<>(client.player.getStatusEffects());
            effects.sort((a, b) -> Integer.compare(a.getDuration(), b.getDuration()));
            for (StatusEffectInstance e : effects) {
                String name = Text.translatable(e.getTranslationKey()).getString() + amplifier(e.getAmplifier());
                lines.add(new String[] {name, duration(e)});
                beneficial.add(e.getEffectType().value().isBeneficial());
            }
        }
        if (lines.isEmpty()) {
            if (!preview) return null;
            lines.add(new String[] {"Speed II", "1:30"});
            beneficial.add(true);
            lines.add(new String[] {"Strength", "0:45"});
            beneficial.add(true);
        }
        int nameW = 0, timeW = 0;
        for (String[] l : lines) {
            nameW = Math.max(nameW, tr.getWidth(l[0]));
            timeW = Math.max(timeW, tr.getWidth(l[1]));
        }
        return new Size(PAD + nameW + 8 + timeW + PAD, 3 + lines.size() * 10 + 1);
    }

    @Override
    public void render(DrawContext ctx, MinecraftClient client, TextRenderer tr, Size size, boolean preview) {
        drawBox(ctx, size.w(), size.h());
        int y = 3;
        for (int i = 0; i < lines.size(); i++) {
            String[] l = lines.get(i);
            int nameColor = beneficial.get(i) ? themeColor(i * 0.1f) : WARN;
            ctx.drawText(tr, l[0], PAD, y, argb(nameColor, 1f), true);
            ctx.drawText(tr, l[1], size.w() - PAD - tr.getWidth(l[1]), y, argb(SUBTEXT, 1f), true);
            y += 10;
        }
    }

    private static String amplifier(int amp) {
        return amp >= 0 && amp < ROMAN.length ? ROMAN[amp] : " " + (amp + 1);
    }

    private static String duration(StatusEffectInstance e) {
        if (e.isInfinite()) return "∞";
        int seconds = e.getDuration() / 20;
        return seconds / 60 + ":" + String.format("%02d", seconds % 60);
    }
}
