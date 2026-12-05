package dev.bimbimbambam.client.hud;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.feature.ClientState;
import dev.bimbimbambam.client.feature.FeatureSettings.TargetAuraConfig;
import dev.bimbimbambam.client.feature.Theme;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Util;
import net.minecraft.util.math.Vec3d;

/**
 * Target aura: a glowing ring in the theme colors that floats up and down around the entity you
 * last hit, with a fading trail behind it. Purely visual; it reads the same target as the
 * target HUD and never affects what you hit.
 */
public final class TargetAura {
    private static final int SEGMENTS = 64;
    private static final long HOLD_MS = 3000, FADE_MS = 250;

    private final ModSettings settings;
    private LivingEntity last;
    private long appearedAt;

    public TargetAura(ModSettings settings) {
        this.settings = settings;
    }

    public void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(this::render);
    }

    private void render(WorldRenderContext context) {
        TargetAuraConfig c = settings.features.targetAura;
        if (!c.enabled) return;
        LivingEntity t = ClientState.target(HOLD_MS);
        MinecraftClient client = MinecraftClient.getInstance();
        if (t == null || t == client.getCameraEntity() && client.options.getPerspective().isFirstPerson()) {
            last = null;
            return;
        }
        long now = Util.getMeasuringTimeMs();
        if (t != last) {
            last = t;
            appearedAt = now;
        }
        float fade = Math.min(1f, (now - appearedAt) / (float) FADE_MS);

        Vec3d cam = context.worldState().cameraRenderState.pos;
        Vec3d pos = t.getLerpedPos(client.getRenderTickCounter().getTickProgress(true)).subtract(cam);
        float height = t.getHeight();
        float radius = t.getWidth() * 0.75f + 0.15f;

        // Bob between feet and head; the trail points back the way the ring came from.
        double phase = now / 1000.0 * 2.2 * c.speed / 100.0;
        float y = (float) (pos.y + (Math.sin(phase) + 1) / 2 * height);
        float trail = c.trail ? (Math.cos(phase) > 0 ? -1 : 1) * Math.min(0.45f, height * 0.3f)
                * (float) Math.abs(Math.cos(phase)) : 0f;

        MatrixStack matrices = context.matrices();
        VertexConsumerProvider consumers = context.consumers();
        RenderLayer layer = RenderLayers.debugQuads();
        VertexConsumer buf = consumers.getBuffer(layer);
        MatrixStack.Entry entry = matrices.peek();
        float px = (float) pos.x, pz = (float) pos.z;

        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = Math.PI * 2 * i / SEGMENTS, a1 = Math.PI * 2 * (i + 1) / SEGMENTS;
            float x0 = px + (float) Math.cos(a0) * radius, z0 = pz + (float) Math.sin(a0) * radius;
            float x1 = px + (float) Math.cos(a1) * radius, z1 = pz + (float) Math.sin(a1) * radius;
            int rgb = Theme.color(settings.theme, i / (float) SEGMENTS, now);

            // Bright band (both windings, so it shows from inside and outside).
            band(buf, entry, x0, z0, x1, z1, y - 0.02f, y + 0.02f, rgb, 0.95f * fade, 0.95f * fade);
            if (trail != 0) band(buf, entry, x0, z0, x1, z1, y, y + trail, rgb, 0.45f * fade, 0f);
        }
        if (consumers instanceof VertexConsumerProvider.Immediate immediate) immediate.draw(layer);
    }

    /** A vertical quad strip segment from yA (alpha aA) to yB (alpha aB), drawn from both sides. */
    private static void band(VertexConsumer buf, MatrixStack.Entry e, float x0, float z0, float x1, float z1,
                             float yA, float yB, int rgb, float aA, float aB) {
        int ca = color(rgb, aA), cb = color(rgb, aB);
        buf.vertex(e, x0, yA, z0).color(ca);
        buf.vertex(e, x1, yA, z1).color(ca);
        buf.vertex(e, x1, yB, z1).color(cb);
        buf.vertex(e, x0, yB, z0).color(cb);

        buf.vertex(e, x0, yB, z0).color(cb);
        buf.vertex(e, x1, yB, z1).color(cb);
        buf.vertex(e, x1, yA, z1).color(ca);
        buf.vertex(e, x0, yA, z0).color(ca);
    }

    private static int color(int rgb, float alpha) {
        return Math.round(Math.max(0f, Math.min(1f, alpha)) * 255) << 24 | rgb & 0xFFFFFF;
    }
}
