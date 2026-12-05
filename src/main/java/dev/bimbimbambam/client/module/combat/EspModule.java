package dev.bimbimbambam.client.module.combat;

import java.util.List;
import dev.bimbimbambam.client.module.option.Option;
import dev.bimbimbambam.client.module.ConfigModule;
import dev.bimbimbambam.client.module.Category;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import dev.bimbimbambam.client.EspMode;
import dev.bimbimbambam.client.EspSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.mixin.GameRendererAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * ESP for other players only. 3D, 2D and Skeleton are projected onto the HUD layer, so they are drawn
 * on top of everything (through walls); Outline uses the vanilla glow outline.
 *
 * <p>Projection: camera-relative world point → view rotation (inverse camera quaternion) → the
 * game's basic perspective matrix for this frame's FOV → NDC → scaled GUI pixels (y flipped, origin
 * top-left). Points with clip w &lt; 0.01 (behind the camera) are dropped. View bobbing and the hurt tilt
 * are not included, so with bobbing on the drawing can sway slightly off the model.
 */
public final class EspModule extends ConfigModule<EspSettings> {
    private static final float MIN_W = 0.01f;
    /** Cap on pixels per drawn line so a projection far off screen can't stall a frame. */
    private static final int MAX_LINE_STEPS = 4096;
    private static EspModule instance;

    // Per-frame projection state.
    private Matrix4f viewProj;
    private Vec3d camPos;
    private int screenW, screenH;

    public EspModule(ModSettings root, SettingsStore store) {
        super("esp", Category.VISUAL, root, store, s -> s.esp, c -> List.of(
                Option.key(KeySlot.ESP_TOGGLE),
                Option.choice("bimbimbambam.gui.esp.mode", EspMode.values(), () -> c.mode, v -> c.mode = v,
                        EspMode::translationKey),
                Option.color("bimbimbambam.gui.esp.color", () -> c.playerColor, v -> c.playerColor = v & 0xFFFFFF),
                Option.bool("bimbimbambam.gui.esp.box", () -> c.boundingBox, v -> c.boundingBox = v),
                Option.bool("bimbimbambam.gui.esp.health", () -> c.healthBar, v -> c.healthBar = v),
                Option.bool("bimbimbambam.gui.esp.name", () -> c.name, v -> c.name = v),
                Option.bool("bimbimbambam.gui.esp.display_name", () -> c.useDisplayName, v -> c.useDisplayName = v),
                Option.bool("bimbimbambam.gui.esp.name_bg", () -> c.nameBackground, v -> c.nameBackground = v)));
        instance = this;
    }

    private EspSettings settings() {
        return config();
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    @Override
    public void cancel(MinecraftClient client) {
    }

    // ---------------------------------------------------------------- outline mode (mixins)

    /** True when {@code entity} should get the ESP glow outline. */
    public static boolean outlines(Entity entity) {
        EspModule m = instance;
        if (m == null || !m.settings().enabled || m.settings().mode != EspMode.OUTLINE) return false;
        return isTarget(entity);
    }

    public static int color() {
        EspModule m = instance;
        return m == null ? 0xFFFFFF : m.settings().playerColor;
    }

    private static boolean isTarget(Entity entity) {
        return entity instanceof PlayerEntity p && p != MinecraftClient.getInstance().player
                && !p.isRemoved() && p.isAlive() && !p.isSpectator();
    }

    // ---------------------------------------------------------------- HUD modes

    /** HUD layer callback. */
    public void renderHud(DrawContext ctx, RenderTickCounter counter) {
        EspSettings s = settings();
        MinecraftClient client = MinecraftClient.getInstance();
        if (!s.enabled || s.mode == EspMode.OUTLINE || client.world == null || client.player == null) return;
        Camera cam = client.gameRenderer.getCamera();
        if (!cam.isReady()) return;

        float tick = counter.getTickProgress(true);
        float fov = ((GameRendererAccessor) client.gameRenderer).bimbimbambam$getFov(cam, tick, true);
        Matrix4f proj = client.gameRenderer.getBasicProjectionMatrix(fov);
        Matrix4f view = new Matrix4f().rotation(cam.getRotation().conjugate(new Quaternionf()));
        viewProj = proj.mul(view, new Matrix4f());
        camPos = cam.getCameraPos();
        screenW = client.getWindow().getScaledWidth();
        screenH = client.getWindow().getScaledHeight();
        if (screenW <= 0 || screenH <= 0) return;

        int color = 0xFF000000 | s.playerColor;
        for (AbstractClientPlayerEntity p : client.world.getPlayers()) {
            if (!isTarget(p)) continue;
            Vec3d lerped = p.getLerpedPos(tick);
            Box box = p.getBoundingBox().offset(lerped.subtract(p.getEntityPos()));
            switch (s.mode) {
                case BOX_3D -> drawBox3d(ctx, box, color);
                case BOX_2D -> drawBox2d(ctx, client, p, box, color, s);
                case SKELETON -> drawSkeleton(ctx, p, lerped, box.getLengthY(), tick, color);
                default -> { }
            }
        }
    }

    /** World point → scaled screen {x, y}, or null when behind the camera / non-finite. */
    private float[] project(double x, double y, double z) {
        Vector4f v = new Vector4f((float) (x - camPos.x), (float) (y - camPos.y), (float) (z - camPos.z), 1f)
                .mul(viewProj);
        if (v.w < MIN_W) return null;
        float sx = (v.x / v.w * 0.5f + 0.5f) * screenW;
        float sy = (0.5f - v.y / v.w * 0.5f) * screenH;
        if (!Float.isFinite(sx) || !Float.isFinite(sy)) return null;
        return new float[] {sx, sy};
    }

    private float[][] corners(Box b) {
        double[] xs = {b.minX, b.maxX}, ys = {b.minY, b.maxY}, zs = {b.minZ, b.maxZ};
        float[][] out = new float[8][];
        for (int i = 0; i < 8; i++) out[i] = project(xs[i & 1], ys[(i >> 1) & 1], zs[(i >> 2) & 1]);
        return out;
    }

    private static final int[][] EDGES = {
            {0, 1}, {2, 3}, {4, 5}, {6, 7}, // along x
            {0, 2}, {1, 3}, {4, 6}, {5, 7}, // along y
            {0, 4}, {1, 5}, {2, 6}, {3, 7}  // along z
    };

    private void drawBox3d(DrawContext ctx, Box box, int color) {
        float[][] c = corners(box);
        for (int[] e : EDGES) line(ctx, c[e[0]], c[e[1]], color);
    }

    private void drawBox2d(DrawContext ctx, MinecraftClient client, PlayerEntity p, Box box, int color, EspSettings s) {
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (float[] c : corners(box)) {
            if (c == null) return; // partly behind the camera: skip rather than draw a wrong box
            minX = Math.min(minX, c[0]); maxX = Math.max(maxX, c[0]);
            minY = Math.min(minY, c[1]); maxY = Math.max(maxY, c[1]);
        }
        if (maxX < 0 || maxY < 0 || minX > screenW || minY > screenH) return;
        int x0 = Math.round(minX), y0 = Math.round(minY), x1 = Math.round(maxX), y1 = Math.round(maxY);

        if (s.boundingBox) {
            rectOutline(ctx, x0 - 1, y0 - 1, x1 + 1, y1 + 1, 0xA0000000);
            rectOutline(ctx, x0 + 1, y0 + 1, x1 - 1, y1 - 1, 0xA0000000);
            rectOutline(ctx, x0, y0, x1, y1, color);
        }
        if (s.healthBar) {
            float max = Math.max(1f, p.getMaxHealth());
            float frac = MathHelper.clamp((p.getHealth() + p.getAbsorptionAmount()) / max, 0f, 1f);
            int bx = x0 - 5;
            ctx.fill(bx - 1, y0 - 1, bx + 2, y1 + 1, 0xA0000000);
            int top = y1 - Math.round((y1 - y0) * frac);
            int hp = 0xFF000000 | lerpRgb(0xFF4040, 0x40FF60, frac);
            ctx.fill(bx, top, bx + 1, y1, hp);
        }
        if (s.name) {
            Text name = dev.bimbimbambam.client.ui.Ui.styled(s.useDisplayName ? p.getDisplayName() : p.getName());
            int w = client.textRenderer.getWidth(name);
            int tx = (x0 + x1) / 2 - w / 2;
            int ty = y0 - 11;
            if (s.nameBackground) ctx.fill(tx - 2, ty - 1, tx + w + 2, ty + 9, 0x80000000);
            ctx.drawText(client.textRenderer, name, tx, ty, 0xFFFFFFFF, !s.nameBackground);
        }
    }

    /** Approximate skeleton from body yaw, head pitch and the limb swing; not the model's exact bones. */
    private void drawSkeleton(DrawContext ctx, PlayerEntity p, Vec3d feet, double height, float tick, int color) {
        double s = height / 1.8;
        float yaw = (float) Math.toRadians(MathHelper.lerpAngleDegrees(tick, p.lastBodyYaw, p.bodyYaw));
        float pitch = (float) Math.toRadians(p.getPitch(tick));
        float progress = p.limbAnimator.getAnimationProgress(tick);
        float amp = Math.min(1f, p.limbAnimator.getAmplitude(tick));
        double swing = Math.cos(progress * 0.6662f) * 1.4f * amp * 0.5;

        double hipY = 0.75 * s, neckY = 1.42 * s, shoulderY = 1.38 * s;
        double[] hip = {0, hipY, 0}, neck = {0, neckY, 0};
        double[] head = {0, neckY + 0.34 * s * Math.cos(pitch), 0.34 * s * Math.sin(pitch)};
        double[] lShoulder = {0.36 * s, shoulderY, 0}, rShoulder = {-0.36 * s, shoulderY, 0};
        double[] lHand = {0.38 * s, shoulderY - 0.62 * s * Math.cos(swing), -0.62 * s * Math.sin(swing)};
        double[] rHand = {-0.38 * s, shoulderY - 0.62 * s * Math.cos(-swing), -0.62 * s * Math.sin(-swing)};
        double[] lHip = {0.12 * s, hipY, 0}, rHip = {-0.12 * s, hipY, 0};
        double[] lFoot = {0.12 * s, hipY - 0.75 * s * Math.cos(-swing), 0.75 * s * Math.sin(-swing)};
        double[] rFoot = {-0.12 * s, hipY - 0.75 * s * Math.cos(swing), 0.75 * s * Math.sin(swing)};

        double[][][] bones = {
                {hip, neck}, {neck, head}, {lShoulder, rShoulder}, {lShoulder, lHand}, {rShoulder, rHand},
                {lHip, rHip}, {lHip, lFoot}, {rHip, rFoot}
        };
        // Local (x = player's left, z = forward) → world, rotated by body yaw.
        double cos = Math.cos(yaw), sin = Math.sin(yaw);
        for (double[][] b : bones) {
            float[] a = project(feet.x + b[0][0] * cos - b[0][2] * sin, feet.y + b[0][1], feet.z + b[0][0] * sin + b[0][2] * cos);
            float[] c = project(feet.x + b[1][0] * cos - b[1][2] * sin, feet.y + b[1][1], feet.z + b[1][0] * sin + b[1][2] * cos);
            line(ctx, a, c, color);
        }
    }

    // ---------------------------------------------------------------- 2D primitives

    private static void rectOutline(DrawContext ctx, int x0, int y0, int x1, int y1, int color) {
        ctx.fill(x0, y0, x1 + 1, y0 + 1, color);
        ctx.fill(x0, y1, x1 + 1, y1 + 1, color);
        ctx.fill(x0, y0, x0 + 1, y1 + 1, color);
        ctx.fill(x1, y0, x1 + 1, y1 + 1, color);
    }

    /** 1px line from DDA steps; skipped when an end is behind the camera. */
    private void line(DrawContext ctx, float[] a, float[] b, int color) {
        if (a == null || b == null) return;
        float dx = b[0] - a[0], dy = b[1] - a[1];
        int steps = (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)));
        if (steps == 0) {
            ctx.fill(Math.round(a[0]), Math.round(a[1]), Math.round(a[0]) + 1, Math.round(a[1]) + 1, color);
            return;
        }
        if (steps > MAX_LINE_STEPS) return;
        for (int i = 0; i <= steps; i++) {
            int x = Math.round(a[0] + dx * i / steps);
            int y = Math.round(a[1] + dy * i / steps);
            if (x < -1 || y < -1 || x > screenW + 1 || y > screenH + 1) continue;
            ctx.fill(x, y, x + 1, y + 1, color);
        }
    }

    private static int lerpRgb(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    @Override
    public KeySlot toggleKey() {
        return KeySlot.ESP_TOGGLE;
    }

    @Override
    protected void onToggled(boolean enabled) {
        if (!enabled) cancel(MinecraftClient.getInstance());
    }
}
