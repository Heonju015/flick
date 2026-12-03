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
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.util.Identifier;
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
 *   <li>GHOST: three comets on tilted orbits with tapering tails.</li>
 *   <li>ATOM: three tilted ellipses with an electron star on each.</li>
 *   <li>CRYSTALS: six spinning octahedra circling the waist.</li>
 *   <li>CORNERS: target brackets facing you, turning and breathing.</li>
 *   <li>PULSE: ripples spreading from the feet.</li>
 *   <li>SAKURA: blossom petals drifting down and swaying.</li>
 *   <li>SOUL: glowing orbs on tilted orbits trailing soft light (textured sprites).</li>
 *   <li>MARKER: a rotating, breathing target marker facing you.</li>
 *   <li>PLUMBOB: a spinning diamond above the head.</li>
 *   <li>BUBBLES: soap bubbles rising and popping.</li>
 *   <li>SNOW: snowflakes drifting down.</li>
 *   <li>WINGS: angel wings on the back, flapping.</li>
 *   <li>FIREFLY: twinkling glow sprites drifting around.</li>
 * </ul>
 * Line width is {@link TargetAuraSettings#thickness} pixels, with an optional soft glow pass under
 * each line. Client-side only; nobody else sees it.
 */
public final class TargetAuraModule extends SimpleModule<TargetAuraSettings> {
    private static final int SEG = 48;

    private record Heart(double angle, double height, long born, float hue) {}

    private final List<Heart> hearts = new ArrayList<>();
    private LivingEntity shown;
    private float alpha;
    private long lastFrame, nextHeart;

    // per-frame drawing state
    private VertexConsumerProvider consumers;
    private Camera cam;
    private static final Identifier GLOW = Identifier.of("bimbimbambam", "textures/aura/glow.png");
    private static final Identifier MARKER = Identifier.of("bimbimbambam", "textures/aura/marker.png");
    private static final Identifier BUBBLE = Identifier.of("bimbimbambam", "textures/aura/bubble.png");
    private final List<Heart> bubbles = new ArrayList<>();
    private long nextBubble;
    private MatrixStack.Entry entry;
    private final Vector3f normal = new Vector3f();
    private float fade, width = 5f, taper = 1f;
    private boolean glow;
    private final List<Heart> petals = new ArrayList<>();
    private long nextPetal;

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
                new Opt.Slider(key("thickness"), key("thickness.desc"), 1, 12, 0.5, "%.1f",
                        () -> settings().thickness, v -> settings().thickness = v),
                new Opt.Toggle(key("glow"), key("glow.desc"), () -> settings().glow, v -> settings().glow = v),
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
            petals.clear();
            bubbles.clear();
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

        consumers = context.consumers();
        this.cam = camera;
        entry = context.matrices().peek();
        fade = alpha;
        width = (float) s.thickness;
        glow = s.glow;
        switch (s.style) {
            case RING -> ring(cx, cy, cz, r, h, time);
            case HALO -> halo(cx, cy, cz, r, h, time);
            case ORBIT -> orbit(cx, cy, cz, r, h, time, camera);
            case HEARTS -> hearts(cx, cy, cz, r, h, now, camera);
            case SPIRAL -> spiral(cx, cy, cz, r, h, time);
            case GHOST -> ghost(cx, cy, cz, r, h, time, camera);
            case ATOM -> atom(cx, cy, cz, r, h, time, camera);
            case CRYSTALS -> crystals(cx, cy, cz, r, h, time);
            case CORNERS -> corners(cx, cy, cz, r, h, time, camera);
            case PULSE -> pulse(cx, cy, cz, r, now);
            case SAKURA -> sakura(cx, cy, cz, r, h, now, camera);
            case SOUL -> soul(cx, cy, cz, r, h, time);
            case MARKER -> marker(cx, cy, cz, h, time);
            case PLUMBOB -> plumbob(cx, cy, cz, h, time);
            case BUBBLES -> bubbles(cx, cy, cz, r, h, now);
            case SNOW -> snow(cx, cy, cz, r, h, time, camera);
            case WINGS -> wings(cx, cy, cz, h, time, e.getBodyYaw());
            case FIREFLY -> firefly(cx, cy, cz, r, h, time);
        }
        consumers = null;
        this.cam = null;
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

    /** Three comets on tilted orbits with long tails that thin out (soul / ghost style). */
    private void ghost(float cx, float cy, float cz, float r, float h, float time, Camera camera) {
        float my = cy + h * 0.55f;
        for (int k = 0; k < 3; k++) {
            float tilt = 0.55f + k * 0.35f, yaw = k * MathHelper.TAU / 3f;
            int c = color(k / 3f + time * 0.07f);
            float[] prev = null;
            for (int j = 0; j <= 22; j++) {
                float a = time * 2.6f + k * 2.1f - j * 0.075f;
                float[] p = tilted(MathHelper.cos(a) * r * 1.15f, 0, MathHelper.sin(a) * r * 1.15f, tilt, yaw + time * 0.3f);
                p[0] += cx;
                p[1] += my;
                p[2] += cz;
                if (j == 0) star(p[0], p[1], p[2], 0.07f, c, 1f, camera, time * 4f);
                else {
                    taper = 1f - j / 23f;
                    line(prev[0], prev[1], prev[2], p[0], p[1], p[2], c, 0.9f * taper);
                    taper = 1f;
                }
                prev = p;
            }
        }
    }

    /** Three tilted ellipses around the body with an electron on each. */
    private void atom(float cx, float cy, float cz, float r, float h, float time, Camera camera) {
        float my = cy + h * 0.55f;
        float rr = Math.max(r * 1.15f, h * 0.55f);
        for (int k = 0; k < 3; k++) {
            float yaw = k * MathHelper.PI / 3f + time * 0.4f, tilt = 1.15f;
            int c = color(k / 3f + time * 0.05f);
            float[] prev = null;
            for (int i = 0; i <= SEG; i++) {
                float a = MathHelper.TAU * i / SEG;
                float[] p = tilted(MathHelper.cos(a) * rr, 0, MathHelper.sin(a) * rr * 0.45f, tilt, yaw);
                if (prev != null) line(cx + prev[0], my + prev[1], cz + prev[2], cx + p[0], my + p[1], cz + p[2], c, 0.75f);
                prev = p;
            }
            float ea = time * 3f + k * 2.1f;
            float[] e = tilted(MathHelper.cos(ea) * rr, 0, MathHelper.sin(ea) * rr * 0.45f, tilt, yaw);
            star(cx + e[0], my + e[1], cz + e[2], 0.08f, color(k / 3f + 0.5f), 1f, camera, time * 5f);
        }
    }

    /** Six spinning octahedron crystals circling the waist. */
    private void crystals(float cx, float cy, float cz, float r, float h, float time) {
        for (int k = 0; k < 6; k++) {
            float a = time * 1.2f + k * MathHelper.TAU / 6f;
            float x = cx + MathHelper.cos(a) * r * 1.1f, z = cz + MathHelper.sin(a) * r * 1.1f;
            float y = cy + h * 0.5f + MathHelper.sin(time * 2f + k) * 0.12f;
            float s = 0.11f, spin = time * 2.5f + k;
            float ox = MathHelper.cos(spin) * s, oz = MathHelper.sin(spin) * s;
            float[][] eq = {{x + ox, y, z + oz}, {x - oz, y, z + ox}, {x - ox, y, z - oz}, {x + oz, y, z - ox}};
            int c = color(k / 6f + time * 0.05f);
            for (int i = 0; i < 4; i++) {
                float[] p = eq[i], q = eq[(i + 1) % 4];
                line(p[0], p[1], p[2], q[0], q[1], q[2], c, 0.9f);
                line(p[0], p[1], p[2], x, y + s * 1.6f, z, c, 0.9f);
                line(p[0], p[1], p[2], x, y - s * 1.6f, z, c, 0.9f);
            }
        }
    }

    /** Rounded target brackets facing you, slowly turning and breathing. */
    private void corners(float cx, float cy, float cz, float r, float h, float time, Camera camera) {
        Vector3f right = new Vector3f(camera.getDiagonalPlane()).negate(), up = new Vector3f(camera.getVerticalPlane());
        float my = cy + h * 0.5f;
        float half = Math.max(r, h * 0.5f) * (1.05f + 0.06f * MathHelper.sin(time * 3f));
        float rot = MathHelper.sin(time * 0.8f) * 0.35f;
        float arm = half * 0.45f;
        for (int k = 0; k < 4; k++) {
            float ang = rot + k * MathHelper.HALF_PI + MathHelper.PI / 4f;
            // corner point on the diagonal, arms along the two edges
            float u0 = MathHelper.cos(ang) * half * 1.414f, v0 = MathHelper.sin(ang) * half * 1.414f;
            float ea = rot + k * MathHelper.HALF_PI + MathHelper.PI, eb = ea + MathHelper.HALF_PI;
            int c = color(k / 4f + time * 0.06f);
            float[] p = bill(cx, my, cz, right, up, u0, v0);
            float[] a = bill(cx, my, cz, right, up, u0 + MathHelper.cos(ea) * arm, v0 + MathHelper.sin(ea) * arm);
            float[] b = bill(cx, my, cz, right, up, u0 + MathHelper.cos(eb) * arm, v0 + MathHelper.sin(eb) * arm);
            line(p[0], p[1], p[2], a[0], a[1], a[2], c, 1f);
            line(p[0], p[1], p[2], b[0], b[1], b[2], c, 1f);
        }
        star(cx, my, cz, 0.06f + 0.02f * MathHelper.sin(time * 4f), color(time * 0.1f), 0.8f, camera, time * 2f);
    }

    /** Ripples spreading out from the feet. */
    private void pulse(float cx, float cy, float cz, float r, long now) {
        double spd = settings().speed;
        long period = (long) (700 / spd);
        for (int k = 0; k < 3; k++) {
            float t = ((now + k * period / 3) % period) / (float) period;
            float rad = r * (0.3f + 1.4f * t);
            circle(cx, cy + 0.03f, cz, rad, (1f - t) * (1f - t), k / 3f + t * 0.2f);
        }
    }

    /** Cherry-blossom petals drifting down around the target, swaying as they fall. */
    private void sakura(float cx, float cy, float cz, float r, float h, long now, Camera camera) {
        double spd = settings().speed;
        if (now >= nextPetal) {
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            petals.add(new Heart(rnd.nextDouble() * Math.PI * 2, h + 0.3 + rnd.nextDouble() * 0.4, now, rnd.nextFloat()));
            nextPetal = now + (long) (160 / spd);
        }
        long life = (long) (2200 / Math.max(0.5, spd));
        Vector3f right = new Vector3f(camera.getDiagonalPlane()).negate(), up = new Vector3f(camera.getVerticalPlane());
        for (Iterator<Heart> it = petals.iterator(); it.hasNext(); ) {
            Heart pt = it.next();
            float t = (now - pt.born()) / (float) life;
            if (t >= 1f) {
                it.remove();
                continue;
            }
            float a = t < 0.1f ? t / 0.1f : 1f - Math.max(0f, (t - 0.6f) / 0.4f);
            float sway = MathHelper.sin(t * 9f + pt.hue() * 6f) * 0.18f;
            float rad = r * (1.1f + 0.3f * pt.hue());
            float ang = (float) pt.angle() + t * 1.2f;
            float x = cx + MathHelper.cos(ang) * rad + sway, z = cz + MathHelper.sin(ang) * rad;
            float y = cy + (float) pt.height() * (1f - t);
            petal(x, y, z, 0.11f, t * 6f + pt.hue() * 3f, pt.hue() < 0.5f ? 0xFFB7D5 : 0xFFD6E7, a, right, up);
        }
    }

    /** Glowing orbs on tilted orbits trailing soft light (sprites, not lines). */
    private void soul(float cx, float cy, float cz, float r, float h, float time) {
        float my = cy + h * 0.55f;
        for (int k = 0; k < 3; k++) {
            float tilt = 0.5f + k * 0.4f, yaw = k * MathHelper.TAU / 3f + time * 0.25f;
            for (int j = 16; j >= 0; j--) {
                float a = time * 2.4f + k * 2.1f - j * 0.07f;
                float[] p = tilted(MathHelper.cos(a) * r * 1.2f, 0, MathHelper.sin(a) * r * 1.2f, tilt, yaw);
                float tail = 1f - j / 17f;
                int c = color(k / 3f + time * 0.06f + j * 0.01f);
                sprite(GLOW, cx + p[0], my + p[1], cz + p[2], (0.16f + 0.22f * tail) * (j == 0 ? 1.3f : 1f), 0f, c, 0.85f * tail);
            }
        }
    }

    /** A rotating, breathing target marker facing you, with a soft glow behind it. */
    private void marker(float cx, float cy, float cz, float h, float time) {
        float my = cy + h * 0.5f;
        float size = h * 0.55f * (1f + 0.06f * MathHelper.sin(time * 3f));
        sprite(GLOW, cx, my, cz, size * 1.6f, 0f, color(time * 0.05f + 0.5f), 0.35f);
        sprite(MARKER, cx, my, cz, size, time * 1.3f, color(time * 0.05f), 1f);
    }

    /** A spinning, bobbing diamond above the head with a glow inside. */
    private void plumbob(float cx, float cy, float cz, float h, float time) {
        float y = cy + h + 0.45f + MathHelper.sin(time * 2f) * 0.06f;
        float s = 0.13f, tall = 0.26f, spin = time * 1.8f;
        float[][] eq = new float[4][];
        for (int i = 0; i < 4; i++) {
            float a = spin + i * MathHelper.HALF_PI;
            eq[i] = new float[] {cx + MathHelper.cos(a) * s, y, cz + MathHelper.sin(a) * s};
        }
        int c = color(time * 0.08f);
        for (int i = 0; i < 4; i++) {
            float[] p = eq[i], q = eq[(i + 1) % 4];
            line(p[0], p[1], p[2], q[0], q[1], q[2], c, 1f);
            line(p[0], p[1], p[2], cx, y + tall, cz, c, 1f);
            line(p[0], p[1], p[2], cx, y - tall, cz, c, 1f);
        }
        sprite(GLOW, cx, y, cz, 0.45f, 0f, c, 0.5f);
    }

    /** Soap bubbles rising with a wobble and popping at the top. */
    private void bubbles(float cx, float cy, float cz, float r, float h, long now) {
        double spd = settings().speed;
        if (now >= nextBubble) {
            ThreadLocalRandom rnd = ThreadLocalRandom.current();
            bubbles.add(new Heart(rnd.nextDouble() * Math.PI * 2, rnd.nextDouble() * h * 0.4, now, rnd.nextFloat()));
            nextBubble = now + (long) (200 / spd);
        }
        long life = (long) (1800 / Math.max(0.5, spd));
        for (Iterator<Heart> it = bubbles.iterator(); it.hasNext(); ) {
            Heart b = it.next();
            float t = (now - b.born()) / (float) life;
            if (t >= 1f) {
                it.remove();
                continue;
            }
            float pop = t > 0.85f ? (t - 0.85f) / 0.15f : 0f;
            float a = Math.min(1f, t / 0.1f) * (1f - pop);
            float wob = MathHelper.sin(t * 12f + b.hue() * 6f) * 0.06f;
            float rad = r * (1.0f + 0.25f * b.hue());
            float x = cx + (float) Math.cos(b.angle()) * rad + wob, z = cz + (float) Math.sin(b.angle()) * rad;
            float y = cy + (float) b.height() + t * h * 0.9f;
            float size = (0.14f + 0.08f * b.hue()) * (1f + pop * 0.8f);
            sprite(BUBBLE, x, y, z, size, 0f, lerp(color(b.hue()), 0xFFFFFF, 0.5f), a);
        }
    }

    /** Six-armed snowflakes drifting down and turning. */
    private void snow(float cx, float cy, float cz, float r, float h, float time, Camera camera) {
        Vector3f right = new Vector3f(camera.getDiagonalPlane()).negate(), up = new Vector3f(camera.getVerticalPlane());
        for (int i = 0; i < 8; i++) {
            float seed = i * 0.618f;
            float fall = (time * 0.25f + seed) % 1f;
            float ang = seed * MathHelper.TAU + time * 0.3f;
            float rad = r * (0.9f + 0.4f * ((seed * 7f) % 1f));
            float x = cx + MathHelper.cos(ang) * rad, z = cz + MathHelper.sin(ang) * rad;
            float y = cy + (h + 0.4f) * (1f - fall);
            float a = Math.min(1f, Math.min(fall, 1f - fall) * 5f);
            float s = 0.09f, spin = time * 1.5f + i;
            int c = lerp(color(seed), 0xFFFFFF, 0.55f);
            for (int k = 0; k < 6; k++) {
                float ka = spin + k * MathHelper.PI / 3f;
                float du = MathHelper.cos(ka), dv = MathHelper.sin(ka);
                float[] o = bill(x, y, z, right, up, 0, 0), e = bill(x, y, z, right, up, du * s, dv * s);
                line(o[0], o[1], o[2], e[0], e[1], e[2], c, a);
                float bu = du * s * 0.6f, bv = dv * s * 0.6f; // little side twigs
                for (int side = -1; side <= 1; side += 2) {
                    float ta = ka + side * 0.7f;
                    float[] b0 = bill(x, y, z, right, up, bu, bv);
                    float[] b1 = bill(x, y, z, right, up, bu + MathHelper.cos(ta) * s * 0.35f, bv + MathHelper.sin(ta) * s * 0.35f);
                    line(b0[0], b0[1], b0[2], b1[0], b1[1], b1[2], c, a * 0.9f);
                }
            }
        }
    }

    /** Angel wings on the target's back, gently flapping. */
    private void wings(float cx, float cy, float cz, float h, float time, float bodyYaw) {
        float yaw = (float) Math.toRadians(bodyYaw);
        float fx = -MathHelper.sin(yaw), fz = MathHelper.cos(yaw);   // facing
        float sx = -fz, sz = fx;                                       // to its right
        float sc = h / 1.8f;
        float[][] outline = {{0.08f, 1.30f}, {0.40f, 1.55f}, {0.80f, 1.72f}, {1.05f, 1.62f}, {0.95f, 1.42f},
                {1.02f, 1.22f}, {0.80f, 1.12f}, {0.84f, 0.95f}, {0.55f, 0.95f}, {0.50f, 0.82f}, {0.25f, 0.95f}, {0.08f, 1.15f}};
        float flap = 0.35f + 0.25f * MathHelper.sin(time * 4f);
        float bx = cx - fx * 0.22f * sc, bz = cz - fz * 0.22f * sc;     // just behind the back
        for (int side = -1; side <= 1; side += 2) {
            float ca = MathHelper.cos(flap), sa = MathHelper.sin(flap);
            float[] prev = null, first = null;
            for (int i = 0; i < outline.length; i++) {
                float ox = outline[i][0] * sc, oy = outline[i][1] * sc;
                float lx = ox * ca, back = ox * sa;
                float[] p = {bx + sx * lx * side - fx * back, cy + oy, bz + sz * lx * side - fz * back};
                int c = color(i / (float) outline.length * 0.5f + time * 0.05f);
                if (prev != null) line(prev[0], prev[1], prev[2], p[0], p[1], p[2], c, 1f);
                else first = p;
                if (i >= 3 && i <= 9 && i % 2 == 1) { // feathers from the root
                    float[] root = {bx, cy + 1.2f * sc, bz};
                    line(root[0], root[1], root[2], p[0], p[1], p[2], c, 0.45f);
                }
                prev = p;
            }
            line(prev[0], prev[1], prev[2], first[0], first[1], first[2], color(time * 0.05f), 1f);
        }
    }

    /** Twinkling fireflies drifting around the target (glow sprites). */
    private void firefly(float cx, float cy, float cz, float r, float h, float time) {
        for (int i = 0; i < 14; i++) {
            float seed = i * 0.6180339f;
            float ang = seed * MathHelper.TAU + time * (0.25f + 0.15f * (i % 3));
            float rad = r * (1.0f + 0.35f * MathHelper.sin(time * 0.7f + i));
            float y = cy + h * (0.1f + 0.85f * ((seed * 3.3f + time * 0.06f) % 1f)) + MathHelper.sin(time * 1.7f + i) * 0.1f;
            float tw = 0.35f + 0.65f * (0.5f + 0.5f * MathHelper.sin(time * 3.2f + i * 1.7f));
            float x = cx + MathHelper.cos(ang) * rad, z = cz + MathHelper.sin(ang) * rad;
            int c = color(seed + time * 0.03f);
            sprite(GLOW, x, y, z, 0.18f + 0.08f * tw, 0f, c, tw);
        }
    }

    // ---------------------------------------------------------------- shapes

    /** Camera-facing textured quad (white texture tinted by {@code rgb}), full-bright, rotated by {@code rot}. */
    private void sprite(Identifier tex, float x, float y, float z, float size, float rot, int rgb, float a) {
        float alpha = a * fade;
        if (alpha <= 0.01f || cam == null) return;
        VertexConsumer vc = consumers.getBuffer(RenderLayers.entityTranslucentEmissive(tex));
        Vector3f right = new Vector3f(cam.getDiagonalPlane()).negate(), up = new Vector3f(cam.getVerticalPlane());
        float h = size / 2f, cs = MathHelper.cos(rot) * h, sn = MathHelper.sin(rot) * h;
        int argb = (Math.round(Math.min(1f, alpha) * 255) << 24) | (rgb & 0xFFFFFF);
        float[][] corners = {{-cs + sn, -sn - cs, 0, 1}, {cs + sn, sn - cs, 1, 1}, {cs - sn, sn + cs, 1, 0}, {-cs - sn, -sn + cs, 0, 0}};
        for (float[] c : corners) {
            vc.vertex(entry, x + right.x * c[0] + up.x * c[1], y + right.y * c[0] + up.y * c[1], z + right.z * c[0] + up.z * c[1])
                    .color(argb).texture(c[2], c[3]).overlay(OverlayTexture.DEFAULT_UV)
                    .light(LightmapTextureManager.MAX_LIGHT_COORDINATE).normal(entry, 0f, 1f, 0f);
        }
    }

    /** Rotate a local point: tilt about X, then yaw about Y. */
    private static float[] tilted(float x, float y, float z, float tilt, float yaw) {
        float ct = MathHelper.cos(tilt), st = MathHelper.sin(tilt);
        float y1 = y * ct - z * st, z1 = y * st + z * ct;
        float cy = MathHelper.cos(yaw), sy = MathHelper.sin(yaw);
        return new float[] {x * cy - z1 * sy, y1, x * sy + z1 * cy};
    }

    private static float[] bill(float x, float y, float z, Vector3f right, Vector3f up, float u, float v) {
        return new float[] {x + right.x * u + up.x * v, y + right.y * u + up.y * v, z + right.z * u + up.z * v};
    }

    /** A teardrop petal facing the camera, turning as it falls. */
    private void petal(float x, float y, float z, float s, float spin, int rgb, float a, Vector3f right, Vector3f up) {
        int n = 18;
        float[] prev = null;
        float cs = MathHelper.cos(spin), sn = MathHelper.sin(spin);
        for (int i = 0; i <= n; i++) {
            double t = Math.PI * 2 * i / n;
            float u = (float) (Math.sin(t) * Math.sin(t / 2) * s * 0.8);
            float v = (float) (Math.cos(t) * s);
            float ru = u * cs - v * sn, rv = u * sn + v * cs;
            float[] p = bill(x, y, z, right, up, ru, rv);
            if (prev != null) line(prev[0], prev[1], prev[2], p[0], p[1], p[2], rgb, a);
            prev = p;
        }
    }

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
        VertexConsumer lines = consumers.getBuffer(RenderLayers.lines()); // re-fetched: sprites use another layer
        float w = Math.max(1f, width * taper);
        if (glow) { // soft wide halo under the line
            int ga = (Math.round(Math.min(1f, alpha) * 0.22f * 255) << 24) | (lerp(rgb, 0xFFFFFF, 0.25f) & 0xFFFFFF);
            lines.vertex(entry, x0, y0, z0).color(ga).normal(entry, normal).lineWidth(w * 2.6f);
            lines.vertex(entry, x1, y1, z1).color(ga).normal(entry, normal).lineWidth(w * 2.6f);
        }
        int argb = (Math.round(Math.min(1f, alpha) * 255) << 24) | (rgb & 0xFFFFFF);
        lines.vertex(entry, x0, y0, z0).color(argb).normal(entry, normal).lineWidth(w);
        lines.vertex(entry, x1, y1, z1).color(argb).normal(entry, normal).lineWidth(w);
    }

    private static int lerp(int a, int b, float t) {
        return dev.bimbimbambam.client.ui.Ui.lerpRgb(a, b, t);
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
