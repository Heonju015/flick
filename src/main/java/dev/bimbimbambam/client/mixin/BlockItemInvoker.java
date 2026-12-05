package dev.bimbimbambam.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.block.BlockState;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;

/**
 * Printer: runs the item's own placement logic client-side, so the predicted state is exactly what the
 * server computes for the same click and rotation (wall vs standing torches, signs, etc. included).
 */
@Mixin(BlockItem.class)
public interface BlockItemInvoker {
    @Invoker("getPlacementState")
    BlockState bimbimbambam$getPlacementState(ItemPlacementContext context);

    /** canPlaceAt plus the entity-collision check BlockItem itself does. */
    @Invoker("canPlace")
    boolean bimbimbambam$canPlace(ItemPlacementContext context, BlockState state);
}
