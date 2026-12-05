package dev.bimbimbambam.client.hud;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.feature.FeatureSettings.JumpCirclesConfig;
import dev.bimbimbambam.client.feature.Theme;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Jump circles: a jump is a player leaving the ground with upward velocity between two ticks; each
 * spawns a flat ring at its feet that grows to the configured radius and fades. Local rendering only.
 */
public final class JumpCircles {
    private static final int SEGMENTS = 48, MAX_CIRCLES = 64;

    private record Circle(Vec3d pos, long bornMs, float hue) {}

    private final ModSettings settings;
    private final List<Circle> circles = new ArrayList<>();
    private final Map<Integer, Boolean> wasOnGround = new HashMap<>();

    public JumpCircles(ModSettings settings) {
        this.settings = settings;
    }

    public void register() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        WorldRenderEvents.AFTER_ENTITIES.register(this::render);
    }

    private void tick(MinecraftClient client) {
        JumpCirclesConfig c = settings.features.jumpCircles;
        if (!c.enabled || client.world == null || client.player == null) {
            wasOnGround.clear();
            if (client.world == null || !c.enabled) circles.clear();
            return;
        }
        Map<Integer, Boolean> seen = new HashMap<>();
        for (PlayerEntity p : client.world.getPlayers()) {
            if (p != client.player && !c.others) continue;
            boolean onGround = p.isOnGround();
            Boolean before = wasOnGround.get(p.getId());
            if (before != null && before && !onGround && p.getVelocity().y > 0) spawn(p.getEntityPos());
            seen.put(p.getId(), onGround);
        }
        wasOnGround.clear();
        wasOnGround.putAll(seen);
    }

    /** Also used by the gametest. */
    public void spawn(Vec3d pos) {
        if (circles.size() >= MAX_CIRCLES) circles.remove(0);
        long now = Util.getMeasuringTimeMs();
        circles.add(new Circle(pos, now, (now % 4000) / 4000f));
    }

    private void render(WorldRenderContext context) {
        JumpCirclesConfig c = settings.features.jumpCircles;
        if (!c.enabled || circles.isEmpty() || context.consumers() == null) return;
        long now = Util.getMeasuringTimeMs();
        Vec3d cam = context.worldState().cameraRenderState.pos;
        VertexConsumerProvider consumers = context.consumers();
        RenderLayer layer = RenderLayers.debugQuads();
        VertexConsumer b = consumers.getBuffer(layer);
        MatrixStack.Entry e = context.matrices().peek();
        float maxR = c.radius / 100f;
        for (Iterator<Circle> it = circles.iterator(); it.hasNext(); ) {
            Circle circle = it.next();
            float t = (now - circle.bornMs()) / (float) c.lifetimeMs;
            if (t >= 1f) {
                it.remove();
                continue;
            }
            float eased = 1f - (1f - t) * (1f - t);
            float r = Math.max(0.05f, maxR * eased);
            float alpha = 1f - t;
            float cx = (float) (circle.pos().x - cam.x), cy = (float) (circle.pos().y - cam.y + 0.03),
                    cz = (float) (circle.pos().z - cam.z);
            float width = 0.06f + 0.05f * (1f - t);
            for (int i = 0; i < SEGMENTS; i++) {
                float a0 = (float) (2 * Math.PI * i / SEGMENTS), a1 = (float) (2 * Math.PI * (i + 1) / SEGMENTS);
                int rgb = color(c.color, circle.hue() + i / (float) SEGMENTS, now);
                ring(b, e, cx, cy, cz, r - width, r, a0, a1, color(rgb, 0.9f * alpha), color(rgb, 0.9f * alpha));
                // soft glow inside the ring
                ring(b, e, cx, cy, cz, r * 0.55f, r - width, a0, a1, color(rgb, 0f), color(rgb, 0.3f * alpha));
            }
        }
        if (consumers instanceof VertexConsumerProvider.Immediate immediate) immediate.draw(layer);
    }

    /** A flat ring segment between radii r0 (color c0) and r1 (color c1), drawn from both sides. */
    private static void ring(VertexConsumer b, MatrixStack.Entry e, float cx, float y, float cz, float r0, float r1,
                             float a0, float a1, int c0, int c1) {
        float cos0 = MathHelper.cos(a0), sin0 = MathHelper.sin(a0), cos1 = MathHelper.cos(a1), sin1 = MathHelper.sin(a1);
        float ix0 = cx + r0 * cos0, iz0 = cz + r0 * sin0, ix1 = cx + r0 * cos1, iz1 = cz + r0 * sin1;
        float ox0 = cx + r1 * cos0, oz0 = cz + r1 * sin0, ox1 = cx + r1 * cos1, oz1 = cz + r1 * sin1;
        b.vertex(e, ix0, y, iz0).color(c0);
        b.vertex(e, ix1, y, iz1).color(c0);
        b.vertex(e, ox1, y, oz1).color(c1);
        b.vertex(e, ox0, y, oz0).color(c1);
        b.vertex(e, ox0, y, oz0).color(c1);
        b.vertex(e, ox1, y, oz1).color(c1);
        b.vertex(e, ix1, y, iz1).color(c0);
        b.vertex(e, ix0, y, iz0).color(c0);
    }

    private int color(JumpCirclesConfig.Color mode, float hue, long now) {
        return switch (mode) {
            case RAINBOW -> MathHelper.hsvToRgb(hue - (float) Math.floor(hue), 0.7f, 1f) & 0xFFFFFF;
            case THEME -> Theme.color(settings.theme, hue % 1f, now) & 0xFFFFFF;
            case WHITE -> 0xFFFFFF;
        };
    }

    private static int color(int rgb, float alpha) {
        return Math.round(Math.max(0f, Math.min(1f, alpha)) * 255) << 24 | rgb & 0xFFFFFF;
    }
}
