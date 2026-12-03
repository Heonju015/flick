package dev.bimbimbambam.client.module;

import java.util.List;

import dev.bimbimbambam.client.CrosshairSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.Opt;
import dev.bimbimbambam.client.ui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.MathHelper;

/**
 * Crosshair. Replaces the vanilla crosshair sprite (only that draw: the attack indicator and the
 * "when to show" rules stay vanilla) with a pixel pattern: a preset, or CUSTOM built from length /
 * thickness / gap / dot / T-shape. Drawn in the chosen colour and opacity, optionally with a thin
 * dark outline, at {@link CrosshairSettings#size} GUI pixels per pattern pixel.
 *
 * <p>PVP reproduces the shape of the "PvP Crosshair" resource pack you sent (small corner brackets
 * around a gapped cross); the pack's file itself is not included.
 */
public final class CrosshairModule extends SimpleModule<CrosshairSettings> {
    private static CrosshairModule instance;

    private static final String[] PVP = {
            ".......#.......",
            "....##.#.##....",
            "....#..#..#....",
            "...............",
            "...###...###...",
            "...............",
            "....#..#..#....",
            "....##.#.##....",
            ".......#......."};
    private static final String[] DOT = {".#.", "###", ".#."};
    private static final String[] CIRCLE = {
            "..###..",
            ".#...#.",
            "#.....#",
            "#..#..#",
            "#.....#",
            ".#...#.",
            "..###.."};
    private static final String[] X = {
            "#.......#",
            ".#.....#.",
            "..#...#..",
            ".........",
            "....#....",
            ".........",
            "..#...#..",
            ".#.....#.",
            "#.......#"};
    private static final String[] BRACKETS = {
            "##.....##",
            "#.......#",
            ".........",
            ".........",
            "....#....",
            ".........",
            ".........",
            "#.......#",
            "##.....##"};
    private static final String[] CHEVRON = {
            "....#....",
            "...#.#...",
            "..#...#..",
            ".........",
            "....#....",
            ".........",
            "........."};
    private static final String[] HEART = {
            ".##.##.",
            "#######",
            "#######",
            ".#####.",
            "..###..",
            "...#..."};

    public CrosshairModule(ModSettings root, SettingsStore store) {
        super(root, store, "crosshair", Category.RENDER, s -> s.crosshair, KeySlot.CROSSHAIR_TOGGLE);
        instance = this;
    }

    @Override
    protected List<Opt> options() {
        return List.of(
                new Opt.Choice<>(key("preset"), key("preset.desc"), CrosshairSettings.Preset.values(),
                        () -> settings().preset, v -> settings().preset = v),
                new Opt.Choice<>(key("color"), key("color.desc"), CrosshairSettings.Color.values(),
                        () -> settings().color, v -> settings().color = v),
                new Opt.Slider(key("opacity"), key("opacity.desc"), 10, 100, 5, "%.0f%%",
                        () -> settings().opacity, v -> settings().opacity = (int) v),
                new Opt.Slider(key("size"), key("size.desc"), 0.5, 3.0, 0.25, "%.2fx",
                        () -> settings().size, v -> settings().size = v),
                new Opt.Toggle(key("outline"), key("outline.desc"), () -> settings().outline, v -> settings().outline = v),
                new Opt.Note(key("custom"), key("custom.desc")),
                new Opt.Slider(key("length"), key("length.desc"), 0, 10, 1, "%.0f",
                        () -> settings().length, v -> settings().length = (int) v),
                new Opt.Slider(key("thickness"), key("thickness.desc"), 1, 4, 1, "%.0f",
                        () -> settings().thickness, v -> settings().thickness = (int) v),
                new Opt.Slider(key("gap"), key("gap.desc"), 0, 8, 1, "%.0f",
                        () -> settings().gap, v -> settings().gap = (int) v),
                new Opt.Toggle(key("dot"), key("dot.desc"), () -> settings().dot, v -> settings().dot = v),
                new Opt.Toggle(key("t"), key("t.desc"), () -> settings().tStyle, v -> settings().tStyle = v));
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    /** From the redirected vanilla crosshair draw. @return true when drawn here (skip vanilla) */
    public static boolean draw(DrawContext ctx) {
        CrosshairModule m = instance;
        if (m == null || !m.settings().enabled) return false;
        m.render(ctx);
        return true;
    }

    private void render(DrawContext ctx) {
        CrosshairSettings s = settings();
        boolean[][] grid = grid(s);
        int h = grid.length, w = h == 0 ? 0 : grid[0].length;
        if (w == 0) return;
        float px = (float) s.size;
        float cx = ctx.getScaledWindowWidth() / 2f, cy = ctx.getScaledWindowHeight() / 2f;
        ctx.getMatrices().pushMatrix();
        // centre the pattern; odd sizes land on the vanilla centre pixel
        ctx.getMatrices().translate(Math.round(cx - w * px / 2f), Math.round(cy - h * px / 2f));
        ctx.getMatrices().scale(px, px);
        int alpha = Math.round(s.opacity / 100f * 255f);
        if (s.outline) {
            int o = (Math.round(alpha * 0.75f) << 24) | 0x101018;
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) if (grid[y][x]) ctx.fill(x - 1, y - 1, x + 2, y + 2, o);
        }
        int rgb = color(s.color);
        int c = (alpha << 24) | rgb;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!grid[y][x]) continue;
                // run-length merge so long arms are one fill
                int x2 = x;
                while (x2 + 1 < w && grid[y][x2 + 1]) x2++;
                ctx.fill(x, y, x2 + 1, y + 1, c);
                x = x2;
            }
        }
        ctx.getMatrices().popMatrix();
    }

    private static int color(CrosshairSettings.Color c) {
        return switch (c) {
            case WHITE -> 0xFFFFFF;
            case THEME -> Ui.ACCENT;
            case PINK -> 0xFFA6C9;
            case MINT -> 0x8FE3C1;
            case SKY -> 0x9CC9FF;
            case YELLOW -> 0xFFE08A;
            case RED -> 0xFF5A6E;
            case BLACK -> 0x101018;
            case RAINBOW -> MathHelper.hsvToRgb((System.currentTimeMillis() % 3000) / 3000f, 0.5f, 1f) & 0xFFFFFF;
        };
    }

    private static boolean[][] grid(CrosshairSettings s) {
        return switch (s.preset) {
            case PVP -> parse(PVP);
            case CLASSIC -> cross(4, 1, 2, false, false);
            case DOT -> parse(DOT);
            case T_SHAPE -> cross(4, 1, 2, true, true);
            case CIRCLE -> parse(CIRCLE);
            case X -> parse(X);
            case BRACKETS -> parse(BRACKETS);
            case CHEVRON -> parse(CHEVRON);
            case HEART -> parse(HEART);
            case CUSTOM -> cross(s.length, s.thickness, s.gap, s.dot, s.tStyle);
        };
    }

    private static boolean[][] parse(String[] rows) {
        boolean[][] g = new boolean[rows.length][rows[0].length()];
        for (int y = 0; y < rows.length; y++) for (int x = 0; x < rows[y].length(); x++) g[y][x] = rows[y].charAt(x) == '#';
        return g;
    }

    /** Plus-shaped crosshair: arms of {@code len}, {@code thick} wide, {@code gap} from the centre. */
    static boolean[][] cross(int len, int thick, int gap, boolean dot, boolean noTop) {
        int core = thick; // centre block size
        int n = core + 2 * (gap + len);
        if (n <= 0) n = 1;
        boolean[][] g = new boolean[n][n];
        int c0 = gap + len, c1 = c0 + core; // centre block [c0, c1)
        for (int i = 0; i < len; i++) {
            for (int t = 0; t < thick; t++) {
                int a = c0 - gap - 1 - i, b = c1 + gap + i; // left / top and right / bottom arm cells
                g[c0 + t][a] = true;
                g[c0 + t][b] = true;
                if (!noTop) g[a][c0 + t] = true;
                g[b][c0 + t] = true;
            }
        }
        if (dot || len == 0) for (int y = c0; y < c1; y++) for (int x = c0; x < c1; x++) g[y][x] = true;
        return g;
    }
}
