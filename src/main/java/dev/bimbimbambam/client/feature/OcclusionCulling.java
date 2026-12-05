package dev.bimbimbambam.client.feature;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Util;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.chunk.WorldChunk;

/**
 * Occlusion culling: entities, block entities and particles completely hidden behind opaque full-cube blocks are
 * not drawn. Only what could not be seen anyway is skipped, so the picture does not change.
 *
 * <p>Test: rays from the camera to the target box's centre and 8 corners, walked block by block; the
 * target is visible as soon as one ray reaches it without entering an opaque full cube. Glass, leaves
 * on Fancy, slabs, … and unloaded chunks never hide anything.
 *
 * <p>Results only depend on the camera and target positions (and the blocks), so they are cached and
 * re-tested when either moves: a hidden target is re-tested after 0.1 block of movement (no late
 * pop-in when you step round a corner) or after {@link #HIDDEN_RECHECK_MS} (a door opened); a visible
 * one after 0.5 block or {@link #VISIBLE_RECHECK_MS}. A per-frame ray budget bounds the cost; a target
 * over budget is drawn, never hidden. Render thread only.
 */
public final class OcclusionCulling {
    private static final long HIDDEN_RECHECK_MS = 150;
    private static final long VISIBLE_RECHECK_MS = 500;
    private static final double HIDDEN_MOVE_SQ = 0.1 * 0.1;
    private static final double VISIBLE_MOVE_SQ = 0.5 * 0.5;
    /** Closer than this (blocks) is always drawn. */
    private static final double NEAR_SQ = 2.0 * 2.0;
    /** Rays walked per frame at most; a test over budget counts as visible. */
    private static final int RAYS_PER_FRAME = 3000;
    /** Entries not looked up for this long are dropped. */
    private static final long FORGET_MS = 5000;

    /** Always on in play; the client gametest switches it off to measure the difference. */
    public static boolean enabled = true;
    /** Hidden verdicts given so far (cached or fresh); read by the client gametest. */
    public static int culledCount;

    private static final Long2ObjectOpenHashMap<Entry> CACHE = new Long2ObjectOpenHashMap<>();
    /** Particles, by the block cell they are in (many particles share one verdict). */
    private static final Long2ObjectOpenHashMap<Entry> CELLS = new Long2ObjectOpenHashMap<>();
    /** Particles bigger than this (half-size, blocks) are always drawn. */
    public static final float MAX_PARTICLE_SIZE = 1.0f;
    private static ClientWorld cacheWorld;
    private static long frameMs, lastPruneMs;
    private static int raysLeft;

    private static final class Entry {
        long checkedMs, seenMs;
        double camX, camY, camZ, tx, ty, tz;
        boolean visible;
    }

    private OcclusionCulling() { }

    /** Key for an entity (by network id; ids are unique per world). */
    public static long entityKey(int id) {
        return 0x8000_0000_0000_0000L | (id & 0xFFFF_FFFFL);
    }

    /** Key for a block entity. */
    public static long blockKey(BlockPos pos) {
        return pos.asLong() & 0x7FFF_FFFF_FFFF_FFFFL;
    }

    /**
     * @param key {@link #entityKey} / {@link #blockKey}
     * @param box the target's bounds in world space
     * @return false only when the target is certainly hidden from the camera
     */
    public static boolean isVisible(long key, Box box, double camX, double camY, double camZ) {
        return check(CACHE, key, box, camX, camY, camZ);
    }

    /**
     * Particle at x, y, z of half-size at most {@link #MAX_PARTICLE_SIZE}: tested as its block cell grown
     * by that size, so every particle in the cell shares one cached verdict and none is cut early.
     */
    public static boolean isParticleVisible(double x, double y, double z, double camX, double camY, double camZ) {
        int bx = MathHelper.floor(x), by = MathHelper.floor(y), bz = MathHelper.floor(z);
        double g = MAX_PARTICLE_SIZE;
        return check(CELLS, BlockPos.asLong(bx, by, bz), new Box(bx - g, by - g, bz - g, bx + 1 + g, by + 1 + g, bz + 1 + g),
                camX, camY, camZ);
    }

    private static boolean check(Long2ObjectOpenHashMap<Entry> cache, long key, Box box,
                                 double camX, double camY, double camZ) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (!enabled || world == null || client.player == null || client.player.isSpectator()) return true;
        startFrame(world);

        double tx = (box.minX + box.maxX) * 0.5, ty = (box.minY + box.maxY) * 0.5, tz = (box.minZ + box.maxZ) * 0.5;
        if (sq(tx - camX, ty - camY, tz - camZ) < NEAR_SQ) return true;

        Entry e = cache.get(key);
        if (e == null) {
            e = new Entry();
            e.checkedMs = Long.MIN_VALUE / 2;
            cache.put(key, e);
        }
        e.seenMs = frameMs;
        double moved = Math.max(sq(camX - e.camX, camY - e.camY, camZ - e.camZ), sq(tx - e.tx, ty - e.ty, tz - e.tz));
        long age = frameMs - e.checkedMs;
        boolean fresh = e.visible ? moved < VISIBLE_MOVE_SQ && age < VISIBLE_RECHECK_MS
                : moved < HIDDEN_MOVE_SQ && age < HIDDEN_RECHECK_MS;
        if (fresh) {
            if (!e.visible) culledCount++;
            return e.visible;
        }

        if (raysLeft < 9) return true; // over budget: draw; the next frame tests it
        e.visible = test(world, box, camX, camY, camZ);
        e.checkedMs = frameMs;
        e.camX = camX;
        e.camY = camY;
        e.camZ = camZ;
        e.tx = tx;
        e.ty = ty;
        e.tz = tz;
        if (!e.visible) culledCount++;
        return e.visible;
    }

    private static void startFrame(ClientWorld world) {
        long now = Util.getMeasuringTimeMs();
        if (world != cacheWorld) {
            CACHE.clear();
            CELLS.clear();
            cacheWorld = world;
        }
        if (now != frameMs) {
            frameMs = now;
            raysLeft = RAYS_PER_FRAME;
        }
        if (now - lastPruneMs > FORGET_MS) {
            lastPruneMs = now;
            CACHE.values().removeIf(en -> now - en.seenMs > FORGET_MS);
            CELLS.values().removeIf(en -> now - en.seenMs > FORGET_MS);
        }
    }

    /** Centre first (usually decides it), then the corners, pulled in slightly off the block faces. */
    private static boolean test(ClientWorld world, Box b, double cx, double cy, double cz) {
        WorldChunk[] chunk = new WorldChunk[1];
        Opacity o = (x, y, z) -> opaque(world, x, y, z, chunk);
        if (o.at(MathHelper.floor(cx), MathHelper.floor(cy), MathHelper.floor(cz))) return true; // camera in a block: cannot judge
        return test(o, b, cx, cy, cz);
    }

    /** Opaque full cube at a block position. */
    @FunctionalInterface
    interface Opacity {
        boolean at(int x, int y, int z);
    }

    static boolean test(Opacity o, Box b, double cx, double cy, double cz) {
        double in = 0.05;
        double x0 = b.minX + in, x1 = b.maxX - in, y0 = b.minY + in, y1 = b.maxY - in, z0 = b.minZ + in, z1 = b.maxZ - in;
        if (x0 > x1) x0 = x1 = (b.minX + b.maxX) * 0.5;
        if (y0 > y1) y0 = y1 = (b.minY + b.maxY) * 0.5;
        if (z0 > z1) z0 = z1 = (b.minZ + b.maxZ) * 0.5;
        if (clear(o, cx, cy, cz, (x0 + x1) * 0.5, (y0 + y1) * 0.5, (z0 + z1) * 0.5)) return true;
        for (int i = 0; i < 8; i++) {
            if (clear(o, cx, cy, cz, (i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Walks the blocks between the camera and the target point (Amanatides–Woo); true if none of them,
     * excluding the camera's and the target's own block, is an opaque full cube.
     */
    static boolean clear(Opacity o, double sx, double sy, double sz, double ex, double ey, double ez) {
        raysLeft--;
        int x = MathHelper.floor(sx), y = MathHelper.floor(sy), z = MathHelper.floor(sz);
        int endX = MathHelper.floor(ex), endY = MathHelper.floor(ey), endZ = MathHelper.floor(ez);
        double dx = ex - sx, dy = ey - sy, dz = ez - sz;
        int stepX = dx > 0 ? 1 : dx < 0 ? -1 : 0, stepY = dy > 0 ? 1 : dy < 0 ? -1 : 0, stepZ = dz > 0 ? 1 : dz < 0 ? -1 : 0;
        double tDeltaX = stepX == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dx);
        double tDeltaY = stepY == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dy);
        double tDeltaZ = stepZ == 0 ? Double.MAX_VALUE : Math.abs(1.0 / dz);
        double tMaxX = stepX == 0 ? Double.MAX_VALUE : tDeltaX * (stepX > 0 ? (x + 1 - sx) : (sx - x));
        double tMaxY = stepY == 0 ? Double.MAX_VALUE : tDeltaY * (stepY > 0 ? (y + 1 - sy) : (sy - y));
        double tMaxZ = stepZ == 0 ? Double.MAX_VALUE : tDeltaZ * (stepZ > 0 ? (z + 1 - sz) : (sz - z));
        int steps = Math.abs(endX - x) + Math.abs(endY - y) + Math.abs(endZ - z);
        for (int i = 0; i < steps; i++) {
            if (tMaxX < tMaxY && tMaxX < tMaxZ) {
                x += stepX;
                tMaxX += tDeltaX;
            } else if (tMaxY < tMaxZ) {
                y += stepY;
                tMaxY += tDeltaY;
            } else {
                z += stepZ;
                tMaxZ += tDeltaZ;
            }
            if (x == endX && y == endY && z == endZ) return true;
            if (o.at(x, y, z)) return false;
        }
        return true;
    }

    private static final BlockPos.Mutable POS = new BlockPos.Mutable();

    /** Opaque full cube at x, y, z; unloaded or out-of-world counts as clear. */
    private static boolean opaque(ClientWorld world, int x, int y, int z, WorldChunk[] cache) {
        if (world.isOutOfHeightLimit(y)) return false;
        int cx = x >> 4, cz = z >> 4;
        WorldChunk c = cache == null ? null : cache[0];
        if (c == null || c.getPos().x != cx || c.getPos().z != cz) {
            if (!world.getChunkManager().isChunkLoaded(cx, cz)) return false;
            c = world.getChunk(cx, cz);
            if (cache != null) cache[0] = c;
        }
        return c.getBlockState(POS.set(x, y, z)).isOpaqueFullCube();
    }

    private static double sq(double x, double y, double z) {
        return x * x + y * y + z * z;
    }
}
