package dev.bimbimbambam.client.module;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import dev.bimbimbambam.client.JumpCirclesSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.Opt;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Jump Circles. A jump is a player leaving the ground with upward velocity between two ticks;
 * each jump spawns a ring at its feet that grows to {@code radius} and fades over {@code lifetimeMs}.
 * Purely local rendering.
 */
public final class JumpCirclesModule extends SimpleModule<JumpCirclesSettings> {
    private static final int SEGMENTS = 48;
    private static final int MAX_CIRCLES = 64;
    private static final float LINE_WIDTH = 2.5f;
    private static final int ACCENT = 0x8B7BFF;

    private record Circle(Vec3d pos, long bornMs, float hue) {}

    private final List<Circle> circles = new ArrayList<>();
    private final Map<Integer, Boolean> wasOnGround = new HashMap<>();

    public JumpCirclesModule(ModSettings root, SettingsStore store) {
        super(root, store, "jumpcircles", Category.RENDER, s -> s.jumpcircles, KeySlot.JUMPCIRCLES_TOGGLE);
    }

    @Override
    protected List<Opt> options() {
        return List.of(
                new Opt.Slider(key("radius"), key("radius.desc"), 0.3, 3.0, 0.1, "%.1f",
                        () -> settings().radius, v -> settings().radius = v),
                new Opt.Slider(key("lifetime"), key("lifetime.desc"), 200, 3000, 100, "%.0fms",
                        () -> settings().lifetimeMs, v -> settings().lifetimeMs = (int) v),
                new Opt.Choice<>(key("color"), key("color.desc"), JumpCirclesSettings.Color.values(),
                        () -> settings().color, v -> settings().color = v),
                new Opt.Toggle(key("others"), key("others.desc"), () -> settings().others, v -> settings().others = v));
    }

    @Override
    protected void onDisable(MinecraftClient client) {
        circles.clear();
        wasOnGround.clear();
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        JumpCirclesSettings s = settings();
        if (!s.enabled || client.world == null || client.player == null) {
            wasOnGround.clear();
            if (client.world == null) circles.clear();
            return;
        }
        Map<Integer, Boolean> seen = new HashMap<>();
        for (PlayerEntity p : client.world.getPlayers()) {
            if (p != client.player && !s.others) continue;
            boolean onGround = p.isOnGround();
            Boolean before = wasOnGround.get(p.getId());
            if (before != null && before && !onGround && p.getVelocity().y > 0) spawn(p.getEntityPos());
            seen.put(p.getId(), onGround);
        }
        wasOnGround.clear();
        wasOnGround.putAll(seen);
    }

    private void spawn(Vec3d pos) {
        if (circles.size() >= MAX_CIRCLES) circles.remove(0);
        long now = System.currentTimeMillis();
        circles.add(new Circle(pos, now, (now % 4000) / 4000f));
    }

    public void render(WorldRenderContext context) {
        JumpCirclesSettings s = settings();
        if (!s.enabled || circles.isEmpty() || context.consumers() == null) return;
        long now = System.currentTimeMillis();
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        VertexConsumer lines = context.consumers().getBuffer(RenderLayers.lines());
        MatrixStack.Entry entry = context.matrices().peek();
        Vector3f normal = new Vector3f();

        for (Iterator<Circle> it = circles.iterator(); it.hasNext(); ) {
            Circle c = it.next();
            float t = (now - c.bornMs()) / (float) s.lifetimeMs;
            if (t >= 1f) {
                it.remove();
                continue;
            }
            float eased = 1f - (1f - t) * (1f - t);
            float r = (float) (s.radius * eased);
            int alpha = Math.round(255 * (1f - t));
            if (r < 0.01f || alpha <= 0) continue;
            float cx = (float) (c.pos().x - cam.x), cy = (float) (c.pos().y - cam.y + 0.02), cz = (float) (c.pos().z - cam.z);
            for (int i = 0; i < SEGMENTS; i++) {
                float a0 = (float) (2 * Math.PI * i / SEGMENTS), a1 = (float) (2 * Math.PI * (i + 1) / SEGMENTS);
                float x0 = cx + r * MathHelper.cos(a0), z0 = cz + r * MathHelper.sin(a0);
                float x1 = cx + r * MathHelper.cos(a1), z1 = cz + r * MathHelper.sin(a1);
                int argb = (alpha << 24) | color(s.color, c.hue() + i / (float) SEGMENTS);
                normal.set(x1 - x0, 0, z1 - z0).normalize();
                lines.vertex(entry, x0, cy, z0).color(argb).normal(entry, normal).lineWidth(LINE_WIDTH);
                lines.vertex(entry, x1, cy, z1).color(argb).normal(entry, normal).lineWidth(LINE_WIDTH);
            }
        }
    }

    private static int color(JumpCirclesSettings.Color mode, float hue) {
        return switch (mode) {
            case RAINBOW -> MathHelper.hsvToRgb(hue - (float) Math.floor(hue), 0.7f, 1f) & 0xFFFFFF;
            case ACCENT -> ACCENT;
            case WHITE -> 0xFFFFFF;
        };
    }
}
