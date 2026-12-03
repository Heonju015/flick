package dev.bimbimbambam.client.hud;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * Something drawn on the HUD that the HUD editor can move. Positions are normalised: 0 = left/top
 * edge, 1 = right/bottom edge, of the room left over by the element's size, so they survive window and
 * GUI scale changes.
 */
public interface HudElement {
    Text hudName();

    /** The owning module is on. */
    boolean hudEnabled();

    void setHudEnabled(boolean on);

    /** Size in GUI pixels; {@code preview} = editor placeholder content when there is nothing to show. */
    int hudWidth(boolean preview);

    int hudHeight(boolean preview);

    double hudX();

    double hudY();

    void setHudPos(double x, double y);

    void resetHudPos();

    /** Draw at the top-left corner (x, y). */
    void renderHud(DrawContext ctx, int x, int y, boolean preview);

    static int originX(HudElement e, int screenW, boolean preview) {
        return (int) Math.round(Math.max(0, screenW - e.hudWidth(preview)) * clamp(e.hudX()));
    }

    static int originY(HudElement e, int screenH, boolean preview) {
        return (int) Math.round(Math.max(0, screenH - e.hudHeight(preview)) * clamp(e.hudY()));
    }

    private static double clamp(double v) {
        return Double.isNaN(v) ? 0 : Math.max(0, Math.min(1, v));
    }
}
