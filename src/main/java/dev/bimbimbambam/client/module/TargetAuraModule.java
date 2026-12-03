package dev.bimbimbambam.client.module;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.TargetAuraSettings;
import dev.bimbimbambam.client.TargetTracker;
import dev.bimbimbambam.client.ui.Opt;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Target Aura. A line effect around the last thing you hit, following its interpolated position;
 * fades in on the hit and out {@link TargetAuraSettings#timeoutSec} after the last one.
 * <ul>
 *   <li>RING: a ring bobbing from feet to head with a soft trail behind it.</li>
 *   <li>HALO: a gently bobbing double halo above the head with twinkles.</li>
 *   <li>ORBIT: three little stars circling the body, each with a fading tail.</li>
 *   <li>HEARTS: heart outlines that pop out around the target and float up.</li>
 *   <li>SPIRAL: a slowly turning double helix.</li>
 * </ul>
 * Client-side only; nobody else sees it.
 */
public final class TargetAuraModule extends SimpleModule<TargetAuraSettings> {
    private static final float LINE_WIDTH = 2.5f;
    private static final int SEG = 48;

    private record Heart(double angle, double height, long born, float hue) {}

    private final List<Heart> hearts = new ArrayList<>();
    private LivingEntity shown;
    private float alpha;
    private long lastFrame, nextHeart;

    // per-frame drawing state
    private VertexConsumer lines;
    private MatrixStack.Entry entry;
    private final Vector3f normal = new Vector3f();
    private float fade;

    public TargetAuraModule(ModSettings root, SettingsStore store) {
        super(root, store, "targetaura", Category.RENDER, s -> s.targetaura, KeySlot.TARGETAURA_TOGGLE);
    }

    @Override
    protected List<Opt> options() {
        return List.of(
                new Opt.Choice<>(key("style"), key("style.desc"), TargetAuraSettings.Style.values(),
                        () -> settings().style, v -> settings().style = v),
                new Opt.Choice<>(key("palette"), key("palette.desc"), TargetAuraSettings.Palette.values(),
                        () -> settings().palette, v -> settings().palette = v),
                new Opt.Slider(key("speed"), key("speed.desc"), 0.25, 3.0, 0.25, "%.2fx",
                        () -> settings().speed, v -> settings().speed = v),
                new Opt.Slider(key("size"), key("size.desc"), 0.5, 2.0, 0.1, "%.1fx",
                        () -> settings().size, v -> settings().size = v),
                new Opt.Slider(key("timeout"), key("timeout.desc"), 2, 30, 1, "%.0f초",
                        () -> settings().timeoutSec, v -> settings().timeoutSec = (int) v));
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    public void render(WorldRenderContext context) {
        TargetAuraSettings s = settings();
        MinecraftClient client = MinecraftClient.getInstance();
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 16f : Math.min(100f, now - lastFrame);
        lastFrame = now;
        if (!s.enabled || client.world == null || context.consumers() == null) {
            shown = null;
            alpha = 0f;
            hearts.clear();
            return;
        }
        LivingEntity live = TargetTracker.get(s.timeoutSec * 1000L);
        if (live != null && live != shown) {
            shown = live;
            hearts.clear();
        }
        alpha += ((live != null ? 1f : 0f) - alpha) * Math.min(1f, dt / 140f);
        LivingEntity e = shown;
        if (e == null || alpha < 0.01f || e.getEntityWorld() != client.world) {
            if (alpha < 0.01f) shown = null;
            return;
        }

        Camera camera = client.gameRenderer.getCamera();
        Vec3d cam = camera.getCameraPos();
        float tickDelta = client.getRenderTickCounter().getTickProgress(true);
        Vec3d p = e.getLerpedPos(tickDelta);
        float cx = (float) (p.x - cam.x), cy = (float) (p.y - cam.y), cz = (float) (p.z - cam.z);
        float h = e.getHeight();
        float r = (float) ((e.getWidth() * 0.5 + 0.25) * s.size);
        float time = (float) ((now % 600_000L) / 1000.0 * s.speed);

        lines = context.consumers().getBuffer(RenderLayers.lines());
        entry = context.matrices().peek();
        fade = alpha;
        switch (s.style) {
            case RING -> ring(cx, cy, cz, r, h, time);
            case HALO -> halo(cx, cy, cz, r, h, time);
            case ORBIT -> orbit(cx, cy, cz, r, h, time, camera);
            case HEARTS -> hearts(cx, cy, cz, r, h, now, camera);
            case SPIRAL -> spiral(cx, cy, cz, r, h, time);
        }
        lines = null;
        entry = null;
    }

    // ---------------------------------------------------------------- styles

    private void ring(float cx, float cy, float cz, float r, float h, float time) {
        float k = (MathHelper.sin(time * 2.2f) + 1f) / 2f;
        float y = cy + 0.05f + k * (h - 0.1f);
        float dir = MathHelper.cos(time * 2.2f) >= 0 ? -1f : 1f; // trail lags behind the motion
        for (int j = 7; j >= 0; j--) {
            float trailA = j == 0 ? 1f : 0.45f * (1f - j / 8f) * (1f - j / 8f);
            circle(cx, y + dir * j * 0.045f, cz, r, trailA, time * 0.08f);
        }
    }

    private void halo(float cx, float cy, float cz, float r, float h, float time) {
        float y = cy + h + 0.22f + MathHelper.sin(time * 2f) * 0.05f;
        float pulse = 0.5f + 0.5f * MathHelper.sin(time * 3f);
        circle(cx, y, cz, r * 0.55f, 1f, time * 0.1f);
        circle(cx, y + 0.01f, cz, r * (0.62f + 0.05f * pulse), 0.35f + 0.25f * pulse, time * 0.1f + 0.3f);
        for (int i = 0; i < 4; i++) { // twinkles riding the halo
            float ang = time * 1.4f + i * MathHelper.PI / 2f;
            float tw = 0.5f + 0.5f * MathHelper.sin(time * 5f + i * 1.7f);
            float tx = cx + MathHelper.cos(ang) * r * 0.75f, tz = cz + MathHelper.sin(ang) * r * 0.75f;
            float sz = 0.035f + 0.03f * tw;
            int c = color(i / 4f + time * 0.1f);
            line(tx - sz, y, tz, tx + sz, y, tz, c, tw);
            line(tx, y - sz, tz, tx, y + sz, tz, c, tw);
            line(tx, y, tz - sz, tx, y, tz + sz, c, tw);
        }
    }

    private void orbit(float cx, float cy, float cz, float r, float h, float time, Camera camera) {
        for (int k = 0; k < 3; k++) {
            float phase = k * MathHelper.TAU / 3f;
            int c = color(k / 3f + time * 0.05f);
            float px = 0, py = 0, pz = 0;
            for (int j = 0; j <= 14; j++) { // tail: where the star was a moment ago
                float t = time - j * 0.035f;
                float ang = t * 2.4f + phase;
                float x = cx + MathHelper.cos(ang) * r;
                float z = cz + MathHelper.sin(ang) * r;
                float y = cy + h * (0.25f + 0.25f * (MathHelper.sin(t * 1.3f + phase) + 1f));
                if (j == 0) star(x, y, z, 0.09f, c, 1f, camera, t * 3f);
                else line(px, py, pz, x, y, z, c, 0.7f * (1f - j / 15f));
                px = x;
                py = y;
                pz = z;
            }
        }
    }

    private void hearts(float cx, float cy, float cz, float r, float h, long now, Camera camera) {
        double spd = settings().speed;
        if (now >= nextHeart) {
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            hearts.add(new Heart(rnd.nextDouble() * Math.PI * 2, 0.2 + rnd.nextDouble() * h * 0.7, now, rnd.nextFloat()));
            nextHeart = now + (long) (240 / spd);
        }
        long life = (long) (1500 / Math.max(0.5, spd));
        for (Iterator<Heart> it = hearts.iterator(); it.hasNext(); ) {
            Heart ht = it.next();
            float t = (now - ht.born()) / (float) life;
            if (t >= 1f) {
                it.remove();
                continue;
            }
            float a = t < 0.15f ? t / 0.15f : 1f - (t - 0.15f) / 0.85f;
            float rad = r * (0.9f + 0.4f * t);
            float x = cx + (float) Math.cos(ht.angle()) * rad;
            float z = cz + (float) Math.sin(ht.angle()) * rad;
            float y = cy + (float) ht.height() + t * 0.7f;
            float size = 0.10f + 0.05f * dev.bimbimbambam.client.ui.UiFx.backOut(Math.min(1f, t * 4f));
            heart(x, y, z, size, color(ht.hue()), a, camera);
        }
    }

    private void spiral(float cx, float cy, float cz, float r, float h, float time) {
        int n = 64;
        for (int strand = 0; strand < 2; strand++) {
            float off = strand * MathHelper.PI;
            for (int i = 0; i < n; i++) {
                float u0 = i / (float) n, u1 = (i + 1) / (float) n;
                float a0 = time * 1.6f + u0 * MathHelper.TAU * 1.5f + off, a1 = time * 1.6f + u1 * MathHelper.TAU * 1.5f + off;
                float edge = Math.min(1f, Math.min(u0, 1f - u0) * 6f);
                line(cx + MathHelper.cos(a0) * r, cy + u0 * h, cz + MathHelper.sin(a0) * r,
                        cx + MathHelper.cos(a1) * r, cy + u1 * h, cz + MathHelper.sin(a1) * r,
                        color(u0 * 0.6f + strand * 0.5f + time * 0.05f), edge);
            }
        }
    }

    // ---------------------------------------------------------------- shapes

    private void circle(float cx, float y, float cz, float r, float a, float hueShift) {
        for (int i = 0; i < SEG; i++) {
            float a0 = MathHelper.TAU * i / SEG, a1 = MathHelper.TAU * (i + 1) / SEG;
            line(cx + r * MathHelper.cos(a0), y, cz + r * MathHelper.sin(a0),
                    cx + r * MathHelper.cos(a1), y, cz + r * MathHelper.sin(a1), color(i / (float) SEG + hueShift), a);
        }
    }

    /** Four-point star facing the camera. */
    private void star(float x, float y, float z, float s, int c, float a, Camera camera, float spin) {
        Vector3f right = new Vector3f(camera.getDiagonalPlane()).negate(), up = new Vector3f(camera.getVerticalPlane());
        float px = 0, py = 0, pz = 0;
        for (int i = 0; i <= 8; i++) {
            float ang = spin + i * MathHelper.PI / 4f;
            float rad = i % 2 == 0 ? s : s * 0.35f;
            float u = MathHelper.cos(ang) * rad, v = MathHelper.sin(ang) * rad;
            float qx = x + right.x * u + up.x * v, qy = y + right.y * u + up.y * v, qz = z + right.z * u + up.z * v;
            if (i > 0) line(px, py, pz, qx, qy, qz, c, a);
            px = qx;
            py = qy;
            pz = qz;
        }
    }

    /** Heart outline facing the camera (classic parametric heart). */
    private void heart(float x, float y, float z, float s, int c, float a, Camera camera) {
        Vector3fc diag = camera.getDiagonalPlane();
        Vector3f right = new Vector3f(diag).negate(), up = new Vector3f(camera.getVerticalPlane());
        int n = 28;
        float px = 0, py = 0, pz = 0;
        for (int i = 0; i <= n; i++) {
            double t = Math.PI * 2 * i / n;
            float u = (float) (16 * Math.pow(Math.sin(t), 3)) / 16f * s;
            float v = (float) (13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t)) / 16f * s;
            float qx = x + right.x * u + up.x * v, qy = y + right.y * u + up.y * v, qz = z + right.z * u + up.z * v;
            if (i > 0) line(px, py, pz, qx, qy, qz, c, a);
            px = qx;
            py = qy;
            pz = qz;
        }
    }

    private void line(float x0, float y0, float z0, float x1, float y1, float z1, int rgb, float a) {
        float alpha = a * fade;
        if (alpha <= 0.01f) return;
        normal.set(x1 - x0, y1 - y0, z1 - z0);
        if (normal.lengthSquared() < 1e-10f) return;
        normal.normalize();
        int argb = (Math.round(Math.min(1f, alpha) * 255) << 24) | (rgb & 0xFFFFFF);
        lines.vertex(entry, x0, y0, z0).color(argb).normal(entry, normal).lineWidth(LINE_WIDTH);
        lines.vertex(entry, x1, y1, z1).color(argb).normal(entry, normal).lineWidth(LINE_WIDTH);
    }

    private int color(float u) {
        u = u - (float) Math.floor(u);
        return switch (settings().palette) {
            case PASTEL -> MathHelper.hsvToRgb(u, 0.38f, 1f) & 0xFFFFFF;
            case THEME -> ArrayListModule.pastel(u);
            case PINK -> 0xFFA6C9;
            case LAVENDER -> 0xC4A8FF;
            case SKY -> 0x9CC9FF;
            case MINT -> 0xA8EBD6;
            case WHITE -> 0xFFFFFF;
        };
    }
}
