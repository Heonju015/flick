package dev.bimbimbambam.client.feature;

/**
 * Built-in optimizations: always on, no settings. Chosen so they cost nothing visible in play.
 * Also built in: {@link OcclusionCulling} (entities and block entities hidden behind blocks are not drawn).
 * The launcher adds Sodium / Lithium / FerriteCore on top.
 */
public final class Performance {
    /** Frame cap while the window is unfocused (alt-tabbed, game on a second monitor). */
    public static final int UNFOCUSED_FPS = 30;
    /** Mobs, items, … beyond this are not drawn. Players are always drawn. */
    public static final int ENTITY_DISTANCE = 64;
    /** Chests, signs, banners, … beyond this are not drawn (vanilla: 64). */
    public static final int BLOCK_ENTITY_DISTANCE = 48;

    private Performance() { }
}
