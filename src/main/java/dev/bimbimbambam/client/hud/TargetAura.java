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
 * Target aura: a theme-colored effect around the entity you last hit. Purely visual; it reads
 * the same target as the target HUD and never affects what you hit.
 * <ul>
 *   <li>RING: a glowing ring floating up and down, with a fading trail.</li>
 *   <li>ORBIT: three glowing orbs circling the target, each with a tail.</li>
 *   <li>HALO: a spinning halo above the head.</li>
 *   <li>PULSE: rings expanding from the feet like ripples.</li>
 *   <li>HELIX: a double helix of sparks winding up the body.</li>
 * </ul>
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

    /** Everything one frame needs, relative to the camera. */
    private record Frame(VertexConsumer buf, MatrixStack.Entry e, float x, float y, float z, float height, float radius,
                         double time, long now, float alpha) {}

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
        VertexConsumerProvider consumers = context.consumers();
        RenderLayer layer = RenderLayers.debugQuads();
        Frame f = new Frame(consumers.getBuffer(layer), context.matrices().peek(), (float) pos.x, (float) pos.y,
                (float) pos.z, t.getHeight(), t.getWidth() * 0.75f + 0.15f, now / 1000.0 * c.speed / 100.0, now, fade);

        switch (c.style) {
            case RING -> ring(f, c.trail);
            case ORBIT -> orbit(f, c.trail);
            case HALO -> halo(f);
            case PULSE -> pulse(f);
            case HELIX -> helix(f);
        }
        if (consumers instanceof VertexConsumerProvider.Immediate immediate) immediate.draw(layer);
    }

    // ------------------------------------------------------------ styles

    private void ring(Frame f, boolean trail) {
        double phase = f.time() * 2.2;
        float y = f.y() + (float) ((Math.sin(phase) + 1) / 2 * f.height());
        float tail = trail ? (Math.cos(phase) > 0 ? -1 : 1) * Math.min(0.45f, f.height() * 0.3f)
                * (float) Math.abs(Math.cos(phase)) : 0f;
        circle(f, f.radius(), y, 0.02f, 0.95f, tail, 0.45f, 0f);
    }

    private void orbit(Frame f, boolean trail) {
        int orbs = 3, tailLen = trail ? 7 : 1;
        for (int o = 0; o < orbs; o++) {
            for (int k = tailLen - 1; k >= 0; k--) {
                double angle = f.time() * 3.0 + o * Math.PI * 2 / orbs - k * 0.13;
                float y = f.y() + f.height() * (0.5f + 0.3f * (float) Math.sin(angle * 1.5 + o));
                float px = f.x() + (float) Math.cos(angle) * f.radius() * 1.1f;
                float pz = f.z() + (float) Math.sin(angle) * f.radius() * 1.1f;
                float size = 0.09f * (1f - k / (float) (tailLen + 1));
                int rgb = Theme.color(settings.theme, o / (float) orbs, f.now());
                orb(f, px, y, pz, size, rgb, (k == 0 ? 0.95f : 0.55f * (1f - k / (float) tailLen)));
                if (k == 0) orb(f, px, y, pz, size * 1.9f, rgb, 0.18f); // glow
            }
        }
    }

    private void halo(Frame f) {
        float y = f.y() + f.height() + 0.22f + 0.04f * (float) Math.sin(f.time() * 3);
        float r = Math.max(0.25f, f.radius() * 0.55f);
        circle(f, r, y, 0.025f, 0.95f, 0f, 0f, (float) f.time());
        circle(f, r, y, 0.08f, 0.22f, 0f, 0f, (float) f.time()); // soft glow band
    }

    private void pulse(Frame f) {
        int rings = 3;
        for (int i = 0; i < rings; i++) {
            float p = (float) ((f.time() * 0.8 + i / (float) rings) % 1.0);
            float r = 0.2f + p * f.radius() * 1.6f;
            circle(f, r, f.y() + 0.03f, 0.015f, 0.9f * (1f - p), 0.12f * (1f - p), 0.35f * (1f - p), i * 0.33f);
        }
    }

    private void helix(Frame f) {
        int points = 26;
        for (int strand = 0; strand < 2; strand++) {
            for (int i = 0; i < points; i++) {
                float t = i / (float) (points - 1);
                double angle = f.time() * 2.5 + t * Math.PI * 3 + strand * Math.PI;
                float px = f.x() + (float) Math.cos(angle) * f.radius();
                float pz = f.z() + (float) Math.sin(angle) * f.radius();
                float y = f.y() + t * f.height();
                // A bright spark runs up each strand.
                float spark = (float) Math.max(0, 1 - Math.abs(((f.time() * 0.7 + strand * 0.5) % 1.0) - t) * 6);
                int rgb = Theme.color(settings.theme, t, f.now());
                orb(f, px, y, pz, 0.035f + 0.04f * spark, rgb, 0.45f + 0.5f * spark);
            }
        }
    }

    // ------------------------------------------------------------ geometry

    /**
     * A horizontal circle at height {@code y}: a band {@code thick} tall at {@code alpha}, plus an
     * optional tail {@code tail} tall fading from {@code tailAlpha} to 0. {@code spin} rotates the colors.
     */
    private void circle(Frame f, float r, float y, float thick, float alpha, float tail, float tailAlpha, float spin) {
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = Math.PI * 2 * i / SEGMENTS, a1 = Math.PI * 2 * (i + 1) / SEGMENTS;
            float x0 = f.x() + (float) Math.cos(a0) * r, z0 = f.z() + (float) Math.sin(a0) * r;
            float x1 = f.x() + (float) Math.cos(a1) * r, z1 = f.z() + (float) Math.sin(a1) * r;
            int rgb = Theme.color(settings.theme, (i / (float) SEGMENTS + spin) % 1f, f.now());
            band(f, x0, z0, x1, z1, y - thick, y + thick, rgb, alpha * f.alpha(), alpha * f.alpha());
            if (tail != 0) band(f, x0, z0, x1, z1, y, y + tail, rgb, tailAlpha * f.alpha(), 0f);
        }
    }

    /** A glowing point: three crossed squares, visible from every angle. */
    private static void orb(Frame f, float x, float y, float z, float s, int rgb, float alpha) {
        int c = color(rgb, alpha * f.alpha());
        VertexConsumer b = f.buf();
        MatrixStack.Entry e = f.e();
        quad(b, e, c, x - s, y - s, z, x + s, y - s, z, x + s, y + s, z, x - s, y + s, z);
        quad(b, e, c, x, y - s, z - s, x, y - s, z + s, x, y + s, z + s, x, y + s, z - s);
        quad(b, e, c, x - s, y, z - s, x + s, y, z - s, x + s, y, z + s, x - s, y, z + s);
    }

    /** Quad drawn from both sides. */
    private static void quad(VertexConsumer b, MatrixStack.Entry e, int c, float x0, float y0, float z0, float x1,
                             float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3) {
        b.vertex(e, x0, y0, z0).color(c);
        b.vertex(e, x1, y1, z1).color(c);
        b.vertex(e, x2, y2, z2).color(c);
        b.vertex(e, x3, y3, z3).color(c);
        b.vertex(e, x3, y3, z3).color(c);
        b.vertex(e, x2, y2, z2).color(c);
        b.vertex(e, x1, y1, z1).color(c);
        b.vertex(e, x0, y0, z0).color(c);
    }

    /** A vertical strip segment from yA (alpha aA) to yB (alpha aB), drawn from both sides. */
    private static void band(Frame f, float x0, float z0, float x1, float z1, float yA, float yB, int rgb, float aA,
                             float aB) {
        int ca = color(rgb, aA), cb = color(rgb, aB);
        VertexConsumer b = f.buf();
        MatrixStack.Entry e = f.e();
        b.vertex(e, x0, yA, z0).color(ca);
        b.vertex(e, x1, yA, z1).color(ca);
        b.vertex(e, x1, yB, z1).color(cb);
        b.vertex(e, x0, yB, z0).color(cb);

        b.vertex(e, x0, yB, z0).color(cb);
        b.vertex(e, x1, yB, z1).color(cb);
        b.vertex(e, x1, yA, z1).color(ca);
        b.vertex(e, x0, yA, z0).color(ca);
    }

    private static int color(int rgb, float alpha) {
        return Math.round(Math.max(0f, Math.min(1f, alpha)) * 255) << 24 | rgb & 0xFFFFFF;
    }
}
