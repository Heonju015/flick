package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.module.Module;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Util;

/**
 * Click GUI: one draggable panel per {@link Category}, plus a Client panel for general settings.
 *
 * <ul>
 *   <li>Left-click anywhere on a module row: on/off. Right-click: open its settings window
 *       (right-click the same module again to close it).</li>
 *   <li>Drag a panel by its header; click the chevron (or right-click the header) to fold it.</li>
 *   <li>The settings window hosts the module's existing {@link BaseScreen} pane; drag it by its title bar.</li>
 * </ul>
 *
 * Panel positions, folds and the window position live for the game session. ESC backs out of a
 * sub-pane, then closes the settings window, then the GUI; the menu key closes. Settings are saved on close.
 */
public final class ClickGuiScreen extends Screen implements BaseScreen.PaneHost {
    private static final int PANEL_W = 124;
    private static final int HEAD_H = 22;
    private static final int ROW_H = 18;
    /** Space above the first row and below the last; part of those rows' hit areas. */
    private static final int BODY_PAD = 4;
    private static final int ROW_INSET = 4;
    private static final int RADIUS = 6;
    private static final int GAP = 10;
    private static final int TOP = 30;
    private static final int BRAND_Y = 10;
    private static final int GRAB_H = 18;
    private static final int WIN_W = BaseScreen.PANEL_W;
    private static final int WIN_RADIUS = 8;
    private static final int MARGIN = 8;
    private static final int SWITCH_W = 16;
    private static final int SWITCH_H = 8;
    private static final long FADE_MS = 220;
    private static final long STAGGER_MS = 45;
    private static final long WIN_FADE_MS = 140;
    private static final long CLOSE_GUARD_MS = 300;
    private static final int SCROLL_STEP = 16;
    private static final String CLIENT_PANEL = "client";

    /** Session memory: panel id → {x, y}, folded panel ids, settings window position. */
    private static final Map<String, int[]> POSITIONS = new HashMap<>();
    private static final Set<String> FOLDED = new HashSet<>();
    private static int[] windowPos;

    /** A category column. {@code modules} holds indices into {@link #modules}; empty for the Client panel. */
    private final class Panel {
        final String id;
        final Category category;
        /** Position in the initial layout; staggers the open animation. */
        final int order;
        final List<Integer> modules = new ArrayList<>();
        int x, y;
        /** Fold animation: 1 open, 0 folded. Hit-testing follows {@link #folded()} directly. */
        float openT;

        Panel(String id, Category category, int order) {
            this.id = id;
            this.category = category;
            this.order = order;
            this.openT = folded() ? 0f : 1f;
        }

        boolean folded() {
            return FOLDED.contains(id);
        }

        int rows() {
            return category == null ? 2 : modules.size();
        }

        int bodyH() {
            return rows() * ROW_H + 2 * BODY_PAD;
        }

        int height() {
            return HEAD_H + (folded() ? 0 : bodyH());
        }

        int drawnHeight() {
            return HEAD_H + Math.round(bodyH() * openT);
        }

        int accent() {
            return category == null ? ACCENT : category.color;
        }

        Rect header() {
            return new Rect(x, y, PANEL_W, HEAD_H);
        }

        Rect chevron() {
            return new Rect(x + PANEL_W - 20, y + 4, 14, HEAD_H - 8);
        }

        /** Click/hover area of row {@code i}: full panel width, rows touch, edge rows absorb the padding. */
        Rect row(int i) {
            int top = i == 0 ? y + HEAD_H : y + HEAD_H + BODY_PAD + i * ROW_H;
            int bottom = i == rows() - 1 ? y + height() : y + HEAD_H + BODY_PAD + (i + 1) * ROW_H;
            return new Rect(x, top, PANEL_W, bottom - top);
        }

        /** Drawn pill of row {@code i}, shifted by the open animation's {@code dy}. */
        Rect rowPill(int i, int dy) {
            return new Rect(x + ROW_INSET, y + dy + HEAD_H + BODY_PAD + i * ROW_H + 1, PANEL_W - 2 * ROW_INSET, ROW_H - 2);
        }

        Rect bounds() {
            return new Rect(x, y, PANEL_W, height());
        }
    }

    private final List<Module> modules;
    private final ModSettings root;
    private final SettingsStore store;
    private final String version;
    /** Draw order; the last panel is on top and gets clicks first. */
    private final List<Panel> panels = new ArrayList<>();
    private final float[] onT;
    /** Spring velocity of {@link #onT} (per second); the switch wobbles into place. */
    private final float[] onV;
    private final float[] hoverT;
    /** When each module was last toggled from the GUI (ripple), 0 = never. */
    private final long[] popAt;

    /** Little hearts and sparkles that pop out of a switch turned on. */
    private record Particle(float x, float y, float vx, float vy, long born, String glyph, int rgb) {}

    private final List<Particle> particles = new ArrayList<>();
    private static final long POP_MS = 420;
    private static final long PARTICLE_MS = 750;
    private static final long WIN_POP_MS = 260;
    private static final long WIN_CLOSE_MS = 170;

    /** A settings window drawn shrinking away after it was closed. */
    private record Closing(BaseScreen pane, int x, int y, int h, int accent, String title, long at) {}

    private Closing closing;
    /** When the window last appeared (not for page changes inside it). */
    private long windowShownAt;
    /** Settings panes cached per module (last entry: General) so their state survives reopening. */
    private final BaseScreen[] rootPanes;
    private final Deque<BaseScreen> stack = new ArrayDeque<>();

    private final long openedAt = Util.getMeasuringTimeMs();
    private long lastFrameMs = openedAt;
    private long windowOpenedAt;
    /** Module index shown in the window, {@code modules.size()} for General, -1 when closed. */
    private int windowFor = -1;
    private int wx, wy, wh, scroll;

    private Panel dragPanel;
    private boolean dragWindow;
    private int dragOffX, dragOffY;

    public ClickGuiScreen(List<Module> modules, ModSettings root, SettingsStore store) {
        super(Text.literal("bimbimbambam"));
        this.modules = List.copyOf(modules);
        this.root = root;
        this.store = store;
        this.onT = new float[this.modules.size()];
        this.hoverT = new float[this.modules.size()];
        this.onV = new float[this.modules.size()];
        this.popAt = new long[this.modules.size()];
        for (int i = 0; i < onT.length; i++) onT[i] = this.modules.get(i).isEnabled() ? 1f : 0f;
        this.rootPanes = new BaseScreen[this.modules.size() + 1];
        this.version = FabricLoader.getInstance().getModContainer("bimbimbambam")
                .map(c -> "v" + c.getMetadata().getVersion().getFriendlyString()).orElse("");

        for (Category c : Category.values()) {
            Panel p = new Panel(c.name(), c, panels.size());
            for (int i = 0; i < this.modules.size(); i++) if (this.modules.get(i).category() == c) p.modules.add(i);
            if (!p.modules.isEmpty()) panels.add(p);
        }
        panels.add(new Panel(CLIENT_PANEL, null, panels.size()));
    }

    private BaseScreen pane() {
        return stack.peek();
    }

    // ---------------------------------------------------------------- layout

    /**
     * Default layout: one row of panels when they fit, otherwise as many columns as fit, each panel
     * dropped into the currently shortest column (so the small Client panel tucks under a short one).
     * When a single row plus the settings window fit side by side, the row shifts left to make room.
     * Panels the player dragged keep their session position.
     */
    @Override
    protected void init() {
        int n = panels.size();
        int columns = Math.max(1, Math.min(n, (width - 2 * MARGIN + GAP) / (PANEL_W + GAP)));
        int total = columns * PANEL_W + (columns - 1) * GAP;
        int group = total + GAP + WIN_W;
        int left = columns == n && group + 2 * MARGIN <= width ? (width - group) / 2 : Math.max(MARGIN, (width - total) / 2);

        int[] bottoms = new int[columns];
        Arrays.fill(bottoms, TOP);
        for (Panel p : panels) {
            int col = 0;
            for (int c = 1; c < columns; c++) if (bottoms[c] < bottoms[col]) col = c;
            int[] saved = POSITIONS.get(p.id);
            if (saved != null) {
                p.x = saved[0];
                p.y = saved[1];
            } else {
                p.x = left + col * (PANEL_W + GAP);
                p.y = bottoms[col];
            }
            bottoms[col] += p.height() + GAP;
            clampPanel(p);
        }
        layoutWindow();
    }

    private void clampPanel(Panel p) {
        p.x = Math.max(0, Math.min(p.x, width - PANEL_W));
        p.y = Math.max(0, Math.min(p.y, height - HEAD_H));
        POSITIONS.put(p.id, new int[] {p.x, p.y});
    }

    private void layoutWindow() {
        BaseScreen p = pane();
        if (p == null) return;
        if (windowPos == null) {
            int right = 0;
            for (Panel panel : panels) right = Math.max(right, panel.x + PANEL_W);
            int x = right + GAP + WIN_W <= width - MARGIN ? right + GAP : width - MARGIN - WIN_W;
            windowPos = new int[] {Math.max(0, x), TOP};
        }
        wh = Math.max(40, Math.min(p.paneHeight(), height - 2 * MARGIN - GRAB_H));
        wx = Math.max(0, Math.min(windowPos[0], width - WIN_W));
        wy = Math.max(0, Math.min(windowPos[1], height - GRAB_H - wh));
        windowPos[0] = wx;
        windowPos[1] = wy;
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
        p.embed(this, wx, wy + GRAB_H - scroll, stack.size() > 1);
    }

    private int maxScroll() {
        BaseScreen p = pane();
        return p == null ? 0 : Math.max(0, p.paneHeight() - wh);
    }

    private Rect closeButton() {
        return new Rect(wx + WIN_W - GRAB_H - 2, wy + 1, GRAB_H, GRAB_H - 2);
    }

    private boolean inWindow(double mx, double my) {
        return pane() != null && mx >= wx && mx < wx + WIN_W && my >= wy && my < wy + GRAB_H + wh;
    }

    private boolean inPaneArea(double mx, double my) {
        return pane() != null && mx >= wx && mx < wx + WIN_W && my >= wy + GRAB_H && my < wy + GRAB_H + wh;
    }

    // ---------------------------------------------------------------- settings window

    private void openWindow(int index) {
        if (windowFor == index && stack.size() == 1) return;
        BaseScreen p = rootPanes[index];
        if (p == null) {
            if (index == modules.size()) {
                p = new GeneralSettingsScreen(this, root, store);
            } else {
                Screen s = modules.get(index).createSettingsScreen(this);
                if (!(s instanceof BaseScreen b)) throw new IllegalStateException(modules.get(index).name().getString() + " pane");
                p = b;
            }
            rootPanes[index] = p;
        }
        stack.clear();
        stack.push(p);
        windowFor = index;
        scroll = 0;
        windowOpenedAt = Util.getMeasuringTimeMs();
        windowShownAt = windowOpenedAt;
        closing = null;
        layoutWindow();
        UiFx.open();
    }

    /** Right-click on a row: open that row's settings, or close them when they are already shown. */
    private void toggleWindow(int index) {
        if (windowFor == index) closeWindow();
        else openWindow(index);
    }

    private void closeWindow() {
        store.save(root);
        BaseScreen p = pane();
        if (p != null) {
            closing = new Closing(p, wx, wy, wh, windowAccent(), windowTitle(), Util.getMeasuringTimeMs());
            UiFx.close();
        }
        stack.clear();
        windowFor = -1;
        dragWindow = false;
    }

    /** Title-bar label: the category (the pane below shows the module name in its own header). */
    private String windowTitle() {
        if (windowFor < 0) return "";
        if (windowFor == modules.size()) return Text.translatable("bimbimbambam.gui.category.client").getString();
        return Text.translatable(modules.get(windowFor).category().translationKey()).getString();
    }

    @Override
    public void openPane(BaseScreen p) {
        UiFx.page();
        stack.push(p);
        scroll = 0;
        windowOpenedAt = Util.getMeasuringTimeMs();
        layoutWindow();
    }

    @Override
    public void closePane() {
        if (stack.size() > 1) {
            UiFx.page();
            stack.pop();
            scroll = 0;
            windowOpenedAt = Util.getMeasuringTimeMs();
            layoutWindow();
        } else {
            closeWindow();
        }
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        store.save(root);
        if (client != null) client.setScreen(null);
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        BaseScreen p = pane();
        if (p != null && p.paneKey(key)) return true;
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (p != null) closePane();
            else close();
            return true;
        }
        if (key == root.menuKey && Util.getMeasuringTimeMs() - openedAt > CLOSE_GUARD_MS) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        int button = click.button();
        boolean left = button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
        boolean right = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
        BaseScreen p = pane();

        // A pending key bind takes any click (it cancels the bind).
        if (p != null && p.isListening()) return p.paneClick(mx, my, button);

        if (p != null && inWindow(mx, my)) {
            if (my < wy + GRAB_H) {
                if (left && closeButton().contains(mx, my)) closeWindow();
                else if (left) startDrag(null, mx, my);
                return true;
            }
            p.paneClick(mx, my, button);
            return true; // the window swallows clicks so panels behind it are not hit
        }

        for (int k = panels.size() - 1; k >= 0; k--) {
            Panel panel = panels.get(k);
            if (!panel.bounds().contains(mx, my)) continue;
            bringToFront(panel);
            if (panel.header().contains(mx, my)) {
                if (right || (left && panel.chevron().contains(mx, my))) toggleFold(panel);
                else if (left) startDrag(panel, mx, my);
                return true;
            }
            if (panel.folded()) return true;
            for (int i = 0; i < panel.rows(); i++) {
                if (!panel.row(i).contains(mx, my)) continue;
                if (panel.category == null) {
                    if (i == 0 && (left || right)) toggleWindow(modules.size());
                    else if (i == 1 && (left || right) && client != null) {
                        store.save(root);
                        client.setScreen(new HudEditorScreen(this, root, store));
                    }
                } else {
                    int index = panel.modules.get(i);
                    if (left) {
                        Module m = modules.get(index);
                        m.setEnabled(!m.isEnabled());
                        onToggled(panel, i, index, m.isEnabled());
                    } else if (right) {
                        toggleWindow(index);
                    }
                }
                return true;
            }
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        BaseScreen p = pane();
        if (p != null && inPaneArea(mx, my)) {
            if (p.paneScroll(mx, my, vertical)) return true;
            if (maxScroll() > 0 && vertical != 0) {
                scroll -= (int) Math.signum(vertical) * SCROLL_STEP;
                layoutWindow();
            }
            return true;
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    /** Sound, ripple and (when turned on) a little burst of hearts and sparkles from the switch. */
    private void onToggled(Panel panel, int row, int index, boolean on) {
        long now = Util.getMeasuringTimeMs();
        popAt[index] = now;
        onV[index] += on ? 2.5f : -2.5f; // a flick so the knob overshoots a touch
        UiFx.toggle(on);
        if (!on) return;
        Rect r = panel.rowPill(row, 0);
        float cx = r.x() + r.w() - 6 - SWITCH_W / 2f;
        float cy = r.y() + r.h() / 2f;
        int accent = panel.accent();
        String[] glyphs = {"✦", "♥", "✧", "♥", "✦", "·"};
        for (int k = 0; k < glyphs.length; k++) {
            double ang = -Math.PI / 2 + (k - (glyphs.length - 1) / 2.0) * 0.48 + (Math.random() - 0.5) * 0.25;
            float speed = 55f + (float) Math.random() * 35f;
            int rgb = k % 2 == 1 ? 0xFF9EC8 : (k == 4 ? ACCENT_2 : accent);
            particles.add(new Particle(cx, cy, (float) Math.cos(ang) * speed, (float) Math.sin(ang) * speed, now,
                    glyphs[k], rgb));
        }
    }

    private void drawParticles(DrawContext ctx, long now) {
        particles.removeIf(p -> now - p.born() > PARTICLE_MS);
        for (Particle p : particles) {
            float t = (now - p.born()) / 1000f;
            float life = (now - p.born()) / (float) PARTICLE_MS;
            float x = p.x() + p.vx() * t;
            float y = p.y() + p.vy() * t + 140f * t * t; // gentle gravity
            float a = life < 0.6f ? 1f : 1f - (life - 0.6f) / 0.4f;
            float scale = 0.6f + 0.5f * UiFx.backOut(Math.min(1f, life * 4f)) - 0.3f * life;
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(x, y);
            ctx.getMatrices().scale(scale, scale);
            int gw = textRenderer.getWidth(p.glyph());
            ctx.drawText(textRenderer, Text.literal(p.glyph()), -gw / 2, -4, argb(p.rgb(), a), false);
            ctx.getMatrices().popMatrix();
        }
    }

    private void toggleFold(Panel panel) {
        if (!FOLDED.remove(panel.id)) FOLDED.add(panel.id);
    }

    private void bringToFront(Panel panel) {
        panels.remove(panel);
        panels.add(panel);
    }

    /** @param panel the panel to drag, or null for the settings window */
    private void startDrag(Panel panel, double mx, double my) {
        dragPanel = panel;
        dragWindow = panel == null;
        int ox = panel == null ? wx : panel.x;
        int oy = panel == null ? wy : panel.y;
        dragOffX = (int) mx - ox;
        dragOffY = (int) my - oy;
    }

    /**
     * Dragging follows the cursor while the left button is physically held; polled each frame so no
     * drag/release callbacks are needed.
     */
    private void updateDrag(int mx, int my) {
        if (dragPanel == null && !dragWindow) return;
        boolean held = client != null
                && GLFW.glfwGetMouseButton(client.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (!held) {
            dragPanel = null;
            dragWindow = false;
            return;
        }
        if (dragPanel != null) {
            dragPanel.x = mx - dragOffX;
            dragPanel.y = my - dragOffY;
            clampPanel(dragPanel);
        } else if (windowPos != null && pane() != null) {
            windowPos[0] = mx - dragOffX;
            windowPos[1] = my - dragOffY;
            layoutWindow();
        }
    }

    // ---------------------------------------------------------------- render

    /** Replaces vanilla's dark texture with a soft gradient; the background blur is kept. */
    @Override
    protected void renderDarkening(DrawContext ctx) {
        float fade = easeOut(Math.min(1f, (Util.getMeasuringTimeMs() - openedAt) / (float) FADE_MS));
        ctx.fillGradient(0, 0, width, height, argb(0x07080D, 0.30f * fade), argb(0x0C0A1A, 0.62f * fade));
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        Ui.smoothFont = root.smoothFont;
        long now = Util.getMeasuringTimeMs();
        float fade = easeOut(Math.min(1f, (now - openedAt) / (float) FADE_MS));
        float dtMs = Math.min(100f, now - lastFrameMs);
        lastFrameMs = now;
        updateDrag(mouseX, mouseY);

        boolean overWindow = inWindow(mouseX, mouseY);
        Panel top = overWindow ? null : topPanelAt(mouseX, mouseY);

        // Row under the cursor (topmost panel only) drives hover and the description line.
        int hoveredModule = -1;
        int hoveredClient = -1;
        if (top != null && !top.folded()) {
            for (int i = 0; i < top.rows(); i++) {
                if (!top.row(i).contains(mouseX, mouseY)) continue;
                if (top.category == null) hoveredClient = i;
                else hoveredModule = top.modules.get(i);
            }
        }
        for (int i = 0; i < onT.length; i++) {
            float[] sp = UiFx.spring(onT[i], onV[i], modules.get(i).isEnabled() ? 1f : 0f, dtMs);
            onT[i] = sp[0];
            onV[i] = sp[1];
            hoverT[i] = approach(hoverT[i], i == hoveredModule ? 1f : 0f, dtMs);
        }

        drawBrand(ctx, fade);
        for (Panel panel : panels) {
            panel.openT = approach(panel.openT, panel.folded() ? 0f : 1f, dtMs);
            float t = easeOut(clamp01((now - openedAt - panel.order * STAGGER_MS) / (float) FADE_MS));
            boolean isTop = panel == top;
            drawPanel(ctx, t, Math.round((1f - t) * 10f), panel, isTop ? mouseX : -1, isTop ? mouseY : -1);
        }

        drawParticles(ctx, now);
        drawStatusLine(ctx, fade, hoveredModule, hoveredClient); // under the settings window

        if (closing != null) {
            float k = (now - closing.at()) / (float) WIN_CLOSE_MS;
            if (k >= 1f || (pane() != null && pane() == closing.pane())) {
                closing = null;
            } else {
                float e = easeOut(k);
                drawWindow(ctx, fade * (1f - e), -1, -1, 0f, now, closing.pane(), closing.x(), closing.y(), closing.h(),
                        closing.accent(), closing.title(), 1f - 0.08f * e, false);
            }
        }
        if (pane() != null) {
            float k = (now - windowShownAt) / (float) WIN_POP_MS;
            float scale = 0.86f + 0.14f * UiFx.backOut(k);
            float appear = easeOut(Math.min(1f, k * 1.8f));
            drawWindow(ctx, fade * appear, mouseX, mouseY, dtMs, now, pane(), wx, wy, wh, windowAccent(), windowTitle(),
                    scale, true);
        }

        super.render(ctx, mouseX, mouseY, delta);
    }

    private Panel topPanelAt(int mx, int my) {
        for (int k = panels.size() - 1; k >= 0; k--) if (panels.get(k).bounds().contains(mx, my)) return panels.get(k);
        return null;
    }

    /** Mod name centered above the panels (violet → cyan), version beside it. */
    private void drawBrand(DrawContext ctx, float fade) {
        Text brand = Text.literal("bimbimbambam").formatted(Formatting.BOLD);
        int w = glyphRunWidth(textRenderer, brand);
        int vw = version.isEmpty() ? 0 : width(textRenderer, version) + 5;
        int x = (width - w - vw) / 2;
        gradientText(ctx, textRenderer, brand, x, BRAND_Y, ACCENT, ACCENT_2, fade);
        if (vw > 0) ctx.drawText(textRenderer, f(version), x + w + 5, BRAND_Y, argb(SUBTEXT, 0.75f * fade), false);
        hGradient(ctx, x + w / 4, BRAND_Y + 12, w / 2, 1, ACCENT, ACCENT_2, 0.45f * fade);
    }

    /** Solid 5px triangle: pointing down when open, right when folded. */
    private static void chevron(DrawContext ctx, int cx, int cy, boolean folded, int color) {
        for (int i = 0; i < 3; i++) {
            int half = 2 - i;
            if (folded) ctx.fill(cx - 1 + i, cy - half, cx + i, cy + half + 1, color);
            else ctx.fill(cx - half, cy - 1 + i, cx + half + 1, cy + i, color);
        }
    }

    /** Category dot with a soft halo, centered on (cx, cy). */
    private static void dot(DrawContext ctx, int cx, int cy, int rgb, float fade) {
        roundRect(ctx, cx - 5, cy - 5, 10, 10, 5, argb(rgb, 0.20f * fade));
        roundRect(ctx, cx - 3, cy - 3, 6, 6, 3, argb(rgb, fade));
    }

    /** Pill-shaped on/off indicator; {@code t} is the animated state, 0 off .. 1 on. */
    /** {@code vel} (spring velocity) stretches the knob while it travels, jelly-like. */
    private static void miniSwitch(DrawContext ctx, int x, int y, float t, float vel, int accent, float fade) {
        float c = clamp01(t);
        roundRect(ctx, x, y, SWITCH_W, SWITCH_H, SWITCH_H / 2, argb(lerpRgb(TRACK_OFF, accent, c), fade));
        int knob = SWITCH_H - 2;
        int stretch = Math.min(4, Math.round(Math.abs(vel) * 0.45f));
        int kw = knob + stretch;
        int kx = x + 1 + Math.round(t * (SWITCH_W - knob - 2)) - (vel < 0 ? 0 : stretch / 2);
        kx = Math.max(x + 1, Math.min(kx, x + SWITCH_W - 1 - kw));
        roundRect(ctx, kx, y + 1, kw, knob, knob / 2, argb(lerpRgb(0xA9ACBD, 0xFFFFFF, c), fade));
    }

    /** Title-bar wash: the accent tint fades out to the right. */
    private static void titleWash(DrawContext ctx, int x, int y, int w, int h, int r, int accent, boolean roundBottom, float fade) {
        roundRectHGradient(ctx, x, y, w, h, r, argb(lerpRgb(SIDEBAR, accent, 0.24f), 0.98f * fade),
                argb(SIDEBAR, 0.98f * fade), true, roundBottom);
    }

    private void drawPanel(DrawContext ctx, float fade, int dy, Panel panel, int mx, int my) {
        if (fade <= 0.01f) return;
        int x = panel.x, y = panel.y + dy;
        int h = panel.drawnHeight();
        int accent = panel.accent();
        boolean bodyShown = h > HEAD_H;

        shadow(ctx, x, y, PANEL_W, h, 0.9f * fade);
        roundRect(ctx, x - 1, y - 1, PANEL_W + 2, h + 2, RADIUS + 1, argb(SURFACE, 0.07f * fade));
        roundRect(ctx, x, y, PANEL_W, h, RADIUS, argb(PANEL, fade)); // opaque: overlapping panels must not bleed

        // Header
        titleWash(ctx, x, y, PANEL_W, HEAD_H, RADIUS, accent, !bodyShown, fade);
        if (bodyShown) ctx.fill(x + 6, y + HEAD_H - 1, x + PANEL_W - 6, y + HEAD_H, argb(SURFACE, 0.06f * fade));
        int cy = y + HEAD_H / 2;
        int ty = y + (HEAD_H - 8) / 2 + 1;
        dot(ctx, x + 11, cy, accent, fade);
        String label = panel.category == null
                ? Text.translatable("bimbimbambam.gui.category.client").getString()
                : Text.translatable(panel.category.translationKey()).getString();
        ctx.drawText(textRenderer, f(Text.literal(label).formatted(Formatting.BOLD)), x + 21, ty, argb(TEXT, fade), false);

        Rect chev = panel.chevron();
        boolean chevHover = chev.contains(mx, my);
        if (chevHover) roundRect(ctx, chev.x(), chev.y() + dy, chev.w(), chev.h(), 3, argb(SURFACE, 0.08f * fade));
        chevron(ctx, chev.x() + chev.w() / 2, cy, panel.folded(), argb(chevHover ? TEXT : SUBTEXT, fade));

        String chip;
        boolean lit;
        if (panel.category != null) {
            int on = 0;
            for (int index : panel.modules) if (modules.get(index).isEnabled()) on++;
            chip = on + "/" + panel.modules.size();
            lit = on > 0;
        } else {
            chip = "";
            lit = false;
        }
        if (!chip.isEmpty()) {
            int cw = width(textRenderer, chip) + 8;
            int cx = chev.x() - 3 - cw;
            roundRect(ctx, cx, cy - 6, cw, 12, 6, argb(lit ? GOOD : SURFACE, (lit ? 0.16f : 0.06f) * fade));
            ctx.drawText(textRenderer, f(chip), cx + 4, ty, argb(lit ? GOOD : SUBTEXT, (lit ? 1f : 0.8f) * fade), false);
        }

        if (!bodyShown) return;

        // Rows, clipped to the folding body.
        ctx.enableScissor(x, y + HEAD_H, x + PANEL_W, y + h);
        for (int i = 0; i < panel.rows(); i++) {
            Rect r = panel.rowPill(i, dy);
            boolean hover = !panel.folded() && panel.row(i).contains(mx, my);
            int textY = r.y() + (r.h() - 8) / 2 + 1;

            if (panel.category == null) {
                boolean open = i == 0 && windowFor == modules.size();
                if (hover || open) roundRect(ctx, r.x(), r.y(), r.w(), r.h(), 4, argb(SURFACE, (open ? 0.08f : 0.055f) * fade));
                String general = Text.translatable(i == 0 ? "bimbimbambam.gui.section.general" : "bimbimbambam.gui.hud_edit").getString();
                ctx.drawText(textRenderer, f(general), r.x() + 8, textY, argb(open || hover ? TEXT : SUBTEXT, fade), false);
                String arrow = "›";
                ctx.drawText(textRenderer, f(arrow), r.x() + r.w() - 8 - width(textRenderer, arrow), textY,
                        argb(open ? ACCENT : SUBTEXT, fade), false);
                continue;
            }

            int index = panel.modules.get(i);
            float tRaw = onT[index], t = clamp01(tRaw), ht = hoverT[index];
            boolean open = windowFor == index;

            if (t > 0.01f) {
                roundRectHGradient(ctx, r.x(), r.y(), r.w(), r.h(), 4, argb(accent, 0.24f * t * fade),
                        argb(accent, 0.04f * t * fade), true, true);
            }
            if (ht > 0.01f) roundRect(ctx, r.x(), r.y(), r.w(), r.h(), 4, argb(SURFACE, 0.06f * ht * fade));
            if (open) roundRect(ctx, r.x(), r.y(), r.w(), r.h(), 4, argb(ACCENT, 0.10f * fade));
            int barH = Math.round((r.h() - 6) * t);
            if (barH > 0) roundRect(ctx, r.x(), r.y() + (r.h() - barH) / 2, 2, barH, 1, argb(accent, fade));

            int nameX = r.x() + 8 + Math.round(ht * 2f);
            int color = lerpRgb(SUBTEXT, TEXT, Math.max(t, ht * 0.7f));
            String name = trim(textRenderer, modules.get(index).name().getString(), r.w() - SWITCH_W - 26);
            ctx.drawText(textRenderer, f(name), nameX, textY, argb(color, fade), false);

            int sx = r.x() + r.w() - 6 - SWITCH_W;
            long popAge = Util.getMeasuringTimeMs() - popAt[index];
            if (popAt[index] != 0 && popAge < POP_MS) {
                float p = popAge / (float) POP_MS;
                float e = easeOut(p);
                int rgb = modules.get(index).isEnabled() ? accent : SUBTEXT;
                roundRect(ctx, r.x(), r.y(), r.w(), r.h(), 4, argb(rgb, 0.10f * (1f - p) * fade));
                int rad = Math.round(4 + 30 * e);
                int ccx = sx + SWITCH_W / 2, ccy = r.y() + r.h() / 2;
                roundRect(ctx, ccx - rad, ccy - rad, rad * 2, rad * 2, rad, argb(rgb, 0.22f * (1f - p) * fade));
            }
            miniSwitch(ctx, sx, r.y() + (r.h() - SWITCH_H) / 2, tRaw, onV[index], accent, fade);
            if (open) roundRect(ctx, sx - 7, r.y() + r.h() / 2 - 2, 4, 4, 2, argb(ACCENT, fade));
        }
        ctx.disableScissor();
    }

    private int windowAccent() {
        return windowFor >= 0 && windowFor < modules.size() ? modules.get(windowFor).category().color : ACCENT;
    }

    /**
     * Draws a settings window. {@code scale} pops it in / shrinks it out around its centre; {@code live}
     * is false for the closing copy (no scrollbar, no hover).
     */
    private void drawWindow(DrawContext ctx, float fade, int mx, int my, float dtMs, long now, BaseScreen p,
                            int wx, int wy, int wh, int accent, String title, float scale, boolean live) {
        if (fade <= 0.01f) return;
        float winFade = fade * (live ? easeOut(Math.min(1f, (now - windowOpenedAt) / (float) WIN_FADE_MS)) : 1f);
        int totalH = GRAB_H + wh;
        ctx.getMatrices().pushMatrix();
        float pcx = wx + WIN_W / 2f, pcy = wy + totalH / 2f;
        ctx.getMatrices().translate(pcx, pcy);
        ctx.getMatrices().scale(scale, scale);
        ctx.getMatrices().translate(-pcx, -pcy);

        shadow(ctx, wx, wy, WIN_W, totalH, fade);
        roundRect(ctx, wx - 1, wy - 1, WIN_W + 2, totalH + 2, WIN_RADIUS + 1, argb(SURFACE, 0.08f * fade));
        roundRect(ctx, wx, wy, WIN_W, totalH, WIN_RADIUS, argb(PANEL, fade)); // opaque: panels behind must not bleed

        // Title bar: dot, module name, close button.
        titleWash(ctx, wx, wy, WIN_W, GRAB_H, WIN_RADIUS, accent, false, fade);
        ctx.fill(wx + 6, wy + GRAB_H - 1, wx + WIN_W - 6, wy + GRAB_H, argb(SURFACE, 0.06f * fade));
        dot(ctx, wx + 11, wy + GRAB_H / 2, accent, fade);
        ctx.drawText(textRenderer, f(title), wx + 21, wy + (GRAB_H - 8) / 2 + 1, argb(SUBTEXT, fade), false);
        Rect x = new Rect(wx + WIN_W - GRAB_H - 2, wy + 1, GRAB_H, GRAB_H - 2);
        boolean xHover = live && x.contains(mx, my);
        if (xHover) roundRect(ctx, x.x() + 1, x.y() + 1, x.w() - 2, x.h() - 2, 4, argb(WARN, 0.28f * fade));
        ctx.drawText(textRenderer, f("✕"), x.x() + (x.w() - width(textRenderer, "✕")) / 2, wy + (GRAB_H - 8) / 2 + 1,
                argb(xHover ? TEXT : SUBTEXT, fade), false);

        boolean inside = live && inPaneArea(mx, my);
        ctx.enableScissor(wx, wy + GRAB_H, wx + WIN_W, wy + GRAB_H + wh);
        p.renderPane(ctx, inside ? mx : -1, inside ? my : -1, winFade, dtMs);
        ctx.disableScissor();

        int max = live ? maxScroll() : 0;
        if (max > 0) {
            int trackH = wh - 16;
            int thumbH = Math.max(18, trackH * wh / (wh + max));
            int thumbY = wy + GRAB_H + 8 + Math.round((trackH - thumbH) * (scroll / (float) max));
            int sx = wx + WIN_W - 5;
            roundRect(ctx, sx, wy + GRAB_H + 8, 2, trackH, 1, argb(SURFACE, 0.05f * fade));
            roundRect(ctx, sx, thumbY, 2, thumbH, 1, argb(ACCENT, 0.7f * fade));
        }
        ctx.getMatrices().popMatrix();
    }

    /** Bottom pill: hovered module's name and description, otherwise the controls hint. */
    private void drawStatusLine(DrawContext ctx, float fade, int hoveredModule, int hoveredClient) {
        String title = null;
        String body;
        int dotColor = -1;
        if (hoveredModule >= 0) {
            Module m = modules.get(hoveredModule);
            title = m.name().getString();
            body = m.description().getString();
            dotColor = m.category().color;
        } else if (hoveredClient >= 0) {
            body = Text.translatable(hoveredClient == 0 ? "bimbimbambam.gui.section.general" : "bimbimbambam.gui.hud_edit.desc").getString();
            dotColor = ACCENT;
        } else {
            body = Text.translatable("bimbimbambam.gui.click.hint").getString();
        }

        int lead = dotColor >= 0 ? 12 : 0;
        int titleW = title == null ? 0 : width(textRenderer, Text.literal(title).formatted(Formatting.BOLD)) + 8;
        int maxBody = width - 2 * MARGIN - 20 - lead - titleW;
        if (width(textRenderer, body) > maxBody) body = trim(textRenderer, body, maxBody - width(textRenderer, "…")) + "…";
        int w = lead + titleW + width(textRenderer, body) + 20;
        int x = (width - w) / 2, y = height - 24;

        roundRect(ctx, x - 1, y - 1, w + 2, 18, 7, argb(SURFACE, 0.07f * fade));
        roundRect(ctx, x, y, w, 16, 6, argb(PANEL, 0.92f * fade));
        int tx = x + 10;
        if (dotColor >= 0) {
            roundRect(ctx, tx, y + 6, 4, 4, 2, argb(dotColor, fade));
            tx += lead;
        }
        if (title != null) {
            ctx.drawText(textRenderer, f(Text.literal(title).formatted(Formatting.BOLD)), tx, y + 5, argb(TEXT, fade), false);
            tx += titleW;
        }
        ctx.drawText(textRenderer, f(body), tx, y + 5, argb(title == null && dotColor < 0 ? SUBTEXT : lerpRgb(SUBTEXT, TEXT, 0.4f), fade), false);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static float approach(float current, float target, float dtMs) {
        return current + (target - current) * Math.min(1f, dtMs / 70f);
    }
}
