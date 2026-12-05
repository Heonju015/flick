package dev.bimbimbambam.client.module.hud;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.FeatureSettings.ScoreboardConfig;
import dev.bimbimbambam.client.hud.HudRenderer;
import dev.bimbimbambam.client.ui.Ui.Rect;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Util;

/**
 * Scoreboard: moves / scales the vanilla sidebar scoreboard to where the HUD editor puts it. The vanilla
 * draw is measured each frame (its background fills give the exact box), and the next frame is drawn
 * translated and scaled from that box to the chosen spot. Off: vanilla placement. Vanilla still draws
 * the real one; this element only draws a sample in the HUD editor when there is no scoreboard.
 */
public final class ScoreboardHud extends HudModule<ScoreboardConfig> {
    private static final String[] SAMPLE = {"Player 12", "Kills 3", "Coins 250", "Map Lobby", "play.example.net"};
    private static final String TITLE = "Scoreboard";

    /** Last measured vanilla box (unscaled, untranslated) and when. */
    private static int bx0, by0, bx1, by1;
    private static long measuredAt;
    private static int mx0, my0, mx1, my1;
    private static boolean measuring;

    public ScoreboardHud(ModSettings root, SettingsStore store) {
        super("scoreboard", root, store, s -> s.features.scoreboard);
    }

    private static boolean live() {
        return Util.getMeasuringTimeMs() - measuredAt < 600 && bx1 > bx0;
    }

    @Override
    public Size measure(MinecraftClient client, TextRenderer tr, boolean preview) {
        if (live()) return new Size(bx1 - bx0, by1 - by0);
        if (!preview) return null;
        int w = tr.getWidth(TITLE);
        for (String s : SAMPLE) w = Math.max(w, tr.getWidth(s) + 12);
        return new Size(w + 4, (SAMPLE.length + 1) * 9 + 1);
    }

    @Override
    public void render(DrawContext ctx, MinecraftClient client, TextRenderer tr, Size size, boolean preview) {
        if (!preview || live()) return;
        int w = size.w();
        ctx.fill(0, 0, w, 10, 0x66000000);
        ctx.fill(0, 10, w, 10 + SAMPLE.length * 9 + 1, 0x4C000000);
        ctx.drawText(tr, TITLE, (w - tr.getWidth(TITLE)) / 2, 1, 0xFFFFFFFF, false);
        for (int i = 0; i < SAMPLE.length; i++) {
            ctx.drawText(tr, SAMPLE[i], 2, 11 + i * 9, 0xFFFFFFFF, false);
            String n = String.valueOf(SAMPLE.length - i);
            ctx.drawText(tr, n, w - 1 - tr.getWidth(n), 11 + i * 9, 0xFFFF5555, false);
        }
    }

    // ------------------------------------------------------------ vanilla hooks (InGameHudMixin)

    /** Sidebar HEAD: always pushes (RETURN pops). */
    public static void begin(DrawContext ctx) {
        ctx.getMatrices().pushMatrix();
        measuring = true;
        mx0 = my0 = Integer.MAX_VALUE;
        mx1 = my1 = Integer.MIN_VALUE;
        ModSettings s = BimbimbambamClient.settings();
        if (s == null || !s.features.scoreboard.enabled || !live()) return;
        ScoreboardConfig c = s.features.scoreboard;
        Rect r = HudRenderer.bounds(ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(), c,
                new Size(bx1 - bx0, by1 - by0));
        float k = c.scale / 100f;
        ctx.getMatrices().translate(r.x(), r.y());
        ctx.getMatrices().scale(k, k);
        ctx.getMatrices().translate(-bx0, -by0);
    }

    /** Each background fill of the sidebar: grow the measured box. */
    public static void measure(int x1, int y1, int x2, int y2) {
        if (!measuring) return;
        mx0 = Math.min(mx0, Math.min(x1, x2));
        my0 = Math.min(my0, Math.min(y1, y2));
        mx1 = Math.max(mx1, Math.max(x1, x2));
        my1 = Math.max(my1, Math.max(y1, y2));
    }

    public static void end(DrawContext ctx) {
        ctx.getMatrices().popMatrix();
        if (!measuring) return;
        measuring = false;
        if (mx1 > mx0) {
            bx0 = mx0;
            by0 = my0;
            bx1 = mx1;
            by1 = my1;
            measuredAt = Util.getMeasuringTimeMs();
        }
    }
}
