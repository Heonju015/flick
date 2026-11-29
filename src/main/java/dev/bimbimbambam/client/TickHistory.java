package dev.bimbimbambam.client;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;

import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * Last {@code n} per-tick hitboxes of each tracked entity id, newest last (Vape-style "Ticks" BackTrack).
 * Main thread only.
 */
public final class TickHistory {
    /** Result of {@link #raycast}: which entity id, which stored tick, and where the ray entered its box. */
    public record Hit(int entityId, int ticksAgo, Vec3d pos, double distanceSq) {}

    private final Map<Integer, ArrayDeque<Box>> boxes = new HashMap<>();

    /** Appends this tick's box for {@code id}, keeping at most {@code max} boxes. */
    public void record(int id, Box box, int max) {
        ArrayDeque<Box> q = boxes.computeIfAbsent(id, k -> new ArrayDeque<>());
        q.addLast(box);
        while (q.size() > Math.max(1, max)) q.pollFirst();
    }

    /** Drops every id not in {@code seen}; call once per tick after recording. */
    public void retain(java.util.Set<Integer> seen) {
        boxes.keySet().removeIf(id -> !seen.contains(id));
    }

    public void clear() {
        boxes.clear();
    }

    public boolean isEmpty() {
        return boxes.isEmpty();
    }

    /**
     * Nearest stored box the segment {@code from → to} passes through.
     * @param skipNewest ignore each entity's newest box (the live hitbox vanilla already tested)
     */
    public Hit raycast(Vec3d from, Vec3d to, boolean skipNewest) {
        Hit best = null;
        for (Map.Entry<Integer, ArrayDeque<Box>> e : boxes.entrySet()) {
            int ticksAgo = 0;
            Iterator<Box> it = e.getValue().descendingIterator();
            if (skipNewest && it.hasNext()) {
                it.next();
                ticksAgo++;
            }
            while (it.hasNext()) {
                Box b = it.next();
                Optional<Vec3d> hit = b.contains(from) ? Optional.of(from) : b.raycast(from, to);
                if (hit.isPresent()) {
                    double d = hit.get().squaredDistanceTo(from);
                    if (best == null || d < best.distanceSq()) best = new Hit(e.getKey(), ticksAgo, hit.get(), d);
                }
                ticksAgo++;
            }
        }
        return best;
    }

    /** Visits every stored box with its entity id. */
    public void forEach(BiConsumer<Integer, Box> visitor) {
        for (Map.Entry<Integer, ArrayDeque<Box>> e : boxes.entrySet()) {
            for (Box b : e.getValue()) visitor.accept(e.getKey(), b);
        }
    }
}
