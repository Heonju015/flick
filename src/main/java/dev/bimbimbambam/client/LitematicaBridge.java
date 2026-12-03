package dev.bimbimbambam.client;

import java.lang.reflect.Method;

import net.minecraft.world.World;

/**
 * Optional, reflective link to Litematica so this mod loads and runs without it.
 *
 * <p>Checked against Litematica 0.26.17 for 1.21.11 (sakura-ryoko fork):
 * {@code fi.dy.masa.litematica.world.SchematicWorldHandler.getSchematicWorld()} returns the
 * {@code WorldSchematic} holding every loaded placement (a vanilla {@link World} subclass), and
 * {@code fi.dy.masa.litematica.data.DataManager.getRenderLayerRange()} returns the malilib
 * {@code LayerRange} with {@code isPositionWithinRange(int, int, int)}. Litematica's own classes are
 * not remapped, so the names hold in production; primitives-only signatures avoid mapped types.
 */
public final class LitematicaBridge {
    private static boolean resolved;
    private static Method getSchematicWorld;
    private static Method getRenderLayerRange;
    private static Method isPositionWithinRange;

    private LitematicaBridge() {}

    private static void resolve() {
        if (resolved) return;
        resolved = true;
        try {
            Class<?> handler = Class.forName("fi.dy.masa.litematica.world.SchematicWorldHandler");
            getSchematicWorld = handler.getMethod("getSchematicWorld");
        } catch (ReflectiveOperationException | LinkageError e) {
            getSchematicWorld = null;
            return;
        }
        try {
            Class<?> data = Class.forName("fi.dy.masa.litematica.data.DataManager");
            getRenderLayerRange = data.getMethod("getRenderLayerRange");
            Class<?> range = getRenderLayerRange.getReturnType();
            isPositionWithinRange = range.getMethod("isPositionWithinRange", int.class, int.class, int.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            getRenderLayerRange = null; // layer filtering is optional
            isPositionWithinRange = null;
        }
    }

    /** True when Litematica is installed (its API resolved). */
    public static boolean available() {
        resolve();
        return getSchematicWorld != null;
    }

    /** The schematic (hologram) world, or null when Litematica is missing or nothing is loaded. */
    public static World schematicWorld() {
        resolve();
        if (getSchematicWorld == null) return null;
        try {
            return getSchematicWorld.invoke(null) instanceof World w ? w : null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** True when the position is inside Litematica's render layer range (or the range is unavailable). */
    public static boolean inLayerRange(int x, int y, int z) {
        resolve();
        if (getRenderLayerRange == null) return true;
        try {
            Object range = getRenderLayerRange.invoke(null);
            if (range == null) return true;
            return (Boolean) isPositionWithinRange.invoke(range, x, y, z);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }
}
