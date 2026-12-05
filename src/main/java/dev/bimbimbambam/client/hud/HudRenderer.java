package dev.bimbimbambam.client.hud;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayList;
import java.util.List;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.feature.ClientState;
import dev.bimbimbambam.client.feature.FeatureSettings.CrosshairConfig;
import dev.bimbimbambam.client.feature.FeatureSettings.HudConfig;
import dev.bimbimbambam.client.feature.Theme;
import dev.bimbimbambam.client.module.hud.HudModule;
import dev.bimbimbambam.client.module.hud.HudModule.Size;
import dev.bimbimbambam.client.ui.HudEditorScreen;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.hit.HitResult;

/**
 * Draws every enabled HUD module, the toggle notifications, and the custom crosshair.
 * Registered once through Fabric's HUD element registry; no mixin into InGameHud.
 */
public final class HudRenderer {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("bimbimbambam");
    private final ModSettings settings;
    /** Diagnostics for "the HUD does not show": what the HUD did in the current world. */
    private long frames, lastReport, worldTicks;
    private String lastState = "";
    /** Elements drawn in the last frame (0 when the HUD was skipped); read by the gametest. */
    private int drawn;
    private final List<HudModule<?>> elements;

    public HudRenderer(ModSettings settings, List<HudModule<?>> elements) {
        this.settings = settings;
        this.elements = List.copyOf(elements);
    }

    public List<HudModule<?>> elements() {
        return elements;
    }

    public void register() {
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.of("bimbimbambam", "hud"), this::renderHud);
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (ctx, tick) -> {
            if (settings.features.crosshair.enabled) renderCrosshair(ctx);
            else vanilla.render(ctx, tick);
        });
    }

    // ------------------------------------------------------------ HUD elements

    private void renderHud(DrawContext ctx, RenderTickCounter tick) {
        MinecraftClient client = MinecraftClient.getInstance();
        frames++;
        drawn = 0;
        // Only the full F3 screen hides the HUD. shouldShowDebugHud() is also true when a single debug
        // entry (e.g. the FPS line) is set to "always show", which hid the whole HUD for those players.
        if (client.options.hudHidden || f3Open(client)) return;
        // The editor draws its own previews on top; drawing here too would double them.
        if (client.currentScreen instanceof HudEditorScreen) return;

        TextRenderer tr = client.textRenderer;
        List<Placed> placed = layout(ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(), client, tr, elements, false);
        report(ctx, placed);
        drawn = placed.size();
        for (Placed p : placed) {
            draw(ctx, client, tr, p, false);
        }
        if (settings.features.notifications.enabled) renderNotifications(ctx, client, tr);
    }

    public int drawn() {
        return drawn;
    }

    static boolean f3Open(MinecraftClient client) {
        return client.debugHudEntryList.isF3Enabled();
    }

    /** Logs what the HUD draws whenever that changes (at most every 2 s), for bug reports. */
    private void report(DrawContext ctx, List<Placed> placed) {
        long now = Util.getMeasuringTimeMs();
        if (now - lastReport < 2000) return;
        lastReport = now;
        StringBuilder key = new StringBuilder(ctx.getScaledWindowWidth() + "x" + ctx.getScaledWindowHeight());
        for (Placed p : placed) key.append(' ').append(p.module().id());
        if (key.toString().equals(lastState)) return;
        lastState = key.toString();
        StringBuilder sb = new StringBuilder();
        for (Placed p : placed) {
            sb.append(p.module().id()).append('@').append(p.rect().x()).append(',').append(p.rect().y())
                    .append(' ').append(p.rect().w()).append('x').append(p.rect().h()).append("; ");
        }
        LOG.info("[HUD] screen {}x{}, {} element(s): {}", ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(),
                placed.size(), sb);
    }

    /** Called every client tick: warns once if the HUD callback never runs in a world. */
    public void tick(MinecraftClient client) {
        if (client.world == null) {
            worldTicks = 0;
            frames = 0;
            return;
        }
        if (++worldTicks != 100) return;
        StringBuilder on = new StringBuilder();
        for (HudModule<?> m : elements) {
            if (m.config().enabled) on.append(m.id()).append(' ');
        }
        LOG.info("[HUD] 5 s in world: {} frame(s), hudHidden={}, debug={}, screen={}, enabled: {}", frames,
                client.options.hudHidden, f3Open(client),
                client.currentScreen == null ? "none" : client.currentScreen.getClass().getSimpleName(), on);
        if (frames == 0) {
            LOG.warn("[HUD] not drawn after 5 s in a world: another mod may have replaced Minecraft's HUD layers");
        }
    }

    /** An element measured and positioned for this frame. */
    public record Placed(HudModule<?> module, Size size, Rect rect) {}

    private static final int MARGIN = 2, STACK_GAP = 2;

    /**
     * Measures every enabled element once and gives it a screen rect. Placed elements use their
     * stored position; the rest are stacked top-down in the left or right column, wrapping into
     * a further column when one runs out of height.
     */
    public static List<Placed> layout(int screenW, int screenH, MinecraftClient client, TextRenderer tr,
                                      List<HudModule<?>> elements, boolean preview) {
        List<Placed> out = new ArrayList<>();
        int leftX = MARGIN, leftY = MARGIN, leftColW = 0;
        int rightX = MARGIN, rightY = MARGIN, rightColW = 0;
        for (HudModule<?> m : elements) {
            if (!m.isEnabled()) continue;
            Size size = m.measure(client, tr, preview);
            if (size == null) continue;
            HudConfig c = m.config();
            Rect r;
            if (c.placed) {
                r = bounds(screenW, screenH, c, size);
            } else {
                float s = c.scale / 100f;
                int w = Math.round(size.w() * s), h = Math.round(size.h() * s);
                if (c.x < 0.5f) {
                    if (leftY > MARGIN && leftY + h > screenH - MARGIN) {
                        leftX += leftColW + STACK_GAP;
                        leftY = MARGIN;
                        leftColW = 0;
                    }
                    r = new Rect(leftX, leftY, w, h);
                    leftY += h + STACK_GAP;
                    leftColW = Math.max(leftColW, w);
                } else {
                    if (rightY > MARGIN && rightY + h > screenH - MARGIN) {
                        rightX += rightColW + STACK_GAP;
                        rightY = MARGIN;
                        rightColW = 0;
                    }
                    r = new Rect(screenW - rightX - w, rightY, w, h);
                    rightY += h + STACK_GAP;
                    rightColW = Math.max(rightColW, w);
                }
            }
            out.add(new Placed(m, size, r));
        }
        return out;
    }

    /** Draws one laid-out element: translate to its rect, apply its scale, render at (0, 0). */
    public static void draw(DrawContext ctx, MinecraftClient client, TextRenderer tr, Placed p, boolean preview) {
        float s = p.module().config().scale / 100f;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(p.rect().x(), p.rect().y());
        ctx.getMatrices().scale(s, s);
        p.module().render(ctx, client, tr, p.size(), preview);
        ctx.getMatrices().popMatrix();
    }

    /** Screen rect of a placed element from its fractional position (see {@link HudConfig}). */
    public static Rect bounds(int screenW, int screenH, HudConfig c, Size size) {
        float s = c.scale / 100f;
        int w = Math.round(size.w() * s), h = Math.round(size.h() * s);
        int x = Math.round(c.x * Math.max(0, screenW - w));
        int y = Math.round(c.y * Math.max(0, screenH - h));
        return new Rect(x, y, w, h);
    }

    // ------------------------------------------------------------ notifications

    private void renderNotifications(DrawContext ctx, MinecraftClient client, TextRenderer tr) {
        long now = Util.getMeasuringTimeMs();
        int y = ctx.getScaledWindowHeight() - 52;
        int right = ctx.getScaledWindowWidth() - 6;
        var list = ClientState.notifications();
        var it = list.descendingIterator(); // newest at the bottom
        while (it.hasNext()) {
            ClientState.Notification n = it.next();
            float age = now - n.createdAt();
            float in = easeOut(Math.min(1f, age / 180f));
            float out = Math.min(1f, (ClientState.NOTIFICATION_MS - age) / 250f);
            float a = Math.max(0f, Math.min(in, out));

            Text state = Text.translatable(n.on() ? "bimbimbambam.gui.on" : "bimbimbambam.gui.off");
            int w = 10 + uiWidth(tr, n.text()) + 8 + uiWidth(tr, state) + 8;
            int x = right - Math.round(w * a);
            int h = 18;
            roundRect(ctx, x, y - h, w, h, argb(PANEL, 0.85f * a));
            int color = n.on() ? Theme.color(settings.theme, 0f, now) : TRACK_OFF;
            ctx.fill(x, y - h + 2, x + 2, y - 2, argb(color, a));
            uiText(ctx, tr, n.text(), x + 8, y - h + 5, argb(TEXT, a), false);
            uiText(ctx, tr, state, x + w - 8 - uiWidth(tr, state), y - h + 5,
                    argb(n.on() ? color : SUBTEXT, a), false);
            // Bottom progress line shrinking with the remaining time.
            float left = 1f - age / ClientState.NOTIFICATION_MS;
            ctx.fill(x + 2, y - 1, x + 2 + Math.round((w - 4) * left), y, argb(color, 0.8f * a));
            y -= h + 3;
        }
    }

    // ------------------------------------------------------------ crosshair

    private void renderCrosshair(DrawContext ctx) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!client.options.getPerspective().isFirstPerson() || client.options.hudHidden) return;
        if (client.player != null && client.player.isSpectator()) return;

        CrosshairConfig c = settings.features.crosshair;
        HitResult hit = client.crosshairTarget;
        boolean onEntity = hit != null && hit.getType() == HitResult.Type.ENTITY;
        int rgb = c.highlightTarget && onEntity ? Theme.color(settings.theme, 0f, Util.getMeasuringTimeMs()) : c.color;
        int color = argb(rgb, 1f);
        int outline = argb(0x000000, 0.75f);
        int cx = ctx.getScaledWindowWidth() / 2, cy = ctx.getScaledWindowHeight() / 2;
        int t = c.thickness, half = t / 2;

        switch (c.style) {
            case CROSS, PLUS_DOT -> {
                // left, right, up, down arms
                arm(ctx, c, cx - c.gap - c.size, cy - half, c.size, t, color, outline);
                arm(ctx, c, cx + c.gap + (t % 2 == 0 ? 0 : 1), cy - half, c.size, t, color, outline);
                arm(ctx, c, cx - half, cy - c.gap - c.size, t, c.size, color, outline);
                arm(ctx, c, cx - half, cy + c.gap + (t % 2 == 0 ? 0 : 1), t, c.size, color, outline);
                if (c.style == CrosshairConfig.Style.PLUS_DOT) arm(ctx, c, cx - half, cy - half, t, t, color, outline);
            }
            case DOT -> {
                int d = Math.max(2, t + 1);
                arm(ctx, c, cx - d / 2, cy - d / 2, d, d, color, outline);
            }
            case CIRCLE -> {
                int r = c.gap + c.size / 2 + 1;
                // Outline pass first, so it never covers a neighbouring colored dot.
                for (int pass = c.outline ? 0 : 1; pass < 2; pass++) {
                    for (int deg = 0; deg < 360; deg += 6) {
                        double rad = Math.toRadians(deg);
                        int px = cx + (int) Math.round(Math.cos(rad) * r);
                        int py = cy + (int) Math.round(Math.sin(rad) * r);
                        if (pass == 0) ctx.fill(px - 1, py - 1, px + t + 1, py + t + 1, outline);
                        else ctx.fill(px, py, px + t, py + t, color);
                    }
                }
                arm(ctx, c, cx, cy, 1, 1, color, outline);
            }
        }
    }

    private static void arm(DrawContext ctx, CrosshairConfig c, int x, int y, int w, int h, int color, int outline) {
        if (c.outline) ctx.fill(x - 1, y - 1, x + w + 1, y + h + 1, outline);
        ctx.fill(x, y, x + w, y + h, color);
    }
}
