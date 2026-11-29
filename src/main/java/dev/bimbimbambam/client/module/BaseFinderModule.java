package dev.bimbimbambam.client.module;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

import dev.bimbimbambam.client.BaseFinderSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.BaseFinderSettingsScreen;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexRendering;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Scans loaded chunks around you a few per tick and counts block entities that natural generation
 * rarely clusters (storage, furnaces, beds, hoppers…). A chunk at or above the threshold is flagged:
 * one chat line with its coordinates, and an outline over the Y range of the matching blocks.
 * Works only on chunks the server has sent you; block entities below {@code minY} (default 0) are
 * ignored. Dungeon and village chests can trip a low threshold.
 */
public final class BaseFinderModule implements Module {
    /** Chunks rescanned per tick; a full view-distance pass takes a few seconds. */
    private static final int CHUNKS_PER_TICK = 24;
    private static final Set<BlockEntityType<?>> BASE_BLOCKS = Set.of(
            BlockEntityType.CHEST, BlockEntityType.TRAPPED_CHEST, BlockEntityType.BARREL,
            BlockEntityType.SHULKER_BOX, BlockEntityType.ENDER_CHEST, BlockEntityType.BED,
            BlockEntityType.FURNACE, BlockEntityType.BLAST_FURNACE, BlockEntityType.SMOKER,
            BlockEntityType.HOPPER, BlockEntityType.DISPENSER, BlockEntityType.DROPPER,
            BlockEntityType.BREWING_STAND, BlockEntityType.ENCHANTING_TABLE, BlockEntityType.BEACON,
            BlockEntityType.CRAFTER);

    /** A flagged chunk: match count and the Y span of the matches. */
    public record Found(int chunkX, int chunkZ, int count, int minY, int maxY) {
        public BlockPos center() {
            return new BlockPos(chunkX * 16 + 8, (minY + maxY) / 2, chunkZ * 16 + 8);
        }
    }

    private static BaseFinderModule instance;

    private final ModSettings root;
    private final SettingsStore store;
    private final Map<Long, Found> found = new HashMap<>();
    /** Chunks already announced in chat this world, so a rescan doesn't repeat the message. */
    private final Set<Long> announced = new HashSet<>();
    private ClientWorld world;
    private int cursor;

    public BaseFinderModule(ModSettings root, SettingsStore store) {
        this.root = root;
        this.store = store;
        instance = this;
    }

    private BaseFinderSettings settings() {
        return root.basefinder;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.basefinder");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.basefinder.desc");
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
        return KeySlot.BASEFINDER_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new BaseFinderSettingsScreen(parent, root, store);
    }

    @Override
    public void cancel(MinecraftClient client) {
    }

    private void clear() {
        found.clear();
        announced.clear();
        cursor = 0;
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        ClientWorld w = client.world;
        if (w != world) {
            clear();
            world = w;
        }
        ClientPlayerEntity player = client.player;
        if (!settings().enabled || w == null || player == null) return;

        int radius = client.options.getClampedViewDistance();
        int side = 2 * radius + 1;
        int total = side * side;
        ChunkPos center = player.getChunkPos();
        for (int n = 0; n < CHUNKS_PER_TICK; n++) {
            int i = cursor++ % total;
            if (cursor >= total) cursor = 0;
            int cx = center.x - radius + i % side;
            int cz = center.z - radius + i / side;
            scan(client, w, cx, cz);
        }
        // Forget chunks that left view distance.
        Iterator<Found> it = found.values().iterator();
        while (it.hasNext()) {
            Found f = it.next();
            if (Math.abs(f.chunkX() - center.x) > radius + 1 || Math.abs(f.chunkZ() - center.z) > radius + 1) it.remove();
        }
    }

    private void scan(MinecraftClient client, ClientWorld w, int cx, int cz) {
        long key = ChunkPos.toLong(cx, cz);
        WorldChunk chunk = w.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
        if (chunk == null) {
            found.remove(key);
            return;
        }
        int count = 0, minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        int floor = settings().minY;
        for (BlockEntity be : chunk.getBlockEntities().values()) {
            if (!BASE_BLOCKS.contains(be.getType())) continue;
            int y = be.getPos().getY();
            if (y < floor) continue; // below the configured floor (e.g. unsent world under y0)
            count++;
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
        }
        if (count < settings().threshold) {
            found.remove(key);
            return;
        }
        Found f = new Found(cx, cz, count, minY, maxY);
        found.put(key, f);
        if (settings().notify && announced.add(key) && client.player != null) {
            BlockPos c = f.center();
            client.player.sendMessage(Text.translatable("bimbimbambam.msg.basefinder.found",
                    count, c.getX(), c.getY(), c.getZ()), false);
        }
    }

    // ---------------------------------------------------------------- status / render

    public static int foundCount() {
        BaseFinderModule m = instance;
        return m == null ? 0 : m.found.size();
    }

    /** Nearest flagged chunk to the player, or null. */
    public static Found nearest() {
        BaseFinderModule m = instance;
        MinecraftClient client = MinecraftClient.getInstance();
        if (m == null || client.player == null) return null;
        Found best = null;
        double bestSq = Double.MAX_VALUE;
        for (Found f : m.found.values()) {
            double d = f.center().getSquaredDistance(client.player.getEntityPos());
            if (d < bestSq) {
                bestSq = d;
                best = f;
            }
        }
        return best;
    }

    /** World render callback: outline each flagged chunk over the Y span of its matches. */
    public void render(WorldRenderContext context) {
        if (!settings().enabled || !settings().render || found.isEmpty() || context.consumers() == null) return;
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        VertexConsumer lines = context.consumers().getBuffer(RenderLayers.lines());
        int argb = 0xFF000000 | settings().color;
        for (Found f : found.values()) {
            double x = f.chunkX() * 16, z = f.chunkZ() * 16;
            double y0 = f.minY(), y1 = f.maxY() + 1;
            VertexRendering.drawOutline(context.matrices(), lines, VoxelShapes.cuboid(0, 0, 0, 16, y1 - y0, 16),
                    x - cam.x, y0 - cam.y, z - cam.z, argb, 2f);
        }
    }
}
