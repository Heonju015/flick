package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayDeque;
import java.util.ArrayList;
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
import net.minecraft.util.Util;

/**
 * Click GUI: one draggable panel per {@link Category}, plus a Client panel for general settings.
 *
 * <ul>
 *   <li>Left-click a module: on/off. Right-click: open its settings window.</li>
 *   <li>Drag a panel by its header; click the chevron (or right-click the header) to fold it.</li>
 *   <li>The settings window hosts the module's existing {@link BaseScreen} pane; drag it by its top bar.</li>
 * </ul>
 *
 * Panel positions, folds and the window position live for the game session. ESC backs out of a
 * sub-pane, then closes the settings window, then the GUI; the menu key closes. Settings are saved on close.
 */
public final class ClickGuiScreen extends Screen implements BaseScreen.PaneHost {
    private static final int PANEL_W = 116;
    private static final int HEAD_H = 20;
    private static final int ROW_H = 17;
    private static final int GAP = 10;
    private static final int TOP = 24;
    private static final int GRAB_H = 16;
    private static final int WIN_W = BaseScreen.PANEL_W;
    private static final int MARGIN = 8;
    private static final long FADE_MS = 180;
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
        final List<Integer> modules = new ArrayList<>();
        int x, y;

        Panel(String id, Category category) {
            this.id = id;
            this.category = category;
        }

        boolean folded() {
            return FOLDED.contains(id);
        }

        int rows() {
            return category == null ? 1 : modules.size();
        }

        int height() {
            return HEAD_H + (folded() ? 0 : rows() * ROW_H + 4);
        }

        Rect header() {
            return new Rect(x, y, PANEL_W, HEAD_H);
        }

        Rect chevron() {
            return new Rect(x + PANEL_W - 16, y + 3, 14, HEAD_H - 6);
        }

        Rect row(int i) {
            return new Rect(x + 3, y + HEAD_H + 2 + i * ROW_H, PANEL_W - 6, ROW_H);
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
        for (int i = 0; i < onT.length; i++) onT[i] = this.modules.get(i).isEnabled() ? 1f : 0f;
        this.rootPanes = new BaseScreen[this.modules.size() + 1];
        this.version = FabricLoader.getInstance().getModContainer("bimbimbambam")
                .map(c -> "v" + c.getMetadata().getVersion().getFriendlyString()).orElse("");

        for (Category c : Category.values()) {
            Panel p = new Panel(c.name(), c);
            for (int i = 0; i < this.modules.size(); i++) if (this.modules.get(i).category() == c) p.modules.add(i);
            if (!p.modules.isEmpty()) panels.add(p);
        }
        panels.add(new Panel(CLIENT_PANEL, null));
    }

    private BaseScreen pane() {
        return stack.peek();
    }

    // ---------------------------------------------------------------- layout

    @Override
    protected void init() {
        int total = panels.size() * PANEL_W + (panels.size() - 1) * GAP;
        int x = Math.max(MARGIN, (width - total) / 2);
        for (Panel p : panels) {
            int[] saved = POSITIONS.get(p.id);
            if (saved != null) {
                p.x = saved[0];
                p.y = saved[1];
            } else {
                p.x = x;
                p.y = TOP;
            }
            x += PANEL_W + GAP;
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
            int x = right + GAP + WIN_W <= width - MARGIN ? right + GAP : (width - WIN_W) / 2;
            windowPos = new int[] {x, TOP};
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

    private Rect grabBar() {
        return new Rect(wx, wy, WIN_W, GRAB_H);
    }

    private Rect closeButton() {
        return new Rect(wx + WIN_W - GRAB_H, wy, GRAB_H, GRAB_H);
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
        layoutWindow();
    }

    private void closeWindow() {
        store.save(root);
        stack.clear();
        windowFor = -1;
        dragWindow = false;
    }

    private String windowTitle() {
        if (windowFor < 0) return "";
        if (windowFor == modules.size()) return Text.translatable("bimbimbambam.gui.section.general").getString();
        return modules.get(windowFor).name().getString();
    }

    @Override
    public void openPane(BaseScreen p) {
        stack.push(p);
        scroll = 0;
        windowOpenedAt = Util.getMeasuringTimeMs();
        layoutWindow();
    }

    @Override
    public void closePane() {
        if (stack.size() > 1) {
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
                    if (left || right) openWindow(modules.size());
                } else {
                    int index = panel.modules.get(i);
                    if (left) {
                        Module m = modules.get(index);
                        m.setEnabled(!m.isEnabled());
                    } else if (right) {
                        openWindow(index);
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

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        Ui.smoothFont = root.smoothFont;
        long now = Util.getMeasuringTimeMs();
        float fade = easeOut(Math.min(1f, (now - openedAt) / (float) FADE_MS));
        float dtMs = Math.min(100f, now - lastFrameMs);
        lastFrameMs = now;
        updateDrag(mouseX, mouseY);
        for (int i = 0; i < onT.length; i++) onT[i] = approach(onT[i], modules.get(i).isEnabled() ? 1f : 0f, dtMs);

        boolean overWindow = inWindow(mouseX, mouseY);
        int pmx = overWindow ? -1 : mouseX, pmy = overWindow ? -1 : mouseY;

        // Hovered panel row under the cursor (topmost panel wins) for the description line.
        int hoveredModule = -1;
        boolean hoveredGeneral = false;
        for (int k = panels.size() - 1; k >= 0 && !overWindow; k--) {
            Panel panel = panels.get(k);
            if (!panel.bounds().contains(mouseX, mouseY)) continue;
            if (!panel.folded()) {
                for (int i = 0; i < panel.rows(); i++) {
                    if (!panel.row(i).contains(mouseX, mouseY)) continue;
                    if (panel.category == null) hoveredGeneral = true;
                    else hoveredModule = panel.modules.get(i);
                }
            }
            break;
        }

        int slide = Math.round((1f - fade) * 8f);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(0f, -slide);
        for (Panel panel : panels) {
            // Only the topmost panel under the cursor shows hover.
            boolean top = topPanelAt(mouseX, mouseY) == panel;
            drawPanel(ctx, fade, panel, top ? pmx : -1, top ? pmy : -1);
        }
        ctx.getMatrices().popMatrix();

        if (pane() != null) drawWindow(ctx, fade, mouseX, mouseY, dtMs, now);

        drawStatusLine(ctx, fade, hoveredModule, hoveredGeneral);
        super.render(ctx, mouseX, mouseY, delta);
    }

    private Panel topPanelAt(int mx, int my) {
        for (int k = panels.size() - 1; k >= 0; k--) if (panels.get(k).bounds().contains(mx, my)) return panels.get(k);
        return null;
    }

    private void drawPanel(DrawContext ctx, float fade, Panel panel, int mx, int my) {
        int h = panel.height();
        int accent = panel.category == null ? ACCENT : panel.category.color;
        shadow(ctx, panel.x, panel.y, PANEL_W, h, 0.8f * fade);
        roundRect(ctx, panel.x - 1, panel.y - 1, PANEL_W + 2, h + 2, 5, argb(SURFACE, 0.08f * fade));
        roundRect(ctx, panel.x, panel.y, PANEL_W, h, 4, argb(PANEL, 0.96f * fade));

        // Header
        Rect head = panel.header();
        roundRect(ctx, head.x(), head.y(), head.w(), head.h(), 4, argb(SIDEBAR, 0.98f * fade));
        if (!panel.folded()) ctx.fill(head.x(), head.y() + head.h() - 4, head.x() + head.w(), head.y() + head.h(), argb(SIDEBAR, 0.98f * fade));
        hGradient(ctx, head.x() + 4, head.y(), head.w() - 8, 2, accent, lerpRgb(accent, ACCENT_2, 0.5f), fade);

        int ty = head.y() + (HEAD_H - 8) / 2 + 1;
        String label = panel.category == null
                ? Text.translatable("bimbimbambam.gui.category.client").getString()
                : Text.translatable(panel.category.translationKey()).getString();
        ctx.drawText(textRenderer, f(Text.literal(label).formatted(net.minecraft.util.Formatting.BOLD)), head.x() + 8, ty,
                argb(TEXT, fade), false);

        Rect chev = panel.chevron();
        boolean chevHover = chev.contains(mx, my);
        String chevron = panel.folded() ? "▸" : "▾";
        ctx.drawText(textRenderer, f(chevron), chev.x() + (chev.w() - width(textRenderer, chevron)) / 2, ty,
                argb(chevHover ? TEXT : SUBTEXT, fade), false);

        if (panel.category != null) {
            int on = 0;
            for (int index : panel.modules) if (modules.get(index).isEnabled()) on++;
            String count = on + "/" + panel.modules.size();
            ctx.drawText(textRenderer, f(count), chev.x() - 2 - width(textRenderer, count), ty,
                    argb(on > 0 ? GOOD : SUBTEXT, (on > 0 ? 0.9f : 0.6f) * fade), false);
        } else if (!version.isEmpty()) {
            ctx.drawText(textRenderer, f(version), chev.x() - 2 - width(textRenderer, version), ty,
                    argb(SUBTEXT, 0.6f * fade), false);
        }

        if (panel.folded()) return;

        for (int i = 0; i < panel.rows(); i++) {
            Rect r = panel.row(i);
            boolean hover = r.contains(mx, my);
            if (panel.category == null) {
                boolean open = windowFor == modules.size();
                if (hover || open) roundRect(ctx, r, argb(SURFACE, (open ? 0.08f : 0.05f) * fade));
                String general = "⚙ " + Text.translatable("bimbimbambam.gui.section.general").getString();
                ctx.drawText(textRenderer, f(general), r.x() + 6, r.y() + (ROW_H - 8) / 2, argb(open ? TEXT : SUBTEXT, fade), false);
                continue;
            }
            int index = panel.modules.get(i);
            float t = onT[index];
            if (t > 0.01f) hGradient(ctx, r.x(), r.y() + 1, r.w(), r.h() - 2, accent, ACCENT, 0.16f * t * fade);
            if (hover) roundRect(ctx, r, argb(SURFACE, 0.06f * fade));
            if (t > 0.01f) roundRect(ctx, r.x(), r.y() + 3, 2, r.h() - 6, 1, argb(accent, t * fade));

            boolean open = windowFor == index;
            int color = lerpRgb(SUBTEXT, TEXT, t);
            String name = trim(textRenderer, modules.get(index).name().getString(), r.w() - 20);
            ctx.drawText(textRenderer, f(name), r.x() + 7, r.y() + (ROW_H - 8) / 2, argb(color, fade), false);
            if (open || hover) {
                String gear = open ? "●" : "⋯";
                ctx.drawText(textRenderer, f(gear), r.x() + r.w() - 6 - width(textRenderer, gear), r.y() + (ROW_H - 8) / 2,
                        argb(open ? ACCENT : SUBTEXT, fade), false);
            }
        }
    }

    private void drawWindow(DrawContext ctx, float fade, int mx, int my, float dtMs, long now) {
        BaseScreen p = pane();
        float winFade = fade * easeOut(Math.min(1f, (now - windowOpenedAt) / (float) WIN_FADE_MS));
        int totalH = GRAB_H + wh;

        shadow(ctx, wx, wy, WIN_W, totalH, fade);
        roundRect(ctx, wx - 1, wy - 1, WIN_W + 2, totalH + 2, 7, argb(SURFACE, 0.09f * fade));
        roundRect(ctx, wx, wy, WIN_W, totalH, 6, argb(PANEL, 0.97f * fade));

        // Grab bar: title, close button.
        roundRect(ctx, wx, wy, WIN_W, GRAB_H, 6, argb(SIDEBAR, 0.98f * fade));
        ctx.fill(wx, wy + GRAB_H - 6, wx + WIN_W, wy + GRAB_H, argb(SIDEBAR, 0.98f * fade));
        int accent = windowFor >= 0 && windowFor < modules.size() ? modules.get(windowFor).category().color : ACCENT;
        roundRect(ctx, wx + 8, wy + GRAB_H / 2 - 2, 4, 4, 2, argb(accent, fade));
        ctx.drawText(textRenderer, f(windowTitle()), wx + 16, wy + (GRAB_H - 8) / 2, argb(SUBTEXT, fade), false);
        Rect x = closeButton();
        boolean xHover = x.contains(mx, my);
        if (xHover) roundRect(ctx, x.x() + 2, x.y() + 2, x.w() - 4, x.h() - 4, 3, argb(WARN, 0.25f * fade));
        ctx.drawText(textRenderer, f("✕"), x.x() + (x.w() - width(textRenderer, "✕")) / 2, x.y() + (GRAB_H - 8) / 2,
                argb(xHover ? TEXT : SUBTEXT, fade), false);

        boolean inside = inPaneArea(mx, my);
        ctx.enableScissor(wx, wy + GRAB_H, wx + WIN_W, wy + GRAB_H + wh);
        p.renderPane(ctx, inside ? mx : -1, inside ? my : -1, winFade, dtMs);
        ctx.disableScissor();

        int max = maxScroll();
        if (max > 0) {
            int trackH = wh - 16;
            int thumbH = Math.max(18, trackH * wh / (wh + max));
            int thumbY = wy + GRAB_H + 8 + Math.round((trackH - thumbH) * (scroll / (float) max));
            int sx = wx + WIN_W - 5;
            roundRect(ctx, sx, wy + GRAB_H + 8, 2, trackH, 1, argb(SURFACE, 0.05f * fade));
            roundRect(ctx, sx, thumbY, 2, thumbH, 1, argb(ACCENT, 0.7f * fade));
        }
    }

    /** Bottom line: hovered module's description, otherwise the controls hint. */
    private void drawStatusLine(DrawContext ctx, float fade, int hoveredModule, boolean hoveredGeneral) {
        String line;
        int color;
        if (hoveredModule >= 0) {
            Module m = modules.get(hoveredModule);
            line = m.name().getString() + "  ·  " + m.description().getString();
            color = TEXT;
        } else if (hoveredGeneral) {
            line = Text.translatable("bimbimbambam.gui.section.general").getString();
            color = TEXT;
        } else {
            line = Text.translatable("bimbimbambam.gui.click.hint").getString();
            color = SUBTEXT;
        }
        int maxW = width - 2 * MARGIN - 16;
        if (width(textRenderer, line) > maxW) line = trim(textRenderer, line, maxW - width(textRenderer, "…")) + "…";
        int w = width(textRenderer, line) + 16;
        int x = (width - w) / 2, y = height - 22;
        roundRect(ctx, x, y, w, 16, 4, argb(PANEL, 0.85f * fade));
        ctx.drawText(textRenderer, f(line), x + 8, y + 4, argb(color, fade), false);
    }

    private static float approach(float current, float target, float dtMs) {
        return current + (target - current) * Math.min(1f, dtMs / 70f);
    }
}
