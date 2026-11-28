package dev.bimbimbambam.client;

import java.util.function.IntSupplier;
import java.util.function.Supplier;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexRendering;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;

/** Draws the BackTrack target's latest server-side hitbox as a line box. Registered on BEFORE_DEBUG_RENDER. */
public final class ServerPosRenderer {
    private static final float LINE_WIDTH = 2f;

    private final Supplier<Box> box;
    private final IntSupplier rgb;

    /** @param box world-space box to draw, or null for nothing; @param rgb 0xRRGGBB */
    public ServerPosRenderer(Supplier<Box> box, IntSupplier rgb) {
        this.box = box;
        this.rgb = rgb;
    }

    public void render(WorldRenderContext context) {
        Box b = box.get();
        if (b == null || context.consumers() == null) return;
        Vec3d cam = MinecraftClient.getInstance().gameRenderer.getCamera().getCameraPos();
        // Shape relative to its own min corner, offset relative to the camera: keeps floats small.
        VoxelShape shape = VoxelShapes.cuboid(0, 0, 0, b.getLengthX(), b.getLengthY(), b.getLengthZ());
        VertexConsumer lines = context.consumers().getBuffer(RenderLayers.lines());
        VertexRendering.drawOutline(context.matrices(), lines, shape,
                b.minX - cam.x, b.minY - cam.y, b.minZ - cam.z, 0xFF000000 | (rgb.getAsInt() & 0xFFFFFF), LINE_WIDTH);
    }
}
