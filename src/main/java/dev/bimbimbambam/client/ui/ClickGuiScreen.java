package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.module.Module;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Util;

/**
 * Click GUI: a dashboard window with a compact icon rail.
 * <ul>
 *   <li>Rail (left): one icon per category, General and HUD editor at the bottom; hover shows the name.</li>
 *   <li>Top bar: category title, count, and a search field (click it or Ctrl+F; searches all modules).</li>
 *   <li>Tiles: click = on/off; right-click or ⋯ = settings. Settings open inline as a column on the right
 *       and the tiles make room for it; click ✕, ESC, or the same tile's ⋯ again to close.</li>
 * </ul>
 * ESC: stop searching → close settings → close. The menu key closes. Settings save on close.
 */
public final class ClickGuiScreen extends Screen implements BaseScreen.PaneHost {
    private static final int RAIL_W = 52;
    private static final int TOP_H = 46;
    private static final int TILE_H = 44;
    private static final int TILE_MIN_W = 168;
    private static final int GAP = 8;
    private static final int PAD = 14;
    private static final int RADIUS = 14;
    private static final int ICON = 34;
    private static final int PANE_W = BaseScreen.PANEL_W;
    private static final int GRAB_H = 22;
    private static final int SW_W = 24, SW_H = 13;
    private static final long OPEN_MS = 240, CAT_MS = 220, STAGGER_MS = 18, CLOSE_GUARD_MS = 300, PARTICLE_MS = 700;

    private static Category lastCategory = Category.COMBAT;

    private final List<Module> modules;
    private final ModSettings root;
    private final SettingsStore store;
    private final String version;
    private final float[] onT, onV, hoverT;
    private final BaseScreen[] rootPanes;
    private final Deque<BaseScreen> stack = new ArrayDeque<>();
    private final float[] railHover = new float[Category.values().length + 3];

    private final long openedAt = Util.getMeasuringTimeMs();
    private long lastFrameMs = openedAt, catChangedAt = openedAt, pageAt;
    private Category category = lastCategory;
    private String search = "";
    private boolean searching;
    private int paneFor = -1;
    private float split, railSel = -1, scroll, scrollTarget, paneScroll;
    private int wx, wy, ww, wh;
    /** Menu size (General → 메뉴 크기); everything is laid out in a virtual screen of width / ms. */
    private float ms = 1f;
    private double requestedScale = -1;
    private int vw, vh;

    private record Particle(float x, float y, float vx, float vy, long born, String glyph, int rgb) {}

    private final List<Particle> particles = new ArrayList<>();

    public ClickGuiScreen(List<Module> modules, ModSettings root, SettingsStore store) {
        super(Text.literal("bimbimbambam"));
        this.modules = List.copyOf(modules);
        this.root = root;
        this.store = store;
        int n = this.modules.size();
        onT = new float[n];
        onV = new float[n];
        hoverT = new float[n];
        for (int i = 0; i < n; i++) onT[i] = this.modules.get(i).isEnabled() ? 1f : 0f;
        rootPanes = new BaseScreen[n + 2];
        version = FabricLoader.getInstance().getModContainer("bimbimbambam")
                .map(c -> "v" + c.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    private BaseScreen pane() {
        return stack.peek();
    }

    // ---------------------------------------------------------------- layout

    @Override
    protected void init() {
        // Snap the menu size so one GUI pixel is a whole number of screen pixels (crisp text).
        requestedScale = root.menuScale;
        double g = client != null ? client.getWindow().getScaleFactor() : 2;
        ms = (float) (Math.max(1, Math.round(g * root.menuScale)) / g);
        vw = Math.round(width / ms);
        vh = Math.round(height / ms);
        ww = Math.min(Math.round(vw * 0.86f), 720);  // leave some of the game visible around it
        wh = Math.min(Math.round(vh * 0.84f), 410);
        wx = (vw - ww) / 2;
        wy = (vh - wh) / 2;
        layoutPane();
    }

    private int mainX() {
        return wx + RAIL_W;
    }

    private int mainW() {
        return ww - RAIL_W;
    }

    /** Settings column fits beside the tiles; otherwise it covers them. */
    private boolean sideBySide() {
        return mainW() - PANE_W - GAP >= TILE_MIN_W + 2 * PAD;
    }

    private int paneX() {
        return wx + ww - PAD / 2 - PANE_W;
    }

    private int paneY() {
        return wy + TOP_H;
    }

    private int paneViewH() {
        BaseScreen p = pane();
        int max = wh - TOP_H - PAD / 2 - GRAB_H;
        return p == null ? max : Math.max(40, Math.min(p.paneHeight(), max));
    }

    private int paneMaxScroll() {
        BaseScreen p = pane();
        return p == null ? 0 : Math.max(0, p.paneHeight() - paneViewH());
    }

    /** Tile area width: shrinks (animated) while settings are open side by side. */
    private int gridW() {
        int full = mainW() - 2 * PAD;
        return sideBySide() ? Math.round(full - split * (PANE_W + GAP - PAD / 2f)) : full;
    }

    private int targetGridW() {
        int full = mainW() - 2 * PAD;
        return sideBySide() && pane() != null ? full - (PANE_W + GAP - PAD / 2) : full;
    }

    private int columns() {
        return Math.max(1, (targetGridW() + GAP) / (TILE_MIN_W + GAP));
    }

    private int tileW() {
        int cols = columns();
        return (gridW() - (cols - 1) * GAP) / cols;
    }

    private int gridTop() {
        return wy + TOP_H + 2;
    }

    private int gridBottom() {
        return wy + wh - PAD / 2;
    }

    private List<Integer> visible() {
        List<Integer> out = new ArrayList<>();
        String q = search.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < modules.size(); i++) {
            Module m = modules.get(i);
            if (q.isEmpty() ? m.category() == category
                    : m.name().getString().toLowerCase(Locale.ROOT).contains(q)
                    || m.description().getString().toLowerCase(Locale.ROOT).contains(q)) {
                out.add(i);
            }
        }
        return out;
    }

    private Rect tile(int slot) {
        int cols = columns(), tw = tileW();
        int x = mainX() + PAD + (slot % cols) * (tw + GAP);
        int y = gridTop() + (slot / cols) * (TILE_H + GAP) - Math.round(scroll);
        return new Rect(x, y, tw, TILE_H);
    }

    private Rect switchRect(Rect t) {
        return new Rect(t.x() + t.w() - 12 - SW_W, t.y() + (t.h() - SW_H) / 2, SW_W, SW_H);
    }

    private Rect moreRect(Rect t) {
        Rect s = switchRect(t);
        return new Rect(s.x() - 24, t.y() + (t.h() - 18) / 2, 18, 18);
    }

    private float maxScroll() {
        int rows = (visible().size() + columns() - 1) / columns();
        return Math.max(0, rows * (TILE_H + GAP) - GAP - (gridBottom() - gridTop()));
    }

    /** Rail slot: categories from the top, theme / General / HUD from the bottom; squeezes on short windows. */
    private Rect railItem(int i) {
        Category[] cats = Category.values();
        int total = cats.length + 3;
        int step = Math.min(ICON + 6, (wh - 44 - 8 - 8) / total); // 8 = gap kept between the two groups
        int size = Math.min(ICON, step - 3);
        int x = wx + (RAIL_W - size) / 2;
        if (i < cats.length) return new Rect(x, wy + 44 + i * step, size, size);
        int fromBottom = total - i; // 3 = theme, 2 = General, 1 = HUD
        return new Rect(x, wy + wh - 8 - fromBottom * step + (step - size), size, size);
    }

    private Rect searchRect() {
        int w = Math.max(120, Math.min(220, mainW() / 3));
        return new Rect(wx + ww - PAD - w, wy + 13, w, 20);
    }

    private void layoutPane() {
        BaseScreen p = pane();
        if (p == null) return;
        paneScroll = Math.max(0, Math.min(paneScroll, paneMaxScroll()));
        p.embed(this, paneX(), paneY() + GRAB_H - Math.round(paneScroll), stack.size() > 1);
    }

    private Rect paneCard() {
        return new Rect(paneX(), paneY(), PANE_W, GRAB_H + paneViewH());
    }

    private Rect paneClose() {
        return new Rect(paneX() + PANE_W - GRAB_H, paneY() + 2, GRAB_H - 4, GRAB_H - 4);
    }

    // ---------------------------------------------------------------- settings column

    private void openWindow(int index) {
        if (paneFor == index && stack.size() == 1) return;
        BaseScreen p = rootPanes[index];
        if (p == null) {
            if (index == modules.size()) {
                p = new GeneralSettingsScreen(this, root, store);
            } else if (index == modules.size() + 1) {
                p = new ThemeScreen(this, root, store);
            } else {
                Screen s = modules.get(index).createSettingsScreen(this);
                if (!(s instanceof BaseScreen b)) throw new IllegalStateException(modules.get(index).name().getString() + " pane");
                p = b;
            }
            rootPanes[index] = p;
        }
        stack.clear();
        stack.push(p);
        paneFor = index;
        paneScroll = 0;
        pageAt = Util.getMeasuringTimeMs();
        layoutPane();
        UiFx.open();
    }

    private void closeWindow() {
        store.save(root);
        if (pane() != null) UiFx.close();
        stack.clear();
        paneFor = -1;
    }

    private int paneAccent() {
        return paneFor >= 0 && paneFor < modules.size() ? modules.get(paneFor).category().color : ACCENT;
    }

    private String paneTitle() {
        if (paneFor < 0) return "";
        if (paneFor == modules.size()) return Text.translatable("bimbimbambam.gui.section.general").getString();
        if (paneFor == modules.size() + 1) return Text.translatable("bimbimbambam.gui.theme").getString();
        return Text.translatable(modules.get(paneFor).category().translationKey()).getString();
    }

    @Override
    public void openPane(BaseScreen p) {
        UiFx.page();
        stack.push(p);
        paneScroll = 0;
        pageAt = Util.getMeasuringTimeMs();
        layoutPane();
    }

    @Override
    public void closePane() {
        if (stack.size() > 1) {
            UiFx.page();
            stack.pop();
            paneScroll = 0;
            pageAt = Util.getMeasuringTimeMs();
            layoutPane();
        } else {
            closeWindow();
        }
    }

    // ---------------------------------------------------------------- lifecycle / input

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        store.save(root);
        lastCategory = category;
        if (client != null) client.setScreen(null);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        BaseScreen p = pane();
        if (p != null && p.paneKey(key)) return true;
        if (searching) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) {
                searching = false;
                if (key == GLFW.GLFW_KEY_ESCAPE) search = "";
            } else if (key == GLFW.GLFW_KEY_BACKSPACE && !search.isEmpty()) {
                search = search.substring(0, search.offsetByCodePoints(search.length(), -1));
                scrollTarget = 0;
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_F && (input.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
            searching = true;
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (!search.isEmpty()) search = "";
            else if (p != null) closePane();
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
    public boolean charTyped(CharInput input) {
        if (!searching || !input.isValidChar()) return super.charTyped(input);
        if (search.length() < 24) search += input.asString();
        scrollTarget = 0;
        return true;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x() / ms, my = click.y() / ms;
        int button = click.button();
        boolean left = button == GLFW.GLFW_MOUSE_BUTTON_LEFT, right = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
        BaseScreen p = pane();
        if (p != null && p.isListening()) return p.paneClick(mx, my, button);

        Category[] cats = Category.values();
        for (int i = 0; i < cats.length + 3; i++) {
            if (!railItem(i).contains(mx, my)) continue;
            if (i < cats.length) selectCategory(cats[i]);
            else if (i == cats.length || i == cats.length + 1) {
                int target = i == cats.length ? modules.size() + 1 : modules.size();
                if (paneFor == target) closeWindow();
                else openWindow(target);
            } else if (client != null) {
                store.save(root);
                client.setScreen(new HudEditorScreen(this, root, store));
            }
            return true;
        }

        if (p != null && paneCard().contains(mx, my)) {
            if (my < paneY() + GRAB_H) {
                if (left && paneClose().contains(mx, my)) closeWindow();
                return true;
            }
            p.paneClick(mx, my, button);
            return true;
        }
        if (p != null && !sideBySide() && mx >= mainX() && mx < wx + ww && my >= wy && my < wy + wh) {
            closeWindow(); // covering mode: click beside the card closes it
            return true;
        }

        if (searchRect().contains(mx, my)) {
            searching = true;
            return true;
        }
        searching = false;

        List<Integer> vis = visible();
        if (my >= gridTop() && my < gridBottom()) {
            for (int slot = 0; slot < vis.size(); slot++) {
                Rect t = tile(slot);
                if (!t.contains(mx, my)) continue;
                int index = vis.get(slot);
                if (right || (left && moreRect(t).contains(mx, my))) {
                    if (paneFor == index) closeWindow();
                    else openWindow(index);
                } else if (left) {
                    Module m = modules.get(index);
                    m.setEnabled(!m.isEnabled());
                    onToggled(t, index, m.isEnabled());
                }
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double rawX, double rawY, double horizontal, double vertical) {
        double mx = rawX / ms, my = rawY / ms;
        BaseScreen p = pane();
        if (p != null && paneCard().contains(mx, my)) {
            if (p.paneScroll(mx, my, vertical)) return true;
            if (paneMaxScroll() > 0 && vertical != 0) {
                paneScroll -= (float) Math.signum(vertical) * 18f;
                layoutPane();
            }
            return true;
        }
        if (mx >= mainX() && mx < wx + ww && my >= wy && my < wy + wh && vertical != 0) {
            scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget - (float) vertical * 26f));
            return true;
        }
        return super.mouseScrolled(rawX, rawY, horizontal, vertical);
    }

    private void selectCategory(Category c) {
        if (c == category && search.isEmpty()) return;
        category = c;
        search = "";
        searching = false;
        scroll = scrollTarget = 0;
        catChangedAt = Util.getMeasuringTimeMs();
        UiFx.page();
    }

    private void onToggled(Rect t, int index, boolean on) {
        long now = Util.getMeasuringTimeMs();
        onV[index] += on ? 2.2f : -2.2f;
        UiFx.toggle(on);
        if (!on) return;
        Rect s = switchRect(t);
        float cx = s.x() + s.w() / 2f, cy = s.y() + s.h() / 2f;
        int accent = modules.get(index).category().color;
        String[] glyphs = {"✦", "♥", "✧", "♥", "✦"};
        for (int k = 0; k < glyphs.length; k++) {
            double ang = -Math.PI / 2 + (k - 2) * 0.5 + (Math.random() - 0.5) * 0.2;
            float speed = 50f + (float) Math.random() * 30f;
            particles.add(new Particle(cx, cy, (float) Math.cos(ang) * speed, (float) Math.sin(ang) * speed, now,
                    glyphs[k], k % 2 == 1 ? ACCENT_2 : accent));
        }
    }

    // ---------------------------------------------------------------- render

    @Override
    protected void renderDarkening(DrawContext ctx) {
        float fade = easeOut(Math.min(1f, (Util.getMeasuringTimeMs() - openedAt) / (float) OPEN_MS));
        ctx.fillGradient(0, 0, width, height, argb(0x000000, 0.30f * fade), argb(0x000000, 0.50f * fade));
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        Ui.smoothFont = root.smoothFont;
        long now = Util.getMeasuringTimeMs();
        float dt = Math.min(100f, now - lastFrameMs);
        lastFrameMs = now;
        float k = (now - openedAt) / (float) OPEN_MS;
        float fade = easeOut(Math.min(1f, k));

        split += ((pane() != null ? 1f : 0f) - split) * Math.min(1f, dt / 70f);
        scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget));
        scroll += (scrollTarget - scroll) * Math.min(1f, dt / 60f);
        for (int i = 0; i < onT.length; i++) {
            float[] sp = UiFx.spring(onT[i], onV[i], modules.get(i).isEnabled() ? 1f : 0f, dt);
            onT[i] = sp[0];
            onV[i] = sp[1];
        }

        super.render(ctx, mouseX, mouseY, delta);
        if (requestedScale != root.menuScale) init(); // size changed in General
        Ui.extraScale = ms;
        mouseX = (int) (mouseX / ms);
        mouseY = (int) (mouseY / ms);

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale(ms, ms);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(0, Math.round((1f - fade) * 6f)); // whole-pixel slide in, no scaling

        drawWindow(ctx, fade);
        drawRail(ctx, fade, mouseX, mouseY, dt);
        drawTopBar(ctx, fade, mouseX, mouseY, now);
        boolean covered = pane() != null && !sideBySide();
        drawTiles(ctx, fade, covered ? -1 : mouseX, covered ? -1 : mouseY, dt, now);
        drawParticles(ctx, now);
        drawPane(ctx, fade, mouseX, mouseY, dt, now);
        drawRailTooltip(ctx, fade, mouseX, mouseY);

        ctx.getMatrices().popMatrix();
        ctx.getMatrices().popMatrix();
        Ui.extraScale = 1f;
    }

    private void drawWindow(DrawContext ctx, float fade) {
        for (int i = 1; i <= 8; i++) {
            roundRect(ctx, wx - i, wy - i + 4, ww + 2 * i, wh + 2 * i, RADIUS + i, argb(0x000000, 0.045f * fade));
        }
        roundRect(ctx, wx - 1, wy - 1, ww + 2, wh + 2, RADIUS + 1, argb(SURFACE, 0.10f * fade));
        roundRect(ctx, wx, wy, ww, wh, RADIUS, argb(PANEL, fade));
        roundRect(ctx, wx, wy, RAIL_W, wh, RADIUS, argb(SIDEBAR, fade));
        ctx.fill(wx + RAIL_W - RADIUS, wy, wx + RAIL_W, wy + wh, argb(SIDEBAR, fade)); // square inner edge
        ctx.fill(wx + RAIL_W, wy + 12, wx + RAIL_W + 1, wy + wh - 12, argb(SURFACE, 0.06f * fade));
    }

    private void drawRail(DrawContext ctx, float fade, int mx, int my, float dt) {
        // logo: two overlapping dots in the accent colours
        int lx = wx + RAIL_W / 2, ly = wy + 22;
        roundRect(ctx, lx - 8, ly - 5, 10, 10, 5, argb(ACCENT, fade));
        roundRect(ctx, lx - 2, ly - 5, 10, 10, 5, argb(ACCENT_2, 0.85f * fade));

        Category[] cats = Category.values();
        int sel = search.isEmpty() ? category.ordinal() : -1;
        if (sel >= 0) {
            float target = railItem(sel).y();
            if (railSel < 0) railSel = target;
            railSel += (target - railSel) * Math.min(1f, dt / 55f);
            Rect r = railItem(0);
            int accent = category.color;
            int y = Math.round(railSel);
            roundRect(ctx, r.x() - 2, y - 2, r.w() + 4, r.h() + 4, 12, argb(accent, 0.14f * fade));
            roundRect(ctx, r.x(), y, r.w(), r.h(), 10, argb(accent, 0.22f * fade));
            roundRect(ctx, wx + 2, y + 9, 3, r.h() - 18, 1, argb(accent, fade));
        }
        for (int i = 0; i < cats.length + 3; i++) {
            Rect r = railItem(i);
            boolean hover = r.contains(mx, my);
            railHover[i] += ((hover ? 1f : 0f) - railHover[i]) * Math.min(1f, dt / 60f);
            boolean paneHere = (i == cats.length && paneFor == modules.size() + 1)
                    || (i == cats.length + 1 && paneFor == modules.size());
            boolean active = i == sel || paneHere;
            if (railHover[i] > 0.01f && !active) {
                roundRect(ctx, r.x(), r.y(), r.w(), r.h(), 10, argb(SURFACE, 0.06f * railHover[i] * fade));
            }
            if (paneHere) roundRect(ctx, r.x(), r.y(), r.w(), r.h(), 10, argb(ACCENT, 0.22f * fade));
            int color = i < cats.length ? cats[i].color : ACCENT;
            int ic = active ? lerpRgb(color, TEXT, 0.15f) : lerpRgb(SUBTEXT, TEXT, railHover[i] * 0.6f);
            int cx = r.x() + r.w() / 2, cy = r.y() + r.h() / 2;
            switch (i) {
                case 0 -> iconSword(ctx, cx, cy, argb(ic, fade));
                case 1 -> iconMove(ctx, cx, cy, argb(ic, fade));
                case 2 -> iconEye(ctx, cx, cy, argb(ic, fade), argb(active ? SIDEBAR : SIDEBAR, fade));
                case 3 -> iconDots(ctx, cx, cy, argb(ic, fade));
                case 4 -> iconPalette(ctx, cx, cy, argb(ic, fade), argb(SIDEBAR, fade), fade);
                case 5 -> iconSliders(ctx, cx, cy, argb(ic, fade));
                default -> iconLayout(ctx, cx, cy, argb(ic, fade));
            }
            if (i < cats.length) { // tiny "n on" dot when something in the category is on
                boolean any = false;
                for (Module m : modules) if (m.category() == cats[i] && m.isEnabled()) any = true;
                if (any) roundRect(ctx, r.x() + r.w() - 7, r.y() + 4, 4, 4, 2, argb(cats[i].color, fade));
            }
        }
    }

    private void drawRailTooltip(DrawContext ctx, float fade, int mx, int my) {
        Category[] cats = Category.values();
        for (int i = 0; i < cats.length + 3; i++) {
            Rect r = railItem(i);
            if (!r.contains(mx, my)) continue;
            String label = i < cats.length ? Text.translatable(cats[i].translationKey()).getString()
                    : i == cats.length ? Text.translatable("bimbimbambam.gui.theme").getString()
                    : i == cats.length + 1 ? Text.translatable("bimbimbambam.gui.section.general").getString()
                    : Text.translatable("bimbimbambam.gui.hud_edit").getString();
            int w = width(textRenderer, label) + 14;
            int x = r.x() + r.w() + 10, y = r.y() + (r.h() - 16) / 2;
            float a = railHover[i] * fade;
            roundRect(ctx, x, y, w, 16, 8, argb(lerpRgb(PANEL, TEXT, 0.88f), 0.95f * a));
            ctx.drawText(textRenderer, f(label), x + 7, y + 4, argb(PANEL, a), false);
        }
    }

    private void drawTopBar(DrawContext ctx, float fade, int mx, int my, long now) {
        int x = mainX() + PAD;
        String title = search.isEmpty() ? Text.translatable(category.translationKey()).getString()
                : Text.translatable("bimbimbambam.gui.search.results").getString();
        Text t = Text.literal(title).formatted(Formatting.BOLD);
        // 2x heading: an exact multiple, drawn with the font rasterised for 2x
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x, wy + 13);
        ctx.getMatrices().scale(2f, 2f);
        ctx.drawText(textRenderer, fAt(t, 2f), 0, 0, argb(TEXT, fade), false);
        ctx.getMatrices().popMatrix();
        int tw = textRenderer.getWidth(fAt(t, 2f)) * 2;
        int on = 0;
        List<Integer> vis = visible();
        for (int i : vis) if (modules.get(i).isEnabled()) on++;
        String count = on + " / " + vis.size();
        int cw = width(textRenderer, count) + 12;
        roundRect(ctx, x + tw + 8, wy + 16, cw, 13, 6, argb(SURFACE, 0.06f * fade));
        ctx.drawText(textRenderer, f(count), x + tw + 14, wy + 19, argb(on > 0 ? ACCENT : SUBTEXT, fade), false);
        if (!version.isEmpty() && search.isEmpty()) {
            ctx.drawText(textRenderer, f("bimbimbambam " + version), x + tw + cw + 16, wy + 18, argb(SUBTEXT, 0.45f * fade), false);
        }

        Rect s = searchRect();
        boolean hover = s.contains(mx, my);
        roundRect(ctx, s.x() - 1, s.y() - 1, s.w() + 2, s.h() + 2, (s.h() + 2) / 2,
                argb(searching ? ACCENT : SURFACE, (searching ? 0.55f : 0.0f) * fade));
        roundRect(ctx, s.x(), s.y(), s.w(), s.h(), s.h() / 2, argb(lerpRgb(PANEL, SURFACE, hover || searching ? 0.07f : 0.045f), fade));
        int gx = s.x() + 9, gy = s.y() + 6;
        roundRect(ctx, gx, gy, 7, 7, 3, argb(SUBTEXT, fade));
        roundRect(ctx, gx + 1, gy + 1, 5, 5, 2, argb(lerpRgb(PANEL, SURFACE, hover || searching ? 0.07f : 0.045f), fade));
        ctx.fill(gx + 6, gy + 6, gx + 8, gy + 8, argb(SUBTEXT, fade));
        String text = search.isEmpty() && !searching ? Text.translatable("bimbimbambam.gui.search").getString() : search;
        String shown = trim(textRenderer, text, s.w() - 32);
        ctx.drawText(textRenderer, f(shown), s.x() + 21, s.y() + 6, argb(search.isEmpty() ? SUBTEXT : TEXT, fade), false);
        if (searching && (now / 500) % 2 == 0) {
            int cx = s.x() + 21 + (search.isEmpty() ? 0 : width(textRenderer, shown)) + 1;
            ctx.fill(cx, s.y() + 5, cx + 1, s.y() + s.h() - 5, argb(ACCENT, fade));
        }
        if (!searching && search.isEmpty()) {
            String hint = "Ctrl+F";
            ctx.drawText(textRenderer, f(hint), s.x() + s.w() - 9 - width(textRenderer, hint), s.y() + 6,
                    argb(SUBTEXT, 0.45f * fade), false);
        }
    }

    private void drawTiles(DrawContext ctx, float fade, int mx, int my, float dt, long now) {
        List<Integer> vis = visible();
        int top = gridTop(), bottom = gridBottom();
        int right = mainX() + PAD + gridW() + 4;
        ctx.enableScissor(mainX(), top - 3, right, bottom);
        if (vis.isEmpty()) {
            String none = Text.translatable("bimbimbambam.gui.search.none").getString();
            ctx.drawText(textRenderer, f(none), mainX() + PAD + (gridW() - width(textRenderer, none)) / 2, top + 36,
                    argb(SUBTEXT, fade), false);
        }
        boolean inGrid = my >= top && my < bottom && mx < right;
        for (int slot = 0; slot < vis.size(); slot++) {
            int index = vis.get(slot);
            Rect t = tile(slot);
            if (t.y() + t.h() < top - 3 || t.y() > bottom) continue;
            float appear = easeOut(clamp01((now - catChangedAt - slot * STAGGER_MS) / (float) CAT_MS));
            boolean hover = inGrid && t.contains(mx, my);
            hoverT[index] += ((hover ? 1f : 0f) - hoverT[index]) * Math.min(1f, dt / 60f);
            drawTile(ctx, new Rect(t.x(), t.y() + Math.round((1f - appear) * 6f), t.w(), t.h()), index,
                    fade * appear, mx, my);
        }
        ctx.disableScissor();

        float max = maxScroll();
        if (max > 0) {
            int trackH = bottom - top - 8, sx = right - 1;
            int thumbH = Math.max(20, Math.round(trackH * (bottom - top) / (bottom - top + max)));
            int thumbY = top + 4 + Math.round((trackH - thumbH) * (scroll / max));
            roundRect(ctx, sx, thumbY, 2, thumbH, 1, argb(SUBTEXT, 0.5f * fade));
        }
    }

    private void drawTile(DrawContext ctx, Rect t, int index, float a, int mx, int my) {
        Module m = modules.get(index);
        int accent = m.category().color;
        float on = clamp01(onT[index]), ht = hoverT[index];
        boolean open = paneFor == index;

        int bg = lerpRgb(PANEL, SURFACE, 0.035f + 0.03f * ht);
        if (open) roundRect(ctx, t.x() - 1, t.y() - 1, t.w() + 2, t.h() + 2, 11, argb(accent, 0.6f * a));
        roundRect(ctx, t.x(), t.y(), t.w(), t.h(), 10, argb(bg, a));
        if (on > 0.01f) {
            roundRectHGradient(ctx, t.x(), t.y(), t.w(), t.h(), 10, argb(accent, 0.20f * on * a), argb(accent, 0.03f * on * a),
                    true, true);
        }
        // icon bubble with the category colour; filled when on
        int bx = t.x() + 10, by = t.y() + (t.h() - 22) / 2;
        roundRect(ctx, bx, by, 22, 22, 8, argb(accent, (0.16f + 0.5f * on) * a));
        String initial = m.name().getString().isEmpty() ? "?" : m.name().getString().substring(0, 1);
        ctx.drawText(textRenderer, f(Text.literal(initial).formatted(Formatting.BOLD)),
                bx + (22 - width(textRenderer, Text.literal(initial).formatted(Formatting.BOLD))) / 2, by + 7,
                argb(on > 0.5f ? lerpRgb(PANEL, 0x000000, 0.2f) : lerpRgb(accent, TEXT, 0.3f), a), false);

        int tx = bx + 30;
        int textW = moreRect(t).x() - 6 - tx;
        String name = trim(textRenderer, m.name().getString(), textW);
        ctx.drawText(textRenderer, f(Text.literal(name).formatted(Formatting.BOLD)), tx, t.y() + 10,
                argb(lerpRgb(lerpRgb(SUBTEXT, TEXT, 0.8f), TEXT, Math.max(on, ht)), a), false);
        String desc = m.description().getString();
        String d = trim(textRenderer, desc, textW);
        if (d.length() < desc.length() && d.length() > 1) d = d.substring(0, d.length() - 1) + "…";
        ctx.drawText(textRenderer, f(d), tx, t.y() + 24, argb(SUBTEXT, 0.85f * a), false);

        Rect more = moreRect(t);
        boolean mh = more.contains(mx, my);
        if (mh || open) roundRect(ctx, more.x(), more.y(), more.w(), more.h(), 9, argb(accent, (open ? 0.35f : 0.2f) * a));
        else if (ht > 0.01f) roundRect(ctx, more.x(), more.y(), more.w(), more.h(), 9, argb(SURFACE, 0.05f * ht * a));
        for (int k = 0; k < 3; k++) {
            roundRect(ctx, more.x() + 4 + k * 4, more.y() + 8, 2, 2, 1, argb(mh || open ? TEXT : SUBTEXT, (0.5f + 0.5f * Math.max(ht, open ? 1 : 0)) * a));
        }

        Rect s = switchRect(t);
        drawSwitch(ctx, s.x(), s.y(), onT[index], onV[index], accent, a);
    }

    private static void drawSwitch(DrawContext ctx, int x, int y, float tRaw, float vel, int accent, float a) {
        float t = clamp01(tRaw);
        roundRect(ctx, x, y, SW_W, SW_H, SW_H / 2, argb(TRACK_OFF, a));
        if (t > 0.01f) roundRect(ctx, x, y, SW_W, SW_H, SW_H / 2, argb(accent, t * a));
        int knob = SW_H - 4;
        int stretch = Math.min(3, Math.round(Math.abs(vel) * 0.4f));
        int kw = knob + stretch;
        int kx = x + 2 + Math.round(tRaw * (SW_W - knob - 4)) - (vel < 0 ? 0 : stretch / 2);
        kx = Math.max(x + 2, Math.min(kx, x + SW_W - 2 - kw));
        roundRect(ctx, kx, y + 2, kw, knob, knob / 2, argb(0xFFFFFF, a));
    }

    private void drawPane(DrawContext ctx, float fade, int mx, int my, float dt, long now) {
        BaseScreen p = pane();
        if (p == null || split < 0.02f) return;
        float a = fade * easeOut(split);
        int slide = Math.round((1f - easeOut(split)) * 20f);
        int x = paneX() + slide, y = paneY(), viewH = paneViewH(), totalH = GRAB_H + viewH;
        int accent = paneAccent();
        if (!sideBySide()) {
            roundRect(ctx, mainX(), wy, mainW(), wh, RADIUS, argb(PANEL, 0.75f * a));
        }
        roundRect(ctx, x - 1, y - 1, PANE_W + 2, totalH + 2, 12, argb(SURFACE, 0.08f * a));
        roundRect(ctx, x, y, PANE_W, totalH, 11, argb(lerpRgb(PANEL, SURFACE, 0.03f), a));
        roundRect(ctx, x + 10, y + GRAB_H / 2 - 3, 6, 6, 3, argb(accent, a));
        ctx.drawText(textRenderer, f(paneTitle()), x + 21, y + (GRAB_H - 8) / 2 + 1, argb(SUBTEXT, a), false);
        Rect close = new Rect(x + PANE_W - GRAB_H, y + 2, GRAB_H - 4, GRAB_H - 4);
        boolean ch = close.contains(mx, my);
        if (ch) roundRect(ctx, close.x(), close.y(), close.w(), close.h(), 8, argb(WARN, 0.3f * a));
        ctx.drawText(textRenderer, f("✕"), close.x() + (close.w() - width(textRenderer, "✕")) / 2, y + (GRAB_H - 8) / 2 + 1,
                argb(ch ? TEXT : SUBTEXT, a), false);

        boolean inside = mx >= x && mx < x + PANE_W && my >= y + GRAB_H && my < y + totalH;
        float pageFade = easeOut(Math.min(1f, (now - pageAt) / 150f));
        ctx.enableScissor(x, y + GRAB_H, x + PANE_W, y + totalH);
        p.renderPane(ctx, inside ? mx : -1, inside ? my : -1, a * pageFade, dt);
        ctx.disableScissor();

        int max = paneMaxScroll();
        if (max > 0) {
            int trackH = viewH - 16, sx = x + PANE_W - 5;
            int thumbH = Math.max(18, trackH * viewH / (viewH + max));
            int thumbY = y + GRAB_H + 8 + Math.round((trackH - thumbH) * (paneScroll / (float) max));
            roundRect(ctx, sx, thumbY, 2, thumbH, 1, argb(SUBTEXT, 0.5f * a));
        }
    }

    private void drawParticles(DrawContext ctx, long now) {
        particles.removeIf(p -> now - p.born() > PARTICLE_MS);
        for (Particle p : particles) {
            float t = (now - p.born()) / 1000f, life = (now - p.born()) / (float) PARTICLE_MS;
            float x = p.x() + p.vx() * t, y = p.y() + p.vy() * t + 130f * t * t;
            float a = life < 0.6f ? 1f : 1f - (life - 0.6f) / 0.4f;
            float sc = 0.6f + 0.45f * UiFx.backOut(Math.min(1f, life * 4f)) - 0.3f * life;
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(x, y);
            ctx.getMatrices().scale(sc, sc);
            ctx.drawText(textRenderer, Text.literal(p.glyph()), -textRenderer.getWidth(p.glyph()) / 2, -4, argb(p.rgb(), a), false);
            ctx.getMatrices().popMatrix();
        }
    }

    // ---------------------------------------------------------------- rail icons (drawn, no textures)

    private static void px(DrawContext ctx, int x, int y, int w, int h, int c) {
        ctx.fill(x, y, x + w, y + h, c);
    }

    private static void iconSword(DrawContext ctx, int cx, int cy, int c) {
        for (int i = 0; i < 8; i++) px(ctx, cx - 3 + i, cy + 3 - i - 1, 2, 2, c);   // blade
        px(ctx, cx - 6, cy + 1, 5, 2, c);                                           // guard
        px(ctx, cx - 4, cy - 1, 2, 5, c);
        px(ctx, cx - 7, cy + 4, 3, 3, c);                                           // pommel
    }

    private static void iconMove(DrawContext ctx, int cx, int cy, int c) {
        for (int k = 0; k < 2; k++) {
            int ox = cx - 5 + k * 6;
            for (int i = 0; i < 4; i++) {
                px(ctx, ox + i, cy - 4 + i, 2, 2, c);
                px(ctx, ox + i, cy + 3 - i, 2, 2, c);
            }
        }
    }

    /** Almond eye outline built from short steps, with a round pupil. */
    private static void iconEye(DrawContext ctx, int cx, int cy, int c, int bg) {
        int[] half = {2, 4, 5, 6, 7, 7, 6, 5, 4, 2}; // lid height per column pair, left → right
        for (int i = 0; i < half.length; i++) {
            int x = cx - 10 + i * 2;
            int h = half[i] / 2 + 1;
            px(ctx, x, cy - h, 2, 1, c);
            px(ctx, x, cy + h, 2, 1, c);
        }
        px(ctx, cx - 11, cy, 1, 1, c);
        px(ctx, cx + 10, cy, 1, 1, c);
        roundRect(ctx, cx - 3, cy - 2, 6, 6, 3, c);
    }

    private static void iconDots(DrawContext ctx, int cx, int cy, int c) {
        for (int i = 0; i < 4; i++) roundRect(ctx, cx - 6 + (i % 2) * 7, cy - 6 + (i / 2) * 7, 5, 5, 2, c);
    }

    /** Paint palette: a round board with three colour blobs. */
    private static void iconPalette(DrawContext ctx, int cx, int cy, int c, int bg, float fade) {
        roundRect(ctx, cx - 8, cy - 7, 16, 14, 7, c);
        roundRect(ctx, cx - 6, cy - 5, 12, 10, 5, bg);
        roundRect(ctx, cx - 5, cy - 3, 4, 4, 2, argb(ACCENT, fade));
        roundRect(ctx, cx, cy - 4, 4, 4, 2, argb(ACCENT_2, fade));
        roundRect(ctx, cx + 1, cy + 1, 4, 4, 2, argb(GOOD, fade));
    }

    private static void iconSliders(DrawContext ctx, int cx, int cy, int c) {
        int[] knob = {-3, 3, -1};
        for (int i = 0; i < 3; i++) {
            px(ctx, cx - 7, cy - 5 + i * 5, 14, 1, c);
            roundRect(ctx, cx + knob[i] - 2, cy - 7 + i * 5, 5, 5, 2, c);
        }
    }

    private static void iconLayout(DrawContext ctx, int cx, int cy, int c) {
        px(ctx, cx - 7, cy - 6, 14, 1, c);
        px(ctx, cx - 7, cy + 5, 14, 1, c);
        px(ctx, cx - 7, cy - 6, 1, 12, c);
        px(ctx, cx + 6, cy - 6, 1, 12, c);
        roundRect(ctx, cx - 5, cy - 4, 5, 3, 1, c);
        roundRect(ctx, cx + 1, cy + 1, 4, 3, 1, c);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }
}
