package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.Test;

class SpawnerOriginTest {
    private static final String OW = "minecraft:overworld";
    private static final String NETHER = "minecraft:the_nether";

    @Test
    void dungeonSpawnerIsNatural() {
        assertFalse(SpawnerOrigin.isPlayerPlaced("minecraft:zombie", OW, Set.of("minecraft:air", "minecraft:mossy_cobblestone")));
        assertFalse(SpawnerOrigin.isPlayerPlaced("minecraft:skeleton", OW, Set.of("minecraft:cobblestone")));
    }

    @Test
    void structureSpawnersAreNatural() {
        assertFalse(SpawnerOrigin.isPlayerPlaced("minecraft:cave_spider", OW, Set.of("minecraft:cobweb")));
        assertFalse(SpawnerOrigin.isPlayerPlaced("minecraft:silverfish", OW, Set.of("minecraft:stone_brick_stairs")));
        assertFalse(SpawnerOrigin.isPlayerPlaced("minecraft:blaze", NETHER, Set.of("minecraft:nether_bricks")));
        assertFalse(SpawnerOrigin.isPlayerPlaced("minecraft:magma_cube", NETHER, Set.of("minecraft:polished_blackstone_bricks")));
    }

    @Test
    void naturalMobWithoutStructureBlocksIsPlayerPlaced() {
        assertTrue(SpawnerOrigin.isPlayerPlaced("minecraft:zombie", OW, Set.of("minecraft:glass", "minecraft:hopper")));
        assertTrue(SpawnerOrigin.isPlayerPlaced("minecraft:blaze", NETHER, Set.of("minecraft:obsidian")));
    }

    @Test
    void nonNaturalMobOrWrongDimensionIsPlayerPlaced() {
        assertTrue(SpawnerOrigin.isPlayerPlaced("minecraft:iron_golem", OW, Set.of("minecraft:cobblestone")));
        assertTrue(SpawnerOrigin.isPlayerPlaced("minecraft:creeper", OW, Set.of("minecraft:mossy_cobblestone")));
        assertTrue(SpawnerOrigin.isPlayerPlaced("minecraft:blaze", OW, Set.of("minecraft:nether_bricks")));
    }

    @Test
    void emptySpawnerIsPlayerPlaced() {
        assertTrue(SpawnerOrigin.isPlayerPlaced("", OW, Set.of("minecraft:cobblestone")));
        assertTrue(SpawnerOrigin.isPlayerPlaced(null, OW, Set.of()));
    }
}
