package dev.bimbimbambam.client.module;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector4f;

import dev.bimbimbambam.client.BaseScore;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.PieRaySettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.mixin.GameRendererAccessor;
import dev.bimbimbambam.client.ui.PieRaySettingsScreen;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

/**
 * PieRay: shows the block entities the client holds, the same data the F3 pie chart's "blockentities"
 * slice reacts to. Every {@link #SCAN_TICKS} ticks it collects storage / work block entities and spawners
 * within {@link PieRaySettings#radius}, then boxes them on the HUD (drawn over the world, so through walls)
 * and lists counts per type, with a separate count below y0.
 *
 * It sees only what the server sent. Anti-freecam / anti-xray servers that withhold blocks below y0 (or
 * hidden containers) leave nothing here to find; the same data is missing from the real pie chart.
 */
public final class PieRayModule implements Module {
    private static final int SCAN_TICKS = 10;
    /** Nearest hits kept for drawing; the HUD counts include everything in range. */
    private static final int MAX_BOXES = 400;
    private static final float MIN_W = 0.01f;
    private static final int HUD_TYPES = 8;
    private static final Map<BlockEntityType<?>, Integer> WEIGHTS = new IdentityHashMap<>();

    /** One block entity in range. {@code weight} is a {@link BaseScore} weight. */
    private record Hit(BlockPos pos, int weight, String type, double distSq) {}

    private final ModSettings root;
    private final SettingsStore store;
    private List<Hit> hits = List.of();
    /** Type → count for everything in range, most common first. */
    private List<Map.Entry<String, Integer>> typeCounts = List.of();
    private int total, belowY0;
    private int tick;

    private Matrix4f viewProj;
    private Vec3d camPos;
    private int screenW, screenH;

    public PieRayModule(ModSettings root, SettingsStore store) {
        this.root = root;
        this.store = store;
    }

    private PieRaySettings settings() {
        return root.pieray;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.pieray");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.pieray.desc");
    }

    @Override
    public Category category() {
        return Category.RENDER;
    }

    @Override
    public boolean isEnabled() {
        return settings().enabled;
    }

    @Override
    public void setEnabled(boolean enabled) {
        settings().enabled = enabled;
        if (!enabled) clear();
        store.save(root);
    }

    @Override
    public KeySlot toggleKey() {
        return KeySlot.PIERAY_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new PieRaySettingsScreen(parent, root, store);
    }

    @Override
    public void cancel(MinecraftClient client) {
    }

    private void clear() {
        hits = List.of();
        typeCounts = List.of();
        total = 0;
        belowY0 = 0;
    }

    /** For the settings screen: {total, belowY0}. */
    public int[] counts() {
        return new int[] {total, belowY0};
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        ClientWorld w = client.world;
        ClientPlayerEntity player = client.player;
        if (!settings().enabled || w == null || player == null) {
            if (total != 0 || !hits.isEmpty()) clear();
            return;
        }
        if (++tick < SCAN_TICKS) return;
        tick = 0;
        scan(w, player);
    }

    private void scan(ClientWorld w, ClientPlayerEntity player) {
        int radius = settings().radius;
        double radiusSq = (double) radius * radius;
        boolean belowOnly = settings().belowY0Only;
        int chunkR = (radius >> 4) + 1;
        int pcx = player.getBlockX() >> 4, pcz = player.getBlockZ() >> 4;
        double px = player.getX(), py = player.getY(), pz = player.getZ();

        List<Hit> found = new ArrayList<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        int below = 0;
        for (int cx = pcx - chunkR; cx <= pcx + chunkR; cx++) {
            for (int cz = pcz - chunkR; cz <= pcz + chunkR; cz++) {
                WorldChunk chunk = w.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    BlockPos p = be.getPos();
                    if (belowOnly && p.getY() >= 0) continue;
                    double dx = p.getX() + 0.5 - px, dy = p.getY() + 0.5 - py, dz = p.getZ() + 0.5 - pz;
                    double d = dx * dx + dy * dy + dz * dz;
                    if (d > radiusSq) continue;
                    int weight;
                    String type;
                    if (be instanceof MobSpawnerBlockEntity) {
                        weight = BaseScore.STRONG;
                        type = "spawner";
                    } else {
                        weight = WEIGHTS.computeIfAbsent(be.getType(),
                                t -> BaseScore.blockEntityWeight(Registries.BLOCK_ENTITY_TYPE.getId(t).toString()));
                        if (weight <= 0) continue; // markers and uninteresting types
                        type = Registries.BLOCK_ENTITY_TYPE.getId(be.getType()).getPath();
                    }
                    found.add(new Hit(p.toImmutable(), weight, type, d));
                    counts.merge(type, 1, Integer::sum);
                    if (p.getY() < 0) below++;
                }
            }
        }
        int all = found.size();
        found.sort(Comparator.comparingDouble(Hit::distSq));
        if (found.size() > MAX_BOXES) found = new ArrayList<>(found.subList(0, MAX_BOXES));
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort(Map.Entry.<String, Integer>comparingByValue().reversed());

        hits = List.copyOf(found);
        typeCounts = List.copyOf(sorted);
        total = all;
        belowY0 = below;
    }

    private static int color(int weight) {
        return switch (weight) {
            case BaseScore.CERTAIN -> 0xFFFF4D6A; // never natural
            case BaseScore.STRONG -> 0xFFFFA530;
            default -> 0xFFFFE066;
        };
    }

    // ---------------------------------------------------------------- HUD

    /** HUD layer callback: boxes, then the type list. */
    public void renderHud(DrawContext ctx, RenderTickCounter counter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!settings().enabled || client.world == null || client.player == null || client.options.hudHidden) return;
        if (settings().boxes && !hits.isEmpty()) drawBoxes(ctx, client, counter);
        if (settings().hud) drawList(ctx, client);
    }

    private void drawBoxes(DrawContext ctx, MinecraftClient client, RenderTickCounter counter) {
        Camera cam = client.gameRenderer.getCamera();
        if (!cam.isReady()) return;
        float tickProgress = counter.getTickProgress(true);
        float fov = ((GameRendererAccessor) client.gameRenderer).bimbimbambam$getFov(cam, tickProgress, true);
        Matrix4f proj = client.gameRenderer.getBasicProjectionMatrix(fov);
        Matrix4f view = new Matrix4f().rotation(cam.getRotation().conjugate(new Quaternionf()));
        viewProj = proj.mul(view, new Matrix4f());
        camPos = cam.getCameraPos();
        screenW = client.getWindow().getScaledWidth();
        screenH = client.getWindow().getScaledHeight();
        if (screenW <= 0 || screenH <= 0) return;

        for (Hit h : hits) {
            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
            boolean visible = true;
            for (int i = 0; i < 8 && visible; i++) {
                float[] s = project(h.pos().getX() + (i & 1), h.pos().getY() + ((i >> 1) & 1), h.pos().getZ() + ((i >> 2) & 1));
                if (s == null) {
                    visible = false; // partly behind the camera: skip rather than draw a wrong box
                } else {
                    minX = Math.min(minX, s[0]); maxX = Math.max(maxX, s[0]);
                    minY = Math.min(minY, s[1]); maxY = Math.max(maxY, s[1]);
                }
            }
            if (!visible || maxX < 0 || maxY < 0 || minX > screenW || minY > screenH) continue;
            int x0 = Math.round(minX), y0 = Math.round(minY);
            int x1 = Math.max(x0 + 2, Math.round(maxX)), y1 = Math.max(y0 + 2, Math.round(maxY));
            outline(ctx, x0 - 1, y0 - 1, x1 + 1, y1 + 1, 0x90000000);
            outline(ctx, x0, y0, x1, y1, color(h.weight()));
        }
    }

    /** World point → scaled screen {x, y}; null when behind the camera (w < 0.01) or non-finite. */
    private float[] project(double x, double y, double z) {
        Vector4f v = new Vector4f((float) (x - camPos.x), (float) (y - camPos.y), (float) (z - camPos.z), 1f).mul(viewProj);
        if (v.w < MIN_W) return null;
        float sx = (v.x / v.w * 0.5f + 0.5f) * screenW;
        float sy = (0.5f - v.y / v.w * 0.5f) * screenH;
        if (!Float.isFinite(sx) || !Float.isFinite(sy)) return null;
        return new float[] {sx, sy};
    }

    private static void outline(DrawContext ctx, int x0, int y0, int x1, int y1, int color) {
        ctx.fill(x0, y0, x1, y0 + 1, color);
        ctx.fill(x0, y1 - 1, x1, y1, color);
        ctx.fill(x0, y0, x0 + 1, y1, color);
        ctx.fill(x1 - 1, y0, x1, y1, color);
    }

    private void drawList(DrawContext ctx, MinecraftClient client) {
        int sw = client.getWindow().getScaledWidth();
        List<Text> lines = new ArrayList<>();
        lines.add(Text.translatable("bimbimbambam.hud.pieray", total, belowY0));
        for (int i = 0; i < Math.min(HUD_TYPES, typeCounts.size()); i++) {
            Map.Entry<String, Integer> e = typeCounts.get(i);
            lines.add(Text.literal(e.getKey() + " ×" + e.getValue()));
        }
        int y = 4;
        for (int i = 0; i < lines.size(); i++) {
            Text line = lines.get(i);
            int w = client.textRenderer.getWidth(line);
            int color = i == 0 ? (belowY0 > 0 ? 0xFFFF4D6A : 0xFFE0E0E0) : 0xFFB8BACA;
            ctx.drawTextWithShadow(client.textRenderer, line, sw - 4 - w, y, color);
            y += 10;
        }
    }
}
