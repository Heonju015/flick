package dev.bimbimbambam.client;

/**
 * Base Finder scoring. Pure: works on registry ids as strings so it can be unit-tested without the game.
 *
 * <p>Each loaded chunk gets a {@link Tally} of what it holds. Signals are weighted by how often vanilla
 * world generation places them:
 * <ul>
 *   <li>{@link #CERTAIN}: never generated naturally (shulker boxes, beacons, ender chests, concrete and
 *       concrete powder). One is enough to flag the chunk.</li>
 *   <li>{@link #STRONG}: rare or absent in generation (hoppers, enchanting tables, signs, jukeboxes,
 *       droppers, crafters, lit nether portals).</li>
 *   <li>{@link #WEAK}: common in villages, temples, ships and dungeons (chests, beds, furnaces, barrels…).
 *       Ignored in chunks next to a structure marker (bell, vault, trial spawner, sculk shrieker / catalyst,
 *       reinforced deepslate, purpur blocks), so villages, trial chambers, ancient cities and end cities
 *       don't trip it.</li>
 * </ul>
 * A chunk is flagged when it scores itself and the 3×3 chunks around it together reach the threshold, so a
 * base split over chunk borders still adds up. The weight tables are from vanilla 1.21 structure contents
 * as far as known; datapacks or plugins that generate player-like builds can still cause false hits.
 */
public final class BaseScore {
    private BaseScore() {}

    public static final int NONE = 0;
    public static final int WEAK = 1;
    public static final int STRONG = 3;
    /** Score of one never-natural signal; also flags its chunk on its own. */
    public static final int CERTAIN = 8;
    /** Not scored; marks a natural structure so {@link #WEAK} signals around it are ignored. */
    public static final int MARKER = -1;

    /** Weight of a block entity type id, e.g. {@code minecraft:chest}. */
    public static int blockEntityWeight(String id) {
        return switch (strip(id)) {
            case "shulker_box", "beacon", "ender_chest" -> CERTAIN;
            case "hopper", "enchanting_table", "sign", "hanging_sign", "jukebox", "dropper", "crafter" -> STRONG;
            case "chest", "trapped_chest", "barrel", "bed", "furnace", "blast_furnace", "smoker", "dispenser",
                    "brewing_stand", "lectern", "banner", "skull", "chiseled_bookshelf" -> WEAK;
            case "bell", "vault", "trial_spawner", "sculk_shrieker", "sculk_catalyst" -> MARKER;
            default -> NONE;
        };
    }

    /**
     * Weight of a block id seen in a chunk section's palette. Only blocks that say something on their own
     * are listed; ordinary building blocks are {@link #NONE}.
     */
    public static int blockWeight(String id) {
        String path = strip(id);
        if (path.endsWith("_concrete") || path.endsWith("_concrete_powder")) return CERTAIN;
        return switch (path) {
            case "nether_portal" -> STRONG; // lit portals are always player-made; ruined portals are unlit
            case "reinforced_deepslate", "purpur_block", "purpur_pillar" -> MARKER;
            default -> NONE;
        };
    }

    private static String strip(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? id : id.substring(colon + 1);
    }

    /** What one chunk holds. Counts, not weights; {@link #score} applies the weights. */
    public static final class Tally {
        public int weak;
        public int strong;
        public int certain;
        public int entities;
        public int spawners;
        public boolean marker;
        public int minY = Integer.MAX_VALUE;
        public int maxY = Integer.MIN_VALUE;
        /** Cached {@link #score} given this chunk's marker neighbourhood; set by the caller. */
        public int score;

        /** Adds one signal of {@code weight} at {@code y}. */
        public void add(int weight, int y) {
            switch (weight) {
                case WEAK -> weak++;
                case STRONG -> strong++;
                case CERTAIN -> certain++;
                case MARKER -> {
                    marker = true;
                    return; // markers don't widen the outline
                }
                default -> {
                    return;
                }
            }
            span(y);
        }

        public void span(int y) {
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
        }

        /**
         * Keeps the highest count of each signal seen in either tally. Used with "remember" so data a server
         * only sends while you are close (e.g. below y0 on anti-freecam servers) is kept after it hides it again.
         */
        public void keepPeak(Tally earlier) {
            weak = Math.max(weak, earlier.weak);
            strong = Math.max(strong, earlier.strong);
            certain = Math.max(certain, earlier.certain);
            entities = Math.max(entities, earlier.entities);
            spawners = Math.max(spawners, earlier.spawners);
            marker |= earlier.marker;
            minY = Math.min(minY, earlier.minY);
            maxY = Math.max(maxY, earlier.maxY);
        }

        /** Player-only evidence: a never-natural block or a player-placed spawner. */
        public boolean certain() {
            return certain > 0 || spawners > 0;
        }
    }

    /**
     * Weighted score of one chunk.
     *
     * @param nearMarker a structure marker is in this chunk or one next to it
     */
    public static int score(Tally t, boolean nearMarker) {
        int weak = nearMarker ? 0 : t.weak;
        return weak * WEAK + t.strong * STRONG + t.certain * CERTAIN + t.entities * WEAK + t.spawners * CERTAIN;
    }

    /**
     * @param own the chunk's own score
     * @param cluster sum of the scores of the 3×3 chunks centred on it (own included)
     */
    public static boolean flagged(Tally t, int own, int cluster, int threshold) {
        if (own <= 0) return false;
        return t.certain() || cluster >= threshold;
    }
}
