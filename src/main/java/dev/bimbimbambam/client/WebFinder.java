package dev.bimbimbambam.client;

import java.util.Optional;

import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public final class WebFinder {
    private WebFinder() {}

    /** Nearest cobweb (by distance from block center to the given point) within a cube of {@code radius}. */
    public static Optional<BlockPos> nearestCobweb(World world, double x, double y, double z, int radius) {
        BlockPos origin = BlockPos.ofFloored(x, y, z);
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        BlockPos best = null;
        double bestDistSq = Double.MAX_VALUE;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    cursor.set(origin.getX() + dx, origin.getY() + dy, origin.getZ() + dz);
                    if (!world.getBlockState(cursor).isOf(Blocks.COBWEB)) continue;

                    double cx = cursor.getX() + 0.5 - x;
                    double cy = cursor.getY() + 0.5 - y;
                    double cz = cursor.getZ() + 0.5 - z;
                    double distSq = cx * cx + cy * cy + cz * cz;
                    if (distSq < bestDistSq) {
                        bestDistSq = distSq;
                        best = cursor.toImmutable();
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }
}
