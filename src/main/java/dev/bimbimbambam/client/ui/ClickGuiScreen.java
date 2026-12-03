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
 * Click GUI: one centred window.
 * <ul>
 *   <li>Left sidebar: brand, categories (a highlight pill glides to the selected one), and at the
 *       bottom General settings and the HUD editor.</li>
 *   <li>Right: the category's modules as cards in a grid. Click a card: on/off. Right-click it, or
 *       click its ⋯ button: settings. Click the search pill (or Ctrl+F) and type to search every module.</li>
 *   <li>Settings slide in over the grid as a card hosting the module's {@link BaseScreen} pane; click
 *       outside it, ✕, or ESC to close.</li>
 * </ul>
 * ESC: stop searching → close settings → close the GUI. The menu key closes. Settings save on close.
 */
public final class ClickGuiScreen extends Screen implements BaseScreen.PaneHost {
    private static final int SIDEBAR_W = 118;
    private static final int HEAD_H = 40;
    private static final int CARD_H = 38;
    private static final int GAP = 7;
    private static final int PAD = 12;
    private static final int RADIUS = 12;
    private static final int SIDE_ROW = 24;
    private static final int GRAB_H = 20;
    private static final int PANE_W = BaseScreen.PANEL_W;
    private static final int SW_W = 22, SW_H = 12;
    private static final long OPEN_MS = 260, CAT_MS = 260, STAGGER_MS = 22, PANE_MS = 240, PANE_CLOSE_MS = 170;
    private static final long CLOSE_GUARD_MS = 300, POP_MS = 420, PARTICLE_MS = 750;

    /** Remembered for the session. */
    private static Category lastCategory = Category.COMBAT;

    private final List<Module> modules;
    private final ModSettings root;
    private final SettingsStore store;
    private final String version;
    private final float[] onT, onV, hoverT;
    private final long[] popAt;
    private final BaseScreen[] rootPanes;
    private final Deque<BaseScreen> stack = new ArrayDeque<>();

    private final long openedAt = Util.getMeasuringTimeMs();
    private long lastFrameMs = openedAt, catChangedAt = openedAt, paneOpenedAt, pageAt;
    private Category category = lastCategory;
    private String search = "";
    private boolean searching;
    /** Module index in the settings card, {@code modules.size()} for General, -1 when closed. */
    private int paneFor = -1;
    private float selY = -1, scroll, scrollTarget, paneScroll;

    private int wx, wy, ww, wh;

    private record Particle(float x, float y, float vx, float vy, long born, String glyph, int rgb) {}

    private final List<Particle> particles = new ArrayList<>();

    private record Closing(BaseScreen pane, int x, int y, int h, int accent, String title, long at) {}

    private Closing closing;

    public ClickGuiScreen(List<Module> modules, ModSettings root, SettingsStore store) {
        super(Text.literal("bimbimbambam"));
        this.modules = List.copyOf(modules);
        this.root = root;
        this.store = store;
        int n = this.modules.size();
        onT = new float[n];
        onV = new float[n];
        hoverT = new float[n];
        popAt = new long[n];
        for (int i = 0; i < n; i++) onT[i] = this.modules.get(i).isEnabled() ? 1f : 0f;
        rootPanes = new BaseScreen[n + 1];
        version = FabricLoader.getInstance().getModContainer("bimbimbambam")
                .map(c -> "v" + c.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    private BaseScreen pane() {
        return stack.peek();
    }

    // ---------------------------------------------------------------- layout

    @Override
    protected void init() {
        ww = Math.min(620, width - 20);
        wh = Math.min(370, height - 20);
        wx = (width - ww) / 2;
        wy = (height - wh) / 2;
        layoutPane();
    }

    private int contentX() {
        return wx + SIDEBAR_W;
    }

    private int contentW() {
        return ww - SIDEBAR_W;
    }

    private int columns() {
        return contentW() >= 400 ? 2 : 1;
    }

    private int cardW() {
        int cols = columns();
        return (contentW() - 2 * PAD - (cols - 1) * GAP) / cols;
    }

    private int gridTop() {
        return wy + HEAD_H + 6;
    }

    private int gridBottom() {
        return wy + wh - 22;
    }

    /** Modules shown in the grid: the category's, or every match while searching. */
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

    private Rect card(int slot) {
        int cols = columns(), cw = cardW();
        int col = slot % cols, row = slot / cols;
        int x = contentX() + PAD + col * (cw + GAP);
        int y = gridTop() + row * (CARD_H + GAP) - Math.round(scroll);
        return new Rect(x, y, cw, CARD_H);
    }

    private Rect switchRect(Rect c) {
        return new Rect(c.x() + c.w() - 10 - SW_W, c.y() + (c.h() - SW_H) / 2, SW_W, SW_H);
    }

    private Rect moreRect(Rect c) {
        Rect s = switchRect(c);
        return new Rect(s.x() - 22, c.y() + (c.h() - 16) / 2, 16, 16);
    }

    private float maxScroll() {
        int rows = (visible().size() + columns() - 1) / columns();
        return Math.max(0, rows * (CARD_H + GAP) - GAP - (gridBottom() - gridTop()));
    }

    private Rect searchRect() {
        int w = Math.min(150, contentW() / 2);
        return new Rect(wx + ww - PAD - w, wy + 11, w, 18);
    }

    private Rect sideRow(int i) {
        return new Rect(wx + 8, wy + 48 + i * (SIDE_ROW + 2), SIDEBAR_W - 16, SIDE_ROW);
    }

    /** 0 = General, 1 = HUD editor, at the bottom of the sidebar. */
    private Rect sideBottom(int i) {
        return new Rect(wx + 8, wy + wh - 10 - (2 - i) * (SIDE_ROW + 2), SIDEBAR_W - 16, SIDE_ROW);
    }

    // settings card
    private int paneX() {
        int x = contentX() + (contentW() - PANE_W) / 2;
        return Math.max(wx + 8, Math.min(x, wx + ww - 8 - PANE_W)); // small screens: stay inside the window
    }

    private int paneY() {
        return wy + 8;
    }

    private int paneViewH() {
        BaseScreen p = pane();
        int max = wh - 16 - GRAB_H;
        return p == null ? max : Math.max(40, Math.min(p.paneHeight(), max));
    }

    private int paneMaxScroll() {
        BaseScreen p = pane();
        return p == null ? 0 : Math.max(0, p.paneHeight() - paneViewH());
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
        return new Rect(paneX() + PANE_W - GRAB_H - 2, paneY() + 1, GRAB_H, GRAB_H - 2);
    }

    // ---------------------------------------------------------------- settings card

    private void openWindow(int index) {
        if (paneFor == index && stack.size() == 1) return;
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
        paneFor = index;
        paneScroll = 0;
        paneOpenedAt = pageAt = Util.getMeasuringTimeMs();
        closing = null;
        layoutPane();
        UiFx.open();
    }

    private void closeWindow() {
        store.save(root);
        BaseScreen p = pane();
        if (p != null) {
            closing = new Closing(p, paneX(), paneY(), paneViewH(), paneAccent(), paneTitle(), Util.getMeasuringTimeMs());
            UiFx.close();
        }
        stack.clear();
        paneFor = -1;
    }

    private int paneAccent() {
        return paneFor >= 0 && paneFor < modules.size() ? modules.get(paneFor).category().color : ACCENT;
    }

    private String paneTitle() {
        if (paneFor < 0) return "";
        if (paneFor == modules.size()) return Text.translatable("bimbimbambam.gui.category.client").getString();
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

    // ---------------------------------------------------------------- lifecycle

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

    // ---------------------------------------------------------------- input

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        BaseScreen p = pane();
        if (p != null && p.paneKey(key)) return true;
        if (searching) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER) {
                searching = false;
                if (key == GLFW.GLFW_KEY_ESCAPE) search = "";
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (!search.isEmpty()) search = search.substring(0, search.offsetByCodePoints(search.length(), -1));
                scrollTarget = 0;
                return true;
            }
            return true; // typing goes to charTyped; nothing else while the field has focus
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
        double mx = click.x(), my = click.y();
        int button = click.button();
        boolean left = button == GLFW.GLFW_MOUSE_BUTTON_LEFT, right = button == GLFW.GLFW_MOUSE_BUTTON_RIGHT;
        BaseScreen p = pane();
        if (p != null && p.isListening()) return p.paneClick(mx, my, button);

        // sidebar
        Category[] cats = Category.values();
        for (int i = 0; i < cats.length; i++) {
            if (!sideRow(i).contains(mx, my)) continue;
            if (left) selectCategory(cats[i]);
            return true;
        }
        if (sideBottom(0).contains(mx, my)) {
            if (paneFor == modules.size()) closeWindow();
            else openWindow(modules.size());
            return true;
        }
        if (sideBottom(1).contains(mx, my) && client != null) {
            store.save(root);
            client.setScreen(new HudEditorScreen(this, root, store));
            return true;
        }

        // settings card over the grid
        if (p != null) {
            Rect cardR = paneCard();
            if (cardR.contains(mx, my)) {
                if (my < cardR.y() + GRAB_H) {
                    if (left && paneClose().contains(mx, my)) closeWindow();
                    return true;
                }
                p.paneClick(mx, my, button);
                return true;
            }
            if (mx >= contentX() && mx < wx + ww && my >= wy && my < wy + wh) {
                closeWindow(); // click outside the card closes it
                return true;
            }
        }

        if (searchRect().contains(mx, my)) {
            searching = true;
            return true;
        }
        searching = false;

        List<Integer> vis = visible();
        int top = gridTop(), bottom = gridBottom();
        if (my >= top && my < bottom) {
            for (int slot = 0; slot < vis.size(); slot++) {
                Rect c = card(slot);
                if (!c.contains(mx, my)) continue;
                int index = vis.get(slot);
                if (right || (left && moreRect(c).contains(mx, my))) {
                    openWindow(index);
                } else if (left) {
                    Module m = modules.get(index);
                    m.setEnabled(!m.isEnabled());
                    onToggled(c, index, m.isEnabled());
                }
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        BaseScreen p = pane();
        if (p != null && paneCard().contains(mx, my)) {
            if (p.paneScroll(mx, my, vertical)) return true;
            if (paneMaxScroll() > 0 && vertical != 0) {
                paneScroll -= (float) Math.signum(vertical) * 18f;
                layoutPane();
            }
            return true;
        }
        if (mx >= contentX() && mx < wx + ww && my >= wy && my < wy + wh && vertical != 0) {
            scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget - (float) vertical * 24f));
            return true;
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    private void selectCategory(Category c) {
        if (c == category && search.isEmpty()) return;
        category = c;
        search = "";
        searching = false;
        scroll = scrollTarget = 0;
        catChangedAt = Util.getMeasuringTimeMs();
        if (pane() != null) closeWindow();
        UiFx.page();
    }

    private void onToggled(Rect c, int index, boolean on) {
        long now = Util.getMeasuringTimeMs();
        popAt[index] = now;
        onV[index] += on ? 2.5f : -2.5f;
        UiFx.toggle(on);
        if (!on) return;
        Rect s = switchRect(c);
        float cx = s.x() + s.w() / 2f, cy = s.y() + s.h() / 2f;
        int accent = modules.get(index).category().color;
        String[] glyphs = {"✦", "♥", "✧", "♥", "✦", "·"};
        for (int k = 0; k < glyphs.length; k++) {
            double ang = -Math.PI / 2 + (k - (glyphs.length - 1) / 2.0) * 0.48 + (Math.random() - 0.5) * 0.25;
            float speed = 55f + (float) Math.random() * 35f;
            int rgb = k % 2 == 1 ? 0xFF9EC8 : (k == 4 ? ACCENT_2 : accent);
            particles.add(new Particle(cx, cy, (float) Math.cos(ang) * speed, (float) Math.sin(ang) * speed, now, glyphs[k], rgb));
        }
    }

    // ---------------------------------------------------------------- render

    @Override
    protected void renderDarkening(DrawContext ctx) {
        float fade = easeOut(Math.min(1f, (Util.getMeasuringTimeMs() - openedAt) / (float) OPEN_MS));
        ctx.fillGradient(0, 0, width, height, argb(0x0B0912, 0.35f * fade), argb(0x150F22, 0.6f * fade));
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        Ui.smoothFont = root.smoothFont;
        long now = Util.getMeasuringTimeMs();
        float dt = Math.min(100f, now - lastFrameMs);
        lastFrameMs = now;
        float k = (now - openedAt) / (float) OPEN_MS;
        float fade = easeOut(Math.min(1f, k));
        float scale = 0.94f + 0.06f * UiFx.backOut(k);

        scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget));
        scroll += (scrollTarget - scroll) * Math.min(1f, dt / 60f);
        for (int i = 0; i < onT.length; i++) {
            float[] sp = UiFx.spring(onT[i], onV[i], modules.get(i).isEnabled() ? 1f : 0f, dt);
            onT[i] = sp[0];
            onV[i] = sp[1];
        }

        super.render(ctx, mouseX, mouseY, delta);

        ctx.getMatrices().pushMatrix();
        float pcx = wx + ww / 2f, pcy = wy + wh / 2f;
        ctx.getMatrices().translate(pcx, pcy);
        ctx.getMatrices().scale(scale, scale);
        ctx.getMatrices().translate(-pcx, -pcy);

        drawFrame(ctx, fade);
        drawSidebar(ctx, fade, mouseX, mouseY, dt);
        boolean paneOpen = pane() != null;
        drawHeader(ctx, fade, mouseX, mouseY, now);
        drawGrid(ctx, fade, paneOpen ? -1 : mouseX, paneOpen ? -1 : mouseY, dt, now);
        drawParticles(ctx, now);
        drawFooter(ctx, fade);
        drawPane(ctx, fade, mouseX, mouseY, dt, now);

        ctx.getMatrices().popMatrix();
    }

    private void drawFrame(DrawContext ctx, float fade) {
        for (int i = 1; i <= 6; i++) {
            roundRect(ctx, wx - i, wy - i + 3, ww + 2 * i, wh + 2 * i, RADIUS + i, argb(0x000000, 0.06f * fade));
        }
        roundRectHGradient(ctx, wx - 1, wy - 1, ww + 2, wh + 2, RADIUS + 1, argb(ACCENT, 0.35f * fade),
                argb(ACCENT_2, 0.35f * fade), true, true);
        roundRect(ctx, wx, wy, ww, wh, RADIUS, argb(PANEL, fade));
        // sidebar tint
        roundRectHGradient(ctx, wx, wy, SIDEBAR_W, wh, RADIUS, argb(SIDEBAR, fade), argb(lerpRgb(SIDEBAR, PANEL, 0.6f), fade),
                true, true);
        ctx.fill(wx + SIDEBAR_W, wy + 10, wx + SIDEBAR_W + 1, wy + wh - 10, argb(SURFACE, 0.05f * fade));
    }

    private void drawSidebar(DrawContext ctx, float fade, int mx, int my, float dt) {
        Text brand = Text.literal("bimbimbambam").formatted(Formatting.BOLD);
        int bw = glyphRunWidth(textRenderer, f(brand));
        int bx = wx + (SIDEBAR_W - bw) / 2;
        gradientText(ctx, textRenderer, f(brand), bx, wy + 14, ACCENT, ACCENT_2, fade);
        if (!version.isEmpty()) {
            int vw = width(textRenderer, version);
            ctx.drawText(textRenderer, f(version), wx + (SIDEBAR_W - vw) / 2, wy + 26, argb(SUBTEXT, 0.7f * fade), false);
        }

        Category[] cats = Category.values();
        int selIndex = search.isEmpty() ? category.ordinal() : -1;
        if (selIndex >= 0) {
            float target = sideRow(selIndex).y();
            if (selY < 0) selY = target;
            selY += (target - selY) * Math.min(1f, dt / 55f);
            Rect r = sideRow(0);
            int accent = category.color;
            roundRectHGradient(ctx, r.x(), Math.round(selY), r.w(), r.h(), 8, argb(accent, 0.30f * fade),
                    argb(accent, 0.08f * fade), true, true);
            roundRect(ctx, r.x() + 2, Math.round(selY) + 6, 3, r.h() - 12, 1, argb(accent, fade));
        }
        for (int i = 0; i < cats.length; i++) {
            Rect r = sideRow(i);
            Category c = cats[i];
            boolean hover = r.contains(mx, my);
            boolean sel = i == selIndex;
            if (hover && !sel) roundRect(ctx, r.x(), r.y(), r.w(), r.h(), 8, argb(SURFACE, 0.05f * fade));
            roundRect(ctx, r.x() + 11, r.y() + r.h() / 2 - 3, 6, 6, 3, argb(c.color, fade));
            String label = Text.translatable(c.translationKey()).getString();
            ctx.drawText(textRenderer, f(label), r.x() + 23, r.y() + 8, argb(sel || hover ? TEXT : SUBTEXT, fade), false);
            int on = 0, total = 0;
            for (Module m : modules) {
                if (m.category() != c) continue;
                total++;
                if (m.isEnabled()) on++;
            }
            String chip = on + "/" + total;
            int cw = width(textRenderer, chip);
            ctx.drawText(textRenderer, f(chip), r.x() + r.w() - 8 - cw, r.y() + 8,
                    argb(on > 0 ? lerpRgb(c.color, 0xFFFFFF, 0.3f) : SUBTEXT, (on > 0 ? 0.95f : 0.55f) * fade), false);
        }

        String[] bottom = {Text.translatable("bimbimbambam.gui.section.general").getString(),
                Text.translatable("bimbimbambam.gui.hud_edit").getString()};
        for (int i = 0; i < 2; i++) {
            Rect r = sideBottom(i);
            boolean hover = r.contains(mx, my);
            boolean open = i == 0 && paneFor == modules.size();
            roundRect(ctx, r.x(), r.y(), r.w(), r.h(), 8, argb(open ? ACCENT : SURFACE, (open ? 0.22f : hover ? 0.08f : 0.04f) * fade));
            ctx.drawText(textRenderer, f(bottom[i]), r.x() + 11, r.y() + 8, argb(hover || open ? TEXT : SUBTEXT, fade), false);
            String arrow = "›";
            ctx.drawText(textRenderer, f(arrow), r.x() + r.w() - 10 - width(textRenderer, arrow), r.y() + 8,
                    argb(hover || open ? ACCENT_2 : SUBTEXT, fade), false);
        }
    }

    private void drawHeader(DrawContext ctx, float fade, int mx, int my, long now) {
        int x = contentX() + PAD;
        String title = search.isEmpty() ? Text.translatable(category.translationKey()).getString()
                : Text.translatable("bimbimbambam.gui.search.results").getString();
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x, wy + 14);
        ctx.getMatrices().scale(1.3f, 1.3f);
        ctx.drawText(textRenderer, f(Text.literal(title).formatted(Formatting.BOLD)), 0, 0, argb(TEXT, fade), false);
        ctx.getMatrices().popMatrix();
        int count = visible().size();
        int tw = Math.round(width(textRenderer, Text.literal(title).formatted(Formatting.BOLD)) * 1.3f);
        ctx.drawText(textRenderer, f(String.valueOf(count)), x + tw + 6, wy + 17, argb(SUBTEXT, 0.8f * fade), false);

        Rect s = searchRect();
        boolean hover = s.contains(mx, my);
        roundRect(ctx, s.x(), s.y(), s.w(), s.h(), s.h() / 2,
                argb(searching ? ACCENT : SURFACE, (searching ? 0.22f : hover ? 0.09f : 0.055f) * fade));
        // magnifier: ring + handle
        int gx = s.x() + 9, gy = s.y() + 5;
        roundRect(ctx, gx, gy, 7, 7, 3, argb(SUBTEXT, fade));
        roundRect(ctx, gx + 1, gy + 1, 5, 5, 2, argb(searching ? lerpRgb(PANEL, ACCENT, 0.22f) : PANEL, fade));
        ctx.fill(gx + 6, gy + 6, gx + 8, gy + 8, argb(SUBTEXT, fade));
        String text = search.isEmpty() && !searching ? Text.translatable("bimbimbambam.gui.search").getString() : search;
        boolean caret = searching && (now / 500) % 2 == 0;
        String shown = trim(textRenderer, text, s.w() - 30);
        ctx.drawText(textRenderer, f(shown), s.x() + 21, s.y() + 5,
                argb(search.isEmpty() ? SUBTEXT : TEXT, (search.isEmpty() ? 0.75f : 1f) * fade), false);
        if (caret) {
            int cx = s.x() + 21 + (search.isEmpty() ? 0 : width(textRenderer, shown)) + 1;
            ctx.fill(cx, s.y() + 4, cx + 1, s.y() + s.h() - 4, argb(ACCENT_2, fade));
        }
    }

    private void drawGrid(DrawContext ctx, float fade, int mx, int my, float dt, long now) {
        List<Integer> vis = visible();
        int top = gridTop(), bottom = gridBottom();
        ctx.enableScissor(contentX(), top - 2, wx + ww, bottom);
        if (vis.isEmpty()) {
            String none = Text.translatable("bimbimbambam.gui.search.none").getString();
            ctx.drawText(textRenderer, f(none), contentX() + (contentW() - width(textRenderer, none)) / 2, top + 30,
                    argb(SUBTEXT, fade), false);
        }
        boolean inGrid = my >= top && my < bottom;
        for (int slot = 0; slot < vis.size(); slot++) {
            int index = vis.get(slot);
            Rect c = card(slot);
            if (c.y() + c.h() < top - 2 || c.y() > bottom) continue;
            float appear = easeOut(clamp01((now - catChangedAt - slot * STAGGER_MS) / (float) CAT_MS));
            float a = fade * appear;
            int dy = Math.round((1f - appear) * 8f);
            boolean hover = inGrid && c.contains(mx, my);
            hoverT[index] += ((hover ? 1f : 0f) - hoverT[index]) * Math.min(1f, dt / 70f);
            drawCard(ctx, new Rect(c.x(), c.y() + dy, c.w(), c.h()), index, a, mx, my, now);
        }
        ctx.disableScissor();

        float max = maxScroll();
        if (max > 0) {
            int trackH = bottom - top - 8, sx = wx + ww - 6;
            int thumbH = Math.max(20, Math.round(trackH * (bottom - top) / (bottom - top + max)));
            int thumbY = top + 4 + Math.round((trackH - thumbH) * (scroll / max));
            roundRect(ctx, sx, top + 4, 2, trackH, 1, argb(SURFACE, 0.05f * fade));
            roundRect(ctx, sx, thumbY, 2, thumbH, 1, argb(ACCENT, 0.7f * fade));
        }
    }

    private void drawCard(DrawContext ctx, Rect c, int index, float a, int mx, int my, long now) {
        Module m = modules.get(index);
        int accent = m.category().color;
        float t = clamp01(onT[index]), ht = hoverT[index];
        int lift = Math.round(ht);

        int y = c.y() - lift;
        roundRect(ctx, c.x(), y + 2, c.w(), c.h(), 10, argb(0x000000, (0.10f + 0.08f * ht) * a)); // soft drop
        roundRect(ctx, c.x(), y, c.w(), c.h(), 10, argb(lerpRgb(PANEL, 0xFFFFFF, 0.035f + 0.03f * ht), a));
        if (t > 0.01f) {
            roundRectHGradient(ctx, c.x(), y, c.w(), c.h(), 10, argb(accent, 0.26f * t * a), argb(accent, 0.05f * t * a), true, true);
            roundRect(ctx, c.x() + 3, y + 8, 3, c.h() - 16, 1, argb(accent, t * a));
        }
        long popAge = now - popAt[index];
        if (popAt[index] != 0 && popAge < POP_MS) {
            float p = popAge / (float) POP_MS;
            int rgb = m.isEnabled() ? accent : SUBTEXT;
            Rect s = switchRect(c);
            int rad = Math.round(4 + 34 * easeOut(p));
            int ccx = s.x() + s.w() / 2, ccy = y + c.h() / 2;
            roundRect(ctx, ccx - rad, ccy - rad, rad * 2, rad * 2, rad, argb(rgb, 0.20f * (1f - p) * a));
        }

        int tx = c.x() + 12;
        int textW = moreRect(c).x() - 6 - tx;
        boolean dot = !search.isEmpty();
        if (dot) {
            roundRect(ctx, tx, y + 10, 5, 5, 2, argb(accent, a));
            tx += 9;
            textW -= 9;
        }
        String name = trim(textRenderer, m.name().getString(), textW);
        ctx.drawText(textRenderer, f(Text.literal(name).formatted(Formatting.BOLD)), tx, y + 8,
                argb(lerpRgb(lerpRgb(SUBTEXT, TEXT, 0.75f), TEXT, Math.max(t, ht)), a), false);
        String desc = m.description().getString();
        String d = trim(textRenderer, desc, textW);
        if (d.length() < desc.length() && d.length() > 1) d = d.substring(0, d.length() - 1) + "…";
        ctx.drawText(textRenderer, f(d), c.x() + 12, y + 21, argb(SUBTEXT, 0.85f * a), false);

        // ⋯ settings button: three dots
        Rect more = moreRect(c);
        Rect moreY = new Rect(more.x(), more.y() - lift, more.w(), more.h());
        boolean mh = moreY.contains(mx, my);
        boolean open = paneFor == index;
        if (mh || open) roundRect(ctx, moreY.x(), moreY.y(), moreY.w(), moreY.h(), 8, argb(ACCENT, (open ? 0.35f : 0.22f) * a));
        for (int k = 0; k < 3; k++) {
            roundRect(ctx, moreY.x() + 3 + k * 4, moreY.y() + 7, 2, 2, 1, argb(mh || open ? TEXT : SUBTEXT, a));
        }

        Rect s = switchRect(c);
        drawSwitch(ctx, s.x(), s.y() - lift, onT[index], onV[index], accent, a);
    }

    /** Gradient pill switch; {@code vel} stretches the knob while it travels. */
    private static void drawSwitch(DrawContext ctx, int x, int y, float tRaw, float vel, int accent, float a) {
        float t = clamp01(tRaw);
        roundRect(ctx, x, y, SW_W, SW_H, SW_H / 2, argb(TRACK_OFF, a));
        if (t > 0.01f) {
            roundRectHGradient(ctx, x, y, SW_W, SW_H, SW_H / 2, argb(lerpRgb(accent, ACCENT, 0.3f), t * a),
                    argb(lerpRgb(accent, ACCENT_2, 0.3f), t * a), true, true);
        }
        int knob = SW_H - 4;
        int stretch = Math.min(4, Math.round(Math.abs(vel) * 0.45f));
        int kw = knob + stretch;
        int kx = x + 2 + Math.round(tRaw * (SW_W - knob - 4)) - (vel < 0 ? 0 : stretch / 2);
        kx = Math.max(x + 2, Math.min(kx, x + SW_W - 2 - kw));
        roundRect(ctx, kx, y + 3, kw, knob, knob / 2, argb(0x000000, 0.18f * a));
        roundRect(ctx, kx, y + 2, kw, knob, knob / 2, argb(lerpRgb(0xC9C5D8, 0xFFFFFF, t), a));
    }

    private void drawFooter(DrawContext ctx, float fade) {
        String hint = Text.translatable("bimbimbambam.gui.click.hint").getString();
        String s = trim(textRenderer, hint, contentW() - 2 * PAD);
        ctx.drawText(textRenderer, f(s), contentX() + (contentW() - width(textRenderer, s)) / 2, wy + wh - 15,
                argb(SUBTEXT, 0.6f * fade), false);
    }

    private void drawParticles(DrawContext ctx, long now) {
        particles.removeIf(p -> now - p.born() > PARTICLE_MS);
        for (Particle p : particles) {
            float t = (now - p.born()) / 1000f;
            float life = (now - p.born()) / (float) PARTICLE_MS;
            float x = p.x() + p.vx() * t, y = p.y() + p.vy() * t + 140f * t * t;
            float a = life < 0.6f ? 1f : 1f - (life - 0.6f) / 0.4f;
            float sc = 0.6f + 0.5f * UiFx.backOut(Math.min(1f, life * 4f)) - 0.3f * life;
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(x, y);
            ctx.getMatrices().scale(sc, sc);
            int gw = textRenderer.getWidth(p.glyph());
            ctx.drawText(textRenderer, Text.literal(p.glyph()), -gw / 2, -4, argb(p.rgb(), a), false);
            ctx.getMatrices().popMatrix();
        }
    }

    private void drawPane(DrawContext ctx, float fade, int mx, int my, float dt, long now) {
        BaseScreen p = pane();
        if (closing != null) {
            float k = (now - closing.at()) / (float) PANE_CLOSE_MS;
            if (k >= 1f || p == closing.pane()) closing = null;
            else {
                float e = easeOut(k);
                dimContent(ctx, 0.55f * (1f - e) * fade);
                drawPaneCard(ctx, closing.pane(), closing.x() + Math.round(e * 18), closing.y(), closing.h(), closing.accent(),
                        closing.title(), fade * (1f - e), -1, -1, 0f, now, false);
            }
        }
        if (p == null) return;
        float k = (now - paneOpenedAt) / (float) PANE_MS;
        float e = UiFx.backOut(k);
        dimContent(ctx, 0.55f * easeOut(Math.min(1f, k)) * fade);
        int slide = Math.round((1f - e) * 26f);
        drawPaneCard(ctx, p, paneX() + slide, paneY(), paneViewH(), paneAccent(), paneTitle(),
                fade * easeOut(Math.min(1f, k * 1.6f)), mx, my, dt, now, true);
    }

    private void dimContent(DrawContext ctx, float a) {
        if (a <= 0.01f) return;
        roundRectHGradient(ctx, contentX(), wy, contentW(), wh, RADIUS, argb(PANEL, a * 0.9f), argb(PANEL, a), true, true);
    }

    private void drawPaneCard(DrawContext ctx, BaseScreen p, int x, int y, int viewH, int accent, String title, float fade,
                              int mx, int my, float dt, long now, boolean live) {
        if (fade <= 0.01f) return;
        int totalH = GRAB_H + viewH;
        for (int i = 1; i <= 4; i++) {
            roundRect(ctx, x - i, y - i + 2, PANE_W + 2 * i, totalH + 2 * i, 10 + i, argb(0x000000, 0.08f * fade));
        }
        roundRect(ctx, x - 1, y - 1, PANE_W + 2, totalH + 2, 11, argb(accent, 0.25f * fade));
        roundRect(ctx, x, y, PANE_W, totalH, 10, argb(lerpRgb(PANEL, 0xFFFFFF, 0.02f), fade));
        roundRectHGradient(ctx, x, y, PANE_W, GRAB_H, 10, argb(lerpRgb(SIDEBAR, accent, 0.22f), fade), argb(SIDEBAR, fade), true, false);
        roundRect(ctx, x + 10, y + GRAB_H / 2 - 3, 6, 6, 3, argb(accent, fade));
        ctx.drawText(textRenderer, f(title), x + 21, y + (GRAB_H - 8) / 2 + 1, argb(SUBTEXT, fade), false);
        Rect close = new Rect(x + PANE_W - GRAB_H - 2, y + 1, GRAB_H, GRAB_H - 2);
        boolean ch = live && close.contains(mx, my);
        if (ch) roundRect(ctx, close.x() + 2, close.y() + 2, close.w() - 4, close.h() - 4, 7, argb(WARN, 0.3f * fade));
        ctx.drawText(textRenderer, f("✕"), close.x() + (close.w() - width(textRenderer, "✕")) / 2, y + (GRAB_H - 8) / 2 + 1,
                argb(ch ? TEXT : SUBTEXT, fade), false);

        boolean inside = live && mx >= x && mx < x + PANE_W && my >= y + GRAB_H && my < y + totalH;
        float pageFade = live ? easeOut(Math.min(1f, (now - pageAt) / 150f)) : 1f;
        ctx.enableScissor(x, y + GRAB_H, x + PANE_W, y + totalH);
        p.renderPane(ctx, inside ? mx : -1, inside ? my : -1, fade * pageFade, dt);
        ctx.disableScissor();

        int max = live ? paneMaxScroll() : 0;
        if (max > 0) {
            int trackH = viewH - 16, sx = x + PANE_W - 5;
            int thumbH = Math.max(18, trackH * viewH / (viewH + max));
            int thumbY = y + GRAB_H + 8 + Math.round((trackH - thumbH) * (paneScroll / (float) max));
            roundRect(ctx, sx, y + GRAB_H + 8, 2, trackH, 1, argb(SURFACE, 0.05f * fade));
            roundRect(ctx, sx, thumbY, 2, thumbH, 1, argb(ACCENT, 0.7f * fade));
        }
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }
}
