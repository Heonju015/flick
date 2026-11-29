package dev.bimbimbambam.client.module;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import dev.bimbimbambam.client.BaseDirection;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.Rotations;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.SusChunkSettings;
import dev.bimbimbambam.client.ui.SusChunkSettingsScreen;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexRendering;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Sus Chunk finder ("new chunk" detector, packet heuristic). A chunk's load time is recorded on
 * {@code ClientChunkEvents.CHUNK_LOAD}; when a block update ({@code onBlockUpdate}) or section update
 * ({@code onChunkDeltaUpdate}) arrives for that chunk within {@link SusChunkSettings#windowMs} of its load,
 * the chunk is flagged as freshly generated. Everything runs on the client thread (the packet handlers
 * inject after {@code forceMainThread}, and chunk-load and render are on the client thread too).
 *
 * <p>This is a heuristic: how a server sends block updates for new chunks varies, so false positives and
 * negatives depend on the server. Tune the window if it is too eager or too quiet.
 */
public final class SusChunkModule implements Module {
    private static final int MAX_REMEMBERED = 4000;
    private static final int MAX_LOADED = 20000;

    /** A flagged chunk: how many generation updates hit it and the Y span of those updates. */
    public record Found(String dimension, int chunkX, int chunkZ, int updates, int minY, int maxY) {
        public BlockPos center() {
            return new BlockPos(chunkX * 16 + 8, (minY + maxY) / 2, chunkZ * 16 + 8);
        }
    }

    private record Key(String dimension, long chunk) {}

    private static SusChunkModule instance;

    private final ModSettings root;
    private final SettingsStore store;
    /** chunk long -> load time ms, for chunks in the current dimension. Insertion ordered for the cap. */
    private final Map<Long, Long> loadedAt = new LinkedHashMap<>();
    private final Map<Key, Found> found = new LinkedHashMap<>();
    private final Set<Key> announced = new HashSet<>();
    private ClientWorld world;
    private String dimension = "";

    public SusChunkModule(ModSettings root, SettingsStore store) {
        this.root = root;
        this.store = store;
        instance = this;
    }

    private SusChunkSettings settings() {
        return root.suschunk;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.suschunk");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.suschunk.desc");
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
        return KeySlot.SUSCHUNK_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new SusChunkSettingsScreen(parent, root, store);
    }

    @Override
    public void cancel(MinecraftClient client) {
    }

    private void clear() {
        loadedAt.clear();
        found.clear();
        announced.clear();
    }

    /** {@code ClientChunkEvents.CHUNK_LOAD}: stamp the chunk so a following update can be timed against it. */
    public void onChunkLoad(ClientWorld w, WorldChunk chunk) {
        if (!settings().enabled || w != world) return;
        long now = System.currentTimeMillis();
        loadedAt.put(ChunkPos.toLong(chunk.getPos().x, chunk.getPos().z), now);
        if (loadedAt.size() > MAX_LOADED) {
            Iterator<Long> it = loadedAt.keySet().iterator();
            it.next();
            it.remove();
        }
    }

    /** Called by the network mixin for each block / section update. Main thread. */
    public static void onUpdate(BlockPos pos) {
        SusChunkModule m = instance;
        if (m == null || !m.settings().enabled || m.world == null) return;
        m.handle(pos);
    }

    private void handle(BlockPos pos) {
        long cpos = ChunkPos.toLong(pos.getX() >> 4, pos.getZ() >> 4);
        Long loaded = loadedAt.get(cpos);
        if (loaded == null) return; // chunk not tracked (loaded long ago or in another dimension)
        if (System.currentTimeMillis() - loaded > settings().windowMs) return; // too late to be a gen update
        Key key = new Key(dimension, cpos);
        Found prev = found.get(key);
        int y = pos.getY();
        Found f = prev == null
                ? new Found(dimension, pos.getX() >> 4, pos.getZ() >> 4, 1, y, y)
                : new Found(prev.dimension(), prev.chunkX(), prev.chunkZ(), prev.updates() + 1,
                        Math.min(prev.minY(), y), Math.max(prev.maxY(), y));
        found.put(key, f);
        if (found.size() > MAX_REMEMBERED) {
            Iterator<Key> it = found.keySet().iterator();
            it.next();
            it.remove();
        }
        if (announced.add(key)) announce(f);
    }

    private void announce(Found f) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!settings().notify || client.player == null) return;
        BlockPos c = f.center();
        client.player.sendMessage(Text.translatable("bimbimbambam.msg.suschunk.found", c.getX(), c.getZ()), false);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        ClientWorld w = client.world;
        if (w == null) {
            if (world != null) clear();
            world = null;
            return;
        }
        if (w != world) {
            world = w;
            dimension = w.getRegistryKey().getValue().toString();
            loadedAt.clear();
            if (!settings().remember) {
                found.clear();
                announced.clear();
            }
        }
        if (!settings().enabled) return;

        if (!settings().remember && client.player != null) {
            int radius = client.options.getClampedViewDistance() + 2;
            ChunkPos center = client.player.getChunkPos();
            Iterator<Found> it = found.values().iterator();
            while (it.hasNext()) {
                Found f = it.next();
                if (Math.abs(f.chunkX() - center.x) > radius || Math.abs(f.chunkZ() - center.z) > radius) it.remove();
            }
        }
    }

    // ---------------------------------------------------------------- status / render

    public static int foundCount() {
        SusChunkModule m = instance;
        if (m == null) return 0;
        int n = 0;
        for (Found f : m.found.values()) if (f.dimension().equals(m.dimension)) n++;
        return n;
    }

    public static Found nearest() {
        SusChunkModule m = instance;
        MinecraftClient client = MinecraftClient.getInstance();
        if (m == null || client.player == null) return null;
        Found best = null;
        double bestSq = Double.MAX_VALUE;
        for (Found f : m.found.values()) {
            if (!f.dimension().equals(m.dimension)) continue;
            double d = f.center().getSquaredDistance(client.player.getEntityPos());
            if (d < bestSq) {
                bestSq = d;
                best = f;
            }
        }
        return best;
    }

    /** World render callback: outline each flagged chunk over the Y span of its updates. */
    public void render(WorldRenderContext context) {
        if (!settings().enabled || !settings().render || found.isEmpty() || context.consumers() == null) return;
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        VertexConsumer lines = context.consumers().getBuffer(RenderLayers.lines());
        int argb = 0xFF000000 | settings().color;
        for (Found f : found.values()) {
            if (!f.dimension().equals(dimension)) continue;
            double x = f.chunkX() * 16, z = f.chunkZ() * 16;
            double y0 = f.minY(), y1 = f.maxY() + 1;
            VertexRendering.drawOutline(context.matrices(), lines, VoxelShapes.cuboid(0, 0, 0, 16, y1 - y0, 16),
                    x - cam.x, y0 - cam.y, z - cam.z, argb, 2f);
        }
    }

    /** HUD callback: nearest flagged chunk with distance and a direction arrow. */
    public void renderHud(DrawContext ctx, RenderTickCounter counter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!settings().enabled || !settings().hud || client.player == null || client.options.hudHidden) return;
        Found near = nearest();
        if (near == null) return;
        BlockPos c = near.center();
        double dx = c.getX() + 0.5 - client.player.getX();
        double dz = c.getZ() + 0.5 - client.player.getZ();
        int dist = (int) Math.sqrt(dx * dx + dz * dz);
        String arrow = dist < 1 ? "•"
                : BaseDirection.arrow(Rotations.yawToward(client.player.getX(), client.player.getZ(),
                        c.getX() + 0.5, c.getZ() + 0.5) - client.player.getYaw());
        Text line = Text.translatable("bimbimbambam.hud.suschunk", arrow, dist, c.getX(), c.getZ(), foundCount());
        ctx.drawTextWithShadow(client.textRenderer, line, 4, 14, 0xFF000000 | settings().color);
    }
}
