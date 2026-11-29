package dev.bimbimbambam.client;

import java.util.Map;
import java.util.Set;

/**
 * Decides whether a mob spawner looks player-placed (or player-modified) rather than world-generated.
 * Pure: takes ids as strings so it can be unit-tested without the game.
 *
 * Vanilla generates spawners only for these mobs, each inside a structure with a typical block palette:
 * dungeon (zombie / skeleton / spider on cobblestone), mineshaft (cave spider in cobwebs), stronghold
 * portal room (silverfish on stone bricks), nether fortress (blaze on nether bricks) and bastion
 * (magma cube on blackstone). Trial spawners are a different block and are not handled here.
 *
 * A spawner is reported as player-placed when it is empty (generated spawners always hold a mob), holds
 * a mob vanilla never generates (egg-changed or placed), holds a natural mob in the wrong dimension, or
 * holds a natural mob with none of its structure's blocks nearby. Heuristic: a player farm built around
 * a real dungeon still reads as natural, and a server that strips spawner data reads as empty.
 */
public final class SpawnerOrigin {
    private SpawnerOrigin() {}

    private static final String OVERWORLD = "minecraft:overworld";
    private static final String NETHER = "minecraft:the_nether";

    private record Natural(String dimension, Set<String> context) {}

    private static final Set<String> DUNGEON = Set.of("minecraft:cobblestone", "minecraft:mossy_cobblestone");
    private static final Map<String, Natural> NATURAL = Map.of(
            "minecraft:zombie", new Natural(OVERWORLD, DUNGEON),
            "minecraft:skeleton", new Natural(OVERWORLD, DUNGEON),
            "minecraft:spider", new Natural(OVERWORLD, DUNGEON),
            "minecraft:cave_spider", new Natural(OVERWORLD, Set.of("minecraft:cobweb")),
            "minecraft:silverfish", new Natural(OVERWORLD, Set.of("minecraft:stone_bricks",
                    "minecraft:mossy_stone_bricks", "minecraft:cracked_stone_bricks", "minecraft:stone_brick_stairs")),
            "minecraft:blaze", new Natural(NETHER, Set.of("minecraft:nether_bricks",
                    "minecraft:nether_brick_fence", "minecraft:nether_brick_stairs")),
            "minecraft:magma_cube", new Natural(NETHER, Set.of("minecraft:blackstone",
                    "minecraft:polished_blackstone_bricks", "minecraft:cracked_polished_blackstone_bricks",
                    "minecraft:polished_blackstone", "minecraft:gilded_blackstone", "minecraft:basalt",
                    "minecraft:polished_basalt", "minecraft:chiseled_polished_blackstone")));

    /**
     * @param entityId     spawner mob id such as {@code minecraft:zombie}, or empty/null for an empty spawner
     * @param dimension    world id such as {@code minecraft:overworld}
     * @param nearbyBlocks block ids found around the spawner
     */
    public static boolean isPlayerPlaced(String entityId, String dimension, Set<String> nearbyBlocks) {
        if (entityId == null || entityId.isEmpty()) return true;
        Natural n = NATURAL.get(entityId);
        if (n == null || !n.dimension().equals(dimension)) return true;
        for (String block : n.context()) if (nearbyBlocks.contains(block)) return false;
        return true;
    }
}
