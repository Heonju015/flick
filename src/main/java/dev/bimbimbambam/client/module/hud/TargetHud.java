package dev.bimbimbambam.client.module.hud;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayList;
import java.util.List;

import org.joml.Vector2f;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.ClientState;
import dev.bimbimbambam.client.feature.FeatureSettings.TargetHudConfig;
import dev.bimbimbambam.client.module.option.Option;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Util;

/**
 * The entity you last hit: face (skin head for players, model for mobs), name, distance, an
 * animated health bar with a fading "damage taken" trail, health numbers and equipment.
 * Pops in when a target is set and shrinks away when it is lost. Health comes from the
 * client's copy of the entity; servers that hide other players' health show what they send.
 */
public final class TargetHud extends HudModule<TargetHudConfig> {
    private static final int W = 156, H = 46, FACE = 32, BODY_X = 44;
    private static final long POP_MS = 180;

    private LivingEntity shown;
    private boolean live;
    private long shownAt, lostAt;
    /** Smoothly follows health; the damage trail follows it more slowly. */
    private float barHealth, trailHealth;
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
        long now = Util.getMeasuringTimeMs();
        LivingEntity t = ClientState.target(config().holdSeconds * 1000L);
        if (t == null && preview) t = client.player;

        if (t != null) {
            if (t != shown || !live) {
                if (t != shown) barHealth = trailHealth = t.getHealth();
                if (!live && now - lostAt > POP_MS) shownAt = now; // pop in again only once fully gone
                shown = t;
                live = true;
            }
            return new Size(W, H);
        }
        if (shown == null) return null;
        if (live) {
            live = false;
            lostAt = now;
        }
        // Keep drawing while it shrinks away; the entity may be removed by now, so only read cached state.
        if (now - lostAt > POP_MS) {
            shown = null;
            return null;
        }
        return new Size(W, H);
    }

    @Override
    public void render(DrawContext ctx, MinecraftClient client, TextRenderer tr, Size size, boolean preview) {
        LivingEntity t = shown;
        if (t == null) return;
        long now = Util.getMeasuringTimeMs();
        float dt = Math.min(100f, now - lastFrame);
        lastFrame = now;

        float pop = live ? easeOut(Math.min(1f, (now - shownAt) / (float) POP_MS))
                : 1f - easeOut(Math.min(1f, (now - lostAt) / (float) POP_MS));
        if (pop <= 0.01f) return;
        float scale = 0.85f + 0.15f * pop;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(W / 2f, H / 2f);
        ctx.getMatrices().scale(scale, scale);
        ctx.getMatrices().translate(-W / 2f, -H / 2f);

        float max = Math.max(1f, t.getMaxHealth());
        float health = Math.max(0f, Math.min(max, t.getHealth()));
        barHealth += (health - barHealth) * Math.min(1f, dt / 90f);
        if (trailHealth < barHealth) trailHealth = barHealth;
        else trailHealth += (barHealth - trailHealth) * Math.min(1f, dt / 450f);

        int accent = themeColor(0f), accent2 = themeColor(0.35f);
        float hurt = t.hurtTime / 10f;

        // Panel with an accent line along the top and a soft glow under it.
        roundRect(ctx, 0, 0, W, H, argb(PANEL, (config().background ? 0.82f : 0.40f) * pop));
        hGradient(ctx, 3, 0, W - 6, 1, accent, accent2, pop);
        hGradient(ctx, 3, 1, W - 6, 3, accent, accent2, 0.12f * pop);
        if (hurt > 0) roundRect(ctx, 0, 0, W, H, argb(WARN, 0.14f * hurt * pop));

        drawFace(ctx, client, t, 7, (H - FACE) / 2, hurt);

        // Name and distance.
        int textW = W - BODY_X - 7;
        String dist = client.player == null || t == client.player ? ""
                : String.format("%.1fm", client.player.distanceTo(t));
        int distW = tr.getWidth(dist);
        String name = tr.trimToWidth(t.getDisplayName().getString(), textW - distW - 4);
        ctx.drawText(tr, name, BODY_X, 7, argb(TEXT, pop), true);
        ctx.drawText(tr, dist, W - 7 - distW, 7, argb(SUBTEXT, pop), false);

        // Health bar: track, damage trail, gradient fill with a highlight on top.
        int barY = 20, barH = 6;
        roundRect(ctx, BODY_X, barY, textW, barH, argb(TRACK_OFF, 0.9f * pop));
        int trailW = Math.round(textW * Math.min(1f, trailHealth / max));
        int fillW = Math.round(textW * Math.min(1f, barHealth / max));
        if (trailW > fillW) ctx.fill(BODY_X + fillW, barY, BODY_X + trailW, barY + barH, argb(0xFFFFFF, 0.55f * pop));
        if (fillW > 0) {
            hGradient(ctx, BODY_X, barY, fillW, barH, accent, accent2, pop);
            ctx.fill(BODY_X, barY, BODY_X + fillW, barY + 2, argb(0xFFFFFF, 0.18f * pop));
        }

        // Health numbers, absorption, and the equipment row on the right.
        int y = 31;
        String hp = String.format("%.1f", health);
        ctx.drawText(tr, hp, BODY_X, y, argb(accent, pop), true);
        int x = BODY_X + tr.getWidth(hp);
        String of = " / " + Math.round(max);
        ctx.drawText(tr, of, x, y, argb(SUBTEXT, pop), false);
        x += tr.getWidth(of);
        float absorption = t.getAbsorptionAmount();
        if (absorption > 0) ctx.drawText(tr, String.format(" +%.0f", absorption), x, y, argb(0xF5C542, pop), false);

        if (absorption > 0) x += tr.getWidth(String.format(" +%.0f", absorption));
        List<ItemStack> gear = gear(t);
        int fit = Math.max(0, (W - 7 - x - 4) / 11);
        if (gear.size() > fit) gear = gear.subList(0, fit);
        float s = 0.625f; // 16px items at 10px
        int ix = W - 7 - gear.size() * 11 + 1;
        for (ItemStack stack : gear) {
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(ix, y - 1);
            ctx.getMatrices().scale(s, s);
            ctx.drawItem(stack, 0, 0);
            ctx.getMatrices().popMatrix();
            ix += 11;
        }
        ctx.getMatrices().popMatrix();
    }

    /** Skin head for players (red tint when hit, squashed a little); entity model or initial otherwise. */
    private void drawFace(DrawContext ctx, MinecraftClient client, LivingEntity t, int x, int y, float hurt) {
        roundRect(ctx, x - 1, y - 1, FACE + 2, FACE + 2, argb(0x000000, 0.35f));
        if (t instanceof AbstractClientPlayerEntity p) {
            float squash = 1f - 0.12f * hurt;
            int tint = argb(Math.round(255 - 120 * hurt) << 16 | Math.round(255 - 170 * hurt) << 8 | Math.round(255 - 170 * hurt), 1f);
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(x + FACE / 2f, y + FACE / 2f);
            ctx.getMatrices().scale(squash, squash);
            PlayerSkinDrawer.draw(ctx, p.getSkin(), -FACE / 2, -FACE / 2, FACE, tint);
            ctx.getMatrices().popMatrix();
        } else if (config().model) {
            // drawEntity takes screen coordinates and ignores the HUD's translate/scale: map them here.
            Vector2f a = ctx.getMatrices().transformPosition(x, y, new Vector2f());
            Vector2f b = ctx.getMatrices().transformPosition(x + FACE, y + FACE, new Vector2f());
            float k = (b.x - a.x) / FACE;
            int size = Math.max(4, Math.round(k * FACE * 0.8f / Math.max(t.getHeight(), t.getWidth())));
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().identity(); // its scissor would otherwise be transformed a second time
            InventoryScreen.drawEntity(ctx, Math.round(a.x), Math.round(a.y), Math.round(b.x), Math.round(b.y), size,
                    0.0625f, (a.x + b.x) / 2f, (a.y + b.y) / 2f, t);
            ctx.getMatrices().popMatrix();
        } else {
            String initial = t.getDisplayName().getString().isEmpty() ? "?"
                    : t.getDisplayName().getString().substring(0, 1).toUpperCase();
            int tw = client.textRenderer.getWidth(initial);
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(x + FACE / 2f, y + FACE / 2f);
            ctx.getMatrices().scale(2f, 2f);
            ctx.drawText(client.textRenderer, initial, -tw / 2, -4, argb(themeColor(0f), 1f), true);
            ctx.getMatrices().popMatrix();
        }
    }

    private static List<ItemStack> gear(LivingEntity t) {
        List<ItemStack> out = new ArrayList<>();
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.MAINHAND, EquipmentSlot.HEAD,
                EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack stack = t.getEquippedStack(slot);
            if (!stack.isEmpty()) out.add(stack);
        }
        return out;
    }
}
