package dev.bimbimbambam.client.module;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.bimbimbambam.client.BaseDirection;
import dev.bimbimbambam.client.BaseFinderSettings;
import dev.bimbimbambam.client.BaseScore;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.Rotations;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.SpawnerOrigin;
import dev.bimbimbambam.client.ui.BaseFinderSettingsScreen;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexRendering;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.ItemFrameEntity;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Scores every loaded chunk with {@link BaseScore}: block entities, never-natural blocks found in the chunk
 * sections' palettes (concrete, lit portals), item frames / armor stands and player-placed spawners.
 * Common loot blocks near a natural structure marker are ignored, and neighbouring chunks are summed so a
 * base split over chunk borders still reaches the threshold. A flagged chunk gets an outline, and one chat
 * line, HUD pointer and log line per base (finds within {@link #ANNOUNCE_RADIUS} chunks share one message).
 *
 * Built for elytra runs: each chunk is scanned the moment the server sends it (plus a slow rolling
 * rescan for changes), and flagged chunks are remembered after they leave view distance until you
 * disconnect. Only chunks the server sends can be seen; it scans from {@code scanFromY} (default -64)
 * up, and server anti-xray can hide buried storage. Dungeon / village chests can trip a low threshold.
 *
 * Below-y0 data on anti-freecam servers: the client only scans what the server sends. Such servers
 * typically send real blocks below y0 only while you are near or below them; every rescan picks that up,
 * and with "remember" the peak counts of a chunk are kept, so a find survives the server hiding it again.
 *
 * A mob spawner that looks player-placed ({@link SpawnerOrigin}) flags its chunk on its own; spawners in
 * dungeons, mineshafts, strongholds, fortresses and bastions are skipped.
 */
public final class BaseFinderModule implements Module {
    private static final Logger LOG = LoggerFactory.getLogger("bimbimbambam");
    /** Chunks rescanned per tick; a full view-distance pass takes about a second. */
    private static final int CHUNKS_PER_TICK = 24;
    /** Entity census interval in ticks. */
    private static final int ENTITY_SCAN_TICKS = 10;
    /** Remembered finds are capped; the oldest are dropped first. */
    private static final int MAX_REMEMBERED = 2000;
    /** Per-chunk tallies kept for neighbour sums; the oldest are dropped first. */
    private static final int MAX_TALLIES = 40000;
    /** A new find this close (in chunks) to an announced one is the same base: no second message. */
    private static final int ANNOUNCE_RADIUS = 2;
    /** Weights by type, filled lazily from the registry ids. */
    private static final Map<BlockEntityType<?>, Integer> BE_WEIGHTS = new IdentityHashMap<>();
    private static final Map<Block, Integer> BLOCK_WEIGHTS = new IdentityHashMap<>();

    /** A flagged chunk: match counts, its 3×3 cluster score and the Y span of the matches. */
    public record Found(String dimension, int chunkX, int chunkZ, int blocks, int entities, int spawners,
            int score, boolean certain, int minY, int maxY) {
        public int count() {
            return score;
        }

        public BlockPos center() {
            return new BlockPos(chunkX * 16 + 8, (minY + maxY) / 2, chunkZ * 16 + 8);
        }
    }

    private record Key(String dimension, long chunk) {}

    /** Per-chunk entity tally from the last census: {count, minY, maxY}. */
    private Map<Long, int[]> entityCounts = new HashMap<>();
    /** Tallies of scanned chunks in the current dimension, insertion ordered for the cap. */
    private final Map<Long, BaseScore.Tally> tallies = new LinkedHashMap<>();

    private static BaseFinderModule instance;

    private final ModSettings root;
    private final SettingsStore store;
    private final Path logFile = FabricLoader.getInstance().getConfigDir().resolve("bimbimbambam-bases.txt");
    /** Insertion order, so the cap drops the oldest finds. */
    private final Map<Key, Found> found = new LinkedHashMap<>();
    /** Chunks already announced this connection, so a rescan doesn't repeat the message or log line. */
    private final Set<Key> announced = new HashSet<>();
    private ClientWorld world;
    private String dimension = "";
    private int cursor;
    private int entityTick;
    private boolean logFailed;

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
        entityCounts = new HashMap<>();
        tallies.clear();
        cursor = 0;
    }

    /** Fabric {@code ClientChunkEvents.CHUNK_LOAD}: scan as soon as the server sends the chunk. */
    public void onChunkLoad(ClientWorld w, WorldChunk chunk) {
        if (!settings().enabled || w != world) return;
        ChunkPos p = chunk.getPos();
        scan(MinecraftClient.getInstance(), chunk, p.x, p.z);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        ClientWorld w = client.world;
        if (w == null) {
            if (world != null) clear(); // disconnected: finds belong to that server
            world = null;
            return;
        }
        if (w != world) {
            world = w;
            dimension = w.getRegistryKey().getValue().toString();
            entityCounts = new HashMap<>();
            tallies.clear();
            cursor = 0;
            if (!settings().remember) {
                found.clear();
                announced.clear();
            }
        }
        ClientPlayerEntity player = client.player;
        if (!settings().enabled || player == null) return;

        if (settings().entities && ++entityTick >= ENTITY_SCAN_TICKS) {
            entityTick = 0;
            censusEntities(w);
        } else if (!settings().entities && !entityCounts.isEmpty()) {
            entityCounts = new HashMap<>();
        }

        int radius = client.options.getClampedViewDistance();
        int side = 2 * radius + 1;
        int total = side * side;
        ChunkPos center = player.getChunkPos();
        for (int n = 0; n < CHUNKS_PER_TICK; n++) {
            int i = cursor++ % total;
            if (cursor >= total) cursor = 0;
            int cx = center.x - radius + i % side;
            int cz = center.z - radius + i / side;
            WorldChunk chunk = w.getChunkManager().getChunk(cx, cz, ChunkStatus.FULL, false);
            if (chunk != null) scan(client, chunk, cx, cz);
            else if (!settings().remember) {
                found.remove(new Key(dimension, ChunkPos.toLong(cx, cz)));
                tallies.remove(ChunkPos.toLong(cx, cz));
            }
        }
        if (!settings().remember) {
            // Forget chunks that left view distance.
            Iterator<Found> it = found.values().iterator();
            while (it.hasNext()) {
                Found f = it.next();
                if (Math.abs(f.chunkX() - center.x) > radius + 1 || Math.abs(f.chunkZ() - center.z) > radius + 1) it.remove();
            }
        }
    }

    private void censusEntities(ClientWorld w) {
        Map<Long, int[]> counts = new HashMap<>();
        int floor = settings().scanFromY;
        for (Entity e : w.getEntities()) {
            if (!(e instanceof ItemFrameEntity) && !(e instanceof ArmorStandEntity)) continue;
            int y = e.getBlockY();
            if (y < floor) continue;
            int[] c = counts.computeIfAbsent(ChunkPos.toLong(e.getBlockX() >> 4, e.getBlockZ() >> 4),
                    k -> new int[] {0, Integer.MAX_VALUE, Integer.MIN_VALUE});
            c[0]++;
            c[1] = Math.min(c[1], y);
            c[2] = Math.max(c[2], y);
        }
        entityCounts = counts;
    }

    private void scan(MinecraftClient client, WorldChunk chunk, int cx, int cz) {
        BaseScore.Tally t = new BaseScore.Tally();
        int floor = settings().scanFromY;
        for (BlockEntity be : chunk.getBlockEntities().values()) {
            int y = be.getPos().getY();
            if (y < floor) continue; // below the configured scan floor
            if (be instanceof MobSpawnerBlockEntity spawner) {
                if (settings().spawners && playerSpawner(spawner)) {
                    t.spawners++;
                    t.span(y);
                }
                continue;
            }
            t.add(BE_WEIGHTS.computeIfAbsent(be.getType(),
                    type -> BaseScore.blockEntityWeight(Registries.BLOCK_ENTITY_TYPE.getId(type).toString())), y);
        }
        scanPalettes(chunk, floor, t);
        int[] ec = settings().entities ? entityCounts.get(ChunkPos.toLong(cx, cz)) : null;
        if (ec != null) {
            t.entities = ec[0];
            t.span(ec[1]);
            t.span(ec[2]);
        }

        long pos = ChunkPos.toLong(cx, cz);
        BaseScore.Tally earlier = tallies.remove(pos); // re-insert at the end: most recently seen
        // Servers that hide terrain until you are close (anti-freecam below y0) resend the chunk without
        // it once you leave; with "remember", what was seen once stays counted.
        if (earlier != null && settings().remember) t.keepPeak(earlier);
        tallies.put(pos, t);
        if (tallies.size() > MAX_TALLIES) {
            Iterator<Long> it = tallies.keySet().iterator();
            it.next();
            it.remove();
        }

        // A marker here changes the scores of the 3×3 around it, which changes the clusters of the 5×5.
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) rescore(cx + dx, cz + dz);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) evaluate(client, cx + dx, cz + dz);
    }

    /**
     * Never-natural blocks and structure markers from each section's palette, without walking blocks.
     * A section stored with the global palette answers {@code hasAny} with true without testing entries;
     * the predicate records what it actually saw, so such a section just contributes nothing.
     */
    private static void scanPalettes(WorldChunk chunk, int floor, BaseScore.Tally t) {
        ChunkSection[] sections = chunk.getSectionArray();
        for (int i = 0; i < sections.length; i++) {
            ChunkSection section = sections[i];
            if (section == null || section.isEmpty()) continue;
            int bottom = chunk.sectionIndexToCoord(i) << 4;
            if (bottom + 15 < floor) continue;
            int[] seen = new int[3]; // certain, strong, marker
            section.hasAny(state -> {
                int w = BLOCK_WEIGHTS.computeIfAbsent(state.getBlock(),
                        b -> BaseScore.blockWeight(Registries.BLOCK.getId(b).toString()));
                if (w == BaseScore.CERTAIN) seen[0] = 1;
                else if (w == BaseScore.STRONG) seen[1] = 1;
                else if (w == BaseScore.MARKER) seen[2] = 1;
                return false; // visit every palette entry
            });
            int y = Math.max(bottom, floor);
            // One count per section that holds the block: palettes say "present", not how many.
            if (seen[0] != 0) t.add(BaseScore.CERTAIN, y);
            if (seen[1] != 0) t.add(BaseScore.STRONG, y);
            if (seen[2] != 0) t.marker = true;
        }
    }

    private boolean nearMarker(int cx, int cz) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BaseScore.Tally n = tallies.get(ChunkPos.toLong(cx + dx, cz + dz));
                if (n != null && n.marker) return true;
            }
        }
        return false;
    }

    private void rescore(int cx, int cz) {
        BaseScore.Tally t = tallies.get(ChunkPos.toLong(cx, cz));
        if (t != null) t.score = BaseScore.score(t, nearMarker(cx, cz));
    }

    private void evaluate(MinecraftClient client, int cx, int cz) {
        long pos = ChunkPos.toLong(cx, cz);
        BaseScore.Tally t = tallies.get(pos);
        if (t == null) return;
        Key key = new Key(dimension, pos);
        int cluster = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BaseScore.Tally n = tallies.get(ChunkPos.toLong(cx + dx, cz + dz));
                if (n != null) cluster += n.score;
            }
        }
        if (!BaseScore.flagged(t, t.score, cluster, settings().threshold)) {
            found.remove(key); // scanned and below threshold now: the base is gone or never was
            return;
        }
        int blocks = t.weak + t.strong + t.certain;
        Found f = new Found(dimension, cx, cz, blocks, t.entities, t.spawners, cluster, t.certain(),
                t.minY == Integer.MAX_VALUE ? 64 : t.minY, t.maxY == Integer.MIN_VALUE ? 64 : t.maxY);
        found.put(key, f);
        if (found.size() > MAX_REMEMBERED) {
            Iterator<Key> it = found.keySet().iterator();
            it.next();
            it.remove();
        }
        if (!announced.contains(key) && !announcedNear(cx, cz)) {
            announced.add(key);
            announce(client, f);
        }
    }

    private boolean announcedNear(int cx, int cz) {
        for (int dx = -ANNOUNCE_RADIUS; dx <= ANNOUNCE_RADIUS; dx++) {
            for (int dz = -ANNOUNCE_RADIUS; dz <= ANNOUNCE_RADIUS; dz++) {
                if (announced.contains(new Key(dimension, ChunkPos.toLong(cx + dx, cz + dz)))) return true;
            }
        }
        return false;
    }

    /** Spawner context box: 2 blocks each way horizontally, 1 below to 1 above. */
    private static final int CONTEXT_XZ = 2;

    /**
     * True when the spawner looks player-placed. Returns false while a neighbouring chunk of the context
     * box isn't loaded, so a half-visible dungeon isn't misread; the rolling rescan retries it.
     */
    private boolean playerSpawner(MobSpawnerBlockEntity spawner) {
        ClientWorld w = world;
        if (w == null) return false;
        BlockPos p = spawner.getPos();
        for (int dx = -CONTEXT_XZ; dx <= CONTEXT_XZ; dx += 2 * CONTEXT_XZ) {
            for (int dz = -CONTEXT_XZ; dz <= CONTEXT_XZ; dz += 2 * CONTEXT_XZ) {
                if (w.getChunkManager().getChunk((p.getX() + dx) >> 4, (p.getZ() + dz) >> 4, ChunkStatus.FULL, false) == null) {
                    return false;
                }
            }
        }
        // unverified: relies on the server sending the spawner's SpawnData (vanilla does, so the mob renders).
        Entity mob = spawner.getLogic().getRenderedEntity(w, p);
        String id = mob == null ? "" : Registries.ENTITY_TYPE.getId(mob.getType()).toString();
        Set<String> nearby = new HashSet<>();
        BlockPos.Mutable q = new BlockPos.Mutable();
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -CONTEXT_XZ; dx <= CONTEXT_XZ; dx++) {
                for (int dz = -CONTEXT_XZ; dz <= CONTEXT_XZ; dz++) {
                    q.set(p.getX() + dx, p.getY() + dy, p.getZ() + dz);
                    nearby.add(Registries.BLOCK.getId(w.getBlockState(q).getBlock()).toString());
                }
            }
        }
        return SpawnerOrigin.isPlayerPlaced(id, dimension, nearby);
    }

    private void announce(MinecraftClient client, Found f) {
        BlockPos c = f.center();
        if (settings().notify && client.player != null) {
            Text msg = f.spawners() > 0
                    ? Text.translatable("bimbimbambam.msg.basefinder.found_spawner", f.spawners(), f.count(), c.getX(), c.getY(), c.getZ())
                    : Text.translatable("bimbimbambam.msg.basefinder.found", f.count(), c.getX(), c.getY(), c.getZ());
            client.player.sendMessage(msg, false);
        }
        if (settings().log && !logFailed) {
            ServerInfo server = client.getCurrentServerEntry();
            String name = client.isInSingleplayer() ? "singleplayer" : server != null ? server.address : "unknown";
            String line = BaseDirection.logLine(Instant.now().truncatedTo(ChronoUnit.SECONDS).toString(), name,
                    f.dimension(), c.getX(), c.getY(), c.getZ(), f.blocks(), f.entities(), f.spawners()) + System.lineSeparator();
            try {
                Files.writeString(logFile, line, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                logFailed = true; // one warning, not one per find
                LOG.warn("Could not write {}: {}", logFile, e.toString());
            }
        }
    }

    // ---------------------------------------------------------------- status / render

    /** Finds in the current dimension. */
    public static int foundCount() {
        BaseFinderModule m = instance;
        if (m == null) return 0;
        int n = 0;
        for (Found f : m.found.values()) if (f.dimension().equals(m.dimension)) n++;
        return n;
    }

    /** Nearest flagged chunk in the current dimension, or null. */
    public static Found nearest() {
        BaseFinderModule m = instance;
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

    /** World render callback: outline each flagged chunk over the Y span of its matches. */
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

    /** HUD callback: nearest find with distance and a direction arrow relative to where you face. */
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
        Text line = Text.translatable("bimbimbambam.hud.basefinder", arrow, dist, near.count(),
                c.getX(), c.getY(), c.getZ(), foundCount());
        ctx.drawTextWithShadow(client.textRenderer, line, 4, 4, 0xFF000000 | settings().color);
    }
}
