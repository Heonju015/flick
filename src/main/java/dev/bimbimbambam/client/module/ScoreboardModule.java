package dev.bimbimbambam.client.module;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.List;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.ScoreboardSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.hud.HudElement;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * Scoreboard. Moves / resizes the vanilla sidebar scoreboard to where the HUD editor puts it. The
 * vanilla draw is measured each frame (its two background fills give the exact box), and the next
 * frame is drawn translated and scaled from that box to the chosen spot. Off: vanilla placement.
 */
public final class ScoreboardModule extends SimpleModule<ScoreboardSettings> implements HudElement {
    private static final String[] SAMPLE = {"플레이어 12", "킬 3", "코인 250", "맵 로비", "서버.net"};
    private static ScoreboardModule instance;

    /** Last measured vanilla box (unscaled, untranslated) and when. */
    private int bx0, by0, bx1, by1;
    private long measuredAt;
    private int mx0, my0, mx1, my1;
    private boolean measuring;

    public ScoreboardModule(ModSettings root, SettingsStore store) {
        super(root, store, "scoreboard", Category.RENDER, s -> s.scoreboard, KeySlot.SCOREBOARD_TOGGLE);
        instance = this;
    }

    @Override
    protected List<Opt> options() {
        return List.of(new Opt.Note(key("note"), key("note.desc")));
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    private boolean live() {
        return System.currentTimeMillis() - measuredAt < 600 && bx1 > bx0;
    }

    // ---------------------------------------------------------------- vanilla hooks

    /** renderScoreboardSidebar HEAD: always pushes (RETURN pops). */
    public static void begin(DrawContext ctx) {
        ctx.getMatrices().pushMatrix();
        ScoreboardModule m = instance;
        if (m == null) return;
        m.measuring = true;
        m.mx0 = m.my0 = Integer.MAX_VALUE;
        m.mx1 = m.my1 = Integer.MIN_VALUE;
        if (!m.settings().enabled || !m.live()) return;
        int x = HudElement.originX(m, ctx.getScaledWindowWidth(), false);
        int y = HudElement.originY(m, ctx.getScaledWindowHeight(), false);
        float s = (float) m.settings().hudScale;
        ctx.getMatrices().translate(x, y);
        ctx.getMatrices().scale(s, s);
        ctx.getMatrices().translate(-m.bx0, -m.by0);
    }

    /** Each background fill of the sidebar (redirected): grow the measured box. */
    public static void measure(int x1, int y1, int x2, int y2) {
        ScoreboardModule m = instance;
        if (m == null || !m.measuring) return;
        m.mx0 = Math.min(m.mx0, Math.min(x1, x2));
        m.my0 = Math.min(m.my0, Math.min(y1, y2));
        m.mx1 = Math.max(m.mx1, Math.max(x1, x2));
        m.my1 = Math.max(m.my1, Math.max(y1, y2));
    }

    public static void end(DrawContext ctx) {
        ctx.getMatrices().popMatrix();
        ScoreboardModule m = instance;
        if (m == null || !m.measuring) return;
        m.measuring = false;
        if (m.mx1 > m.mx0) {
            m.bx0 = m.mx0;
            m.by0 = m.my0;
            m.bx1 = m.mx1;
            m.by1 = m.my1;
            m.measuredAt = System.currentTimeMillis();
        }
    }

    // ---------------------------------------------------------------- HudElement

    @Override
    public Text hudName() {
        return name();
    }

    @Override
    public boolean hudEnabled() {
        return isEnabled();
    }

    @Override
    public void setHudEnabled(boolean on) {
        setEnabled(on);
    }

    private int sampleW() {
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        int w = tr.getWidth("스코어보드");
        for (String s : SAMPLE) w = Math.max(w, tr.getWidth(s) + 12);
        return w + 4;
    }

    @Override
    public int hudWidth(boolean preview) {
        return live() ? bx1 - bx0 : sampleW();
    }

    @Override
    public int hudHeight(boolean preview) {
        return live() ? by1 - by0 : (SAMPLE.length + 1) * 9 + 1;
    }

    @Override
    public double hudX() {
        return settings().hudX;
    }

    @Override
    public double hudY() {
        return settings().hudY;
    }

    @Override
    public void setHudPos(double x, double y) {
        settings().hudX = x;
        settings().hudY = y;
    }

    @Override
    public void resetHudPos() {
        setHudPos(ScoreboardSettings.DEFAULT_X, ScoreboardSettings.DEFAULT_Y);
        settings().hudScale = 1.0;
    }

    @Override
    public double hudScale() {
        return settings().hudScale;
    }

    @Override
    public void setHudScale(double scale) {
        settings().hudScale = scale;
    }

    /** Vanilla draws the real one; the editor gets a look-alike sample when there is none. */
    @Override
    public void renderHud(DrawContext ctx, int x, int y, boolean preview) {
        if (!preview || live()) return;
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        int w = sampleW();
        ctx.fill(x, y, x + w, y + 10, 0x66000000);
        ctx.fill(x, y + 10, x + w, y + 10 + SAMPLE.length * 9 + 1, 0x4C000000);
        String title = "스코어보드";
        ctx.drawText(tr, title, x + (w - tr.getWidth(title)) / 2, y + 1, 0xFFFFFFFF, false);
        for (int i = 0; i < SAMPLE.length; i++) {
            ctx.drawText(tr, SAMPLE[i], x + 2, y + 11 + i * 9, 0xFFFFFFFF, false);
            String n = String.valueOf(SAMPLE.length - i);
            ctx.drawText(tr, n, x + w - 1 - tr.getWidth(n), y + 11 + i * 9, 0xFFFF5555, false);
        }
    }
}
