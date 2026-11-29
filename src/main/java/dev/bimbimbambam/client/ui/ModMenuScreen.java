package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;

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
 * The mod's menu: one window with the module list in a left sidebar and the selected module's
 * settings pane on the right. Modules are grouped by {@link Category}; click a group header to fold it.
 * Left-click a module to open its settings, right-click (or click its switch) to turn it on or off.
 * Panes that are taller than the window scroll.
 *
 * ESC backs out of a sub-pane, then closes; the menu key closes. Settings are saved on close.
 */
public final class ModMenuScreen extends Screen implements BaseScreen.PaneHost {
    private static final int SIDEBAR_W = 128;
    private static final int PANE_W = BaseScreen.PANEL_W;
    private static final int WIN_W = SIDEBAR_W + PANE_W;
    private static final int BRAND_H = 42;
    private static final int ITEM_H = 22;
    /** Rows shrink down to this when the screen is too short for every group expanded. */
    private static final int MIN_ITEM_H = 16;
    private static final int GROUP_H = 16;
    private static final int SIDEBAR_FOOT_H = 20;
    private static final int MARGIN = 12;
    private static final long FADE_MS = 180;
    private static final long PANE_FADE_MS = 140;
    private static final long CLOSE_GUARD_MS = 300;
    private static final int SCROLL_STEP = 16;

    private final List<Module> modules;
    private final ModSettings root;
    private final SettingsStore store;
    /** One root pane per module, then the General pane last. Kept so state survives switching. */
    private final List<BaseScreen> rootPanes = new ArrayList<>();
    private final Deque<BaseScreen> stack = new ArrayDeque<>();
    private final float[] onT;
    private final String version;

    private final long openedAt = Util.getMeasuringTimeMs();
    private long lastFrameMs = openedAt;
    private long paneSwitchedAt = openedAt;
    private int selected;
    private float selectorY = -1;
    private int scroll;

    private int wx, wy, wh;
    private final List<Rect> items = new ArrayList<>();
    private final List<Rect> itemSwitches = new ArrayList<>();
    /** Non-empty categories in display order, with their header rects. */
    private final List<Category> groups = new ArrayList<>();
    private final List<Rect> groupHeaders = new ArrayList<>();
    /** Folded groups; kept for the game session so reopening the menu keeps the layout. */
    private static final EnumSet<Category> COLLAPSED = EnumSet.noneOf(Category.class);
    private int itemH = ITEM_H;
    private Rect generalItem;

    public ModMenuScreen(List<Module> modules, ModSettings root, SettingsStore store) {
        super(Text.literal("bimbimbambam"));
        this.modules = List.copyOf(modules);
        this.root = root;
        this.store = store;
        this.onT = new float[this.modules.size()];
        for (int i = 0; i < onT.length; i++) onT[i] = this.modules.get(i).isEnabled() ? 1f : 0f;
        for (Category c : Category.values()) {
            if (this.modules.stream().anyMatch(m -> m.category() == c)) groups.add(c);
        }
        this.version = FabricLoader.getInstance().getModContainer("bimbimbambam")
                .map(c -> "v" + c.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    private BaseScreen pane() {
        return stack.peek();
    }

    // ---------------------------------------------------------------- layout

    @Override
    protected void init() {
        if (rootPanes.isEmpty()) {
            for (Module m : modules) {
                Screen s = m.createSettingsScreen(this);
                if (!(s instanceof BaseScreen b)) throw new IllegalStateException(m.name().getString() + " pane");
                rootPanes.add(b);
            }
            rootPanes.add(new GeneralSettingsScreen(this, root, store));
            select(0);
        }

        int tallest = 0;
        for (BaseScreen p : rootPanes) tallest = Math.max(tallest, p.paneHeight());
        // Sized for every group expanded, so folding a group does not resize the window.
        int sidebarNeed = BRAND_H + groups.size() * GROUP_H + (modules.size() + 1) * ITEM_H + 10 + SIDEBAR_FOOT_H;
        wh = Math.min(Math.max(tallest, sidebarNeed), height - 2 * MARGIN);
        wx = (width - WIN_W) / 2;
        wy = (height - wh) / 2;

        generalItem = new Rect(wx + 6, wy + wh - SIDEBAR_FOOT_H - ITEM_H - 4, SIDEBAR_W - 12, ITEM_H);
        layoutSidebar();
        layoutPane();
    }

    /** Group headers and module rows; rows of a folded group get a null rect. */
    private void layoutSidebar() {
        items.clear();
        itemSwitches.clear();
        for (int i = 0; i < modules.size(); i++) {
            items.add(null);
            itemSwitches.add(null);
        }
        groupHeaders.clear();

        int visible = 0;
        for (Module m : modules) if (!COLLAPSED.contains(m.category())) visible++;
        int avail = generalItem.y() - 8 - (wy + BRAND_H) - groups.size() * GROUP_H;
        itemH = visible == 0 ? ITEM_H : Math.max(MIN_ITEM_H, Math.min(ITEM_H, avail / visible));

        int y = wy + BRAND_H;
        for (Category c : groups) {
            groupHeaders.add(new Rect(wx + 6, y, SIDEBAR_W - 12, GROUP_H));
            y += GROUP_H;
            if (COLLAPSED.contains(c)) continue;
            for (int i = 0; i < modules.size(); i++) {
                if (modules.get(i).category() != c) continue;
                Rect r = new Rect(wx + 6, y, SIDEBAR_W - 12, itemH);
                items.set(i, r);
                itemSwitches.set(i, new Rect(r.x() + r.w() - 24, r.y() + (itemH - 10) / 2, 18, 10));
                y += itemH;
            }
        }
    }

    private void layoutPane() {
        BaseScreen p = pane();
        if (p == null) return;
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
        p.embed(this, wx + SIDEBAR_W, wy - scroll, stack.size() > 1);
    }

    private int maxScroll() {
        BaseScreen p = pane();
        return p == null ? 0 : Math.max(0, p.paneHeight() - wh);
    }

    private void select(int index) {
        selected = index;
        stack.clear();
        stack.push(rootPanes.get(index));
        scroll = 0;
        paneSwitchedAt = Util.getMeasuringTimeMs();
        if (width > 0) layoutPane();
    }

    // ---------------------------------------------------------------- PaneHost

    @Override
    public void openPane(BaseScreen p) {
        stack.push(p);
        scroll = 0;
        paneSwitchedAt = Util.getMeasuringTimeMs();
        layoutPane();
    }

    @Override
    public void closePane() {
        if (stack.size() > 1) {
            stack.pop();
            scroll = 0;
            paneSwitchedAt = Util.getMeasuringTimeMs();
            layoutPane();
        } else {
            close();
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
            closePane();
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
        BaseScreen p = pane();

        for (int g = 0; g < groupHeaders.size(); g++) {
            if (!groupHeaders.get(g).contains(mx, my)) continue;
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                Category c = groups.get(g);
                if (!COLLAPSED.remove(c)) COLLAPSED.add(c);
                layoutSidebar();
                selectorY = -1;
            }
            return true;
        }
        for (int i = 0; i < items.size(); i++) {
            Rect item = items.get(i);
            if (item == null || !item.contains(mx, my)) continue;
            Module m = modules.get(i);
            boolean onSwitch = itemSwitches.get(i).contains(mx, my);
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && onSwitch)) {
                m.setEnabled(!m.isEnabled());
            } else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && (selected != i || stack.size() > 1)) {
                select(i);
            }
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && generalItem.contains(mx, my)) {
            if (selected != rootPanes.size() - 1 || stack.size() > 1) select(rootPanes.size() - 1);
            return true;
        }
        if (p != null && inPane(mx, my) && p.paneClick(mx, my, button)) return true;
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        BaseScreen p = pane();
        if (p != null && inPane(mx, my)) {
            if (p.paneScroll(mx, my, vertical)) return true;
            if (maxScroll() > 0 && vertical != 0) {
                scroll -= (int) Math.signum(vertical) * SCROLL_STEP;
                layoutPane();
                return true;
            }
        }
        return super.mouseScrolled(mx, my, horizontal, vertical);
    }

    private boolean inPane(double mx, double my) {
        return mx >= wx + SIDEBAR_W && mx < wx + WIN_W && my >= wy && my < wy + wh;
    }

    // ---------------------------------------------------------------- render

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        Ui.smoothFont = root.smoothFont;
        long now = Util.getMeasuringTimeMs();
        float fade = easeOut(Math.min(1f, (now - openedAt) / (float) FADE_MS));
        float dtMs = Math.min(100f, now - lastFrameMs);
        lastFrameMs = now;
        float paneFade = fade * easeOut(Math.min(1f, (now - paneSwitchedAt) / (float) PANE_FADE_MS));

        int slide = Math.round((1f - fade) * 10f);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(0f, slide);

        // Window
        shadow(ctx, wx, wy, WIN_W, wh, fade);
        roundRect(ctx, wx - 1, wy - 1, WIN_W + 2, wh + 2, 7, argb(SURFACE, 0.08f * fade));
        roundRect(ctx, wx, wy, WIN_W, wh, 6, argb(PANEL, 0.97f * fade));
        roundRect(ctx, wx, wy, SIDEBAR_W, wh, 6, argb(SIDEBAR, 0.98f * fade));
        ctx.fill(wx + SIDEBAR_W - 6, wy, wx + SIDEBAR_W, wy + wh, argb(SIDEBAR, 0.98f * fade)); // square inner edge
        ctx.fill(wx + SIDEBAR_W, wy + 8, wx + SIDEBAR_W + 1, wy + wh - 8, argb(SURFACE, 0.06f * fade));

        drawSidebar(ctx, fade, mouseX, mouseY, dtMs);

        // Pane, clipped to the window and scrolled.
        BaseScreen p = pane();
        if (p != null) {
            ctx.enableScissor(wx + SIDEBAR_W + 1, wy, wx + WIN_W, wy + wh);
            boolean inside = inPane(mouseX, mouseY);
            p.renderPane(ctx, inside ? mouseX : -1, inside ? mouseY : -1, paneFade, dtMs);
            ctx.disableScissor();
            drawScrollbar(ctx, fade);
        }

        ctx.getMatrices().popMatrix();
        super.render(ctx, mouseX, mouseY, delta);
    }

    private void drawSidebar(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        // Brand
        int bx = wx + 14;
        roundRect(ctx, bx, wy + 14, 6, 14, 3, argb(ACCENT, fade));
        roundRect(ctx, bx + 2, wy + 20, 6, 10, 3, argb(ACCENT_2, 0.9f * fade));
        ctx.drawText(textRenderer, f(title), bx + 14, wy + 13, argb(TEXT, fade), false);
        ctx.drawText(textRenderer, f(version), bx + 14, wy + 24, argb(SUBTEXT, 0.8f * fade), false);

        // Animated selection highlight; hidden while the selected module's group is folded.
        Rect target = selected < items.size() ? items.get(selected) : generalItem;
        if (target != null) {
            if (selectorY < 0) selectorY = target.y();
            selectorY += (target.y() - selectorY) * Math.min(1f, dtMs / 60f);
            int sy = Math.round(selectorY);
            roundRect(ctx, target.x(), sy, target.w(), target.h(), 4, argb(ACCENT, 0.16f * fade));
            roundRect(ctx, target.x(), sy + 5, 2, target.h() - 10, 1, argb(ACCENT, fade));
        } else {
            selectorY = -1;
        }

        for (int g = 0; g < groups.size(); g++) drawGroupHeader(ctx, fade, mx, my, groups.get(g), groupHeaders.get(g));

        for (int i = 0; i < items.size(); i++) {
            Module m = modules.get(i);
            onT[i] += ((m.isEnabled() ? 1f : 0f) - onT[i]) * Math.min(1f, dtMs / 70f);
            Rect r = items.get(i);
            if (r == null) continue;
            boolean sel = i == selected;
            if (!sel && r.contains(mx, my)) roundRect(ctx, r, argb(SURFACE, 0.05f * fade));
            int color = sel ? TEXT : lerpRgb(SUBTEXT, TEXT, 0.55f + 0.45f * onT[i]);
            String name = trim(textRenderer, m.name().getString(), r.w() - 40);
            ctx.drawText(textRenderer, f(name), r.x() + 10, r.y() + (r.h() - 8) / 2, argb(color, fade), false);

            Rect s = itemSwitches.get(i);
            roundRect(ctx, s.x(), s.y(), s.w(), s.h(), s.h() / 2, argb(lerpRgb(TRACK_OFF, GOOD, onT[i]), fade));
            int knobX = s.x() + 2 + Math.round(onT[i] * (s.w() - 10));
            roundRect(ctx, knobX, s.y() + 2, 6, 6, 3, argb(0xFFFFFF, fade));
        }

        // General entry + footer hint
        ctx.fill(wx + 14, generalItem.y() - 4, wx + SIDEBAR_W - 14, generalItem.y() - 3, argb(SURFACE, 0.06f * fade));
        boolean genSel = selected == rootPanes.size() - 1;
        if (!genSel && generalItem.contains(mx, my)) roundRect(ctx, generalItem, argb(SURFACE, 0.05f * fade));
        ctx.drawText(textRenderer, f("⚙ " + Text.translatable("bimbimbambam.gui.section.general").getString()),
                generalItem.x() + 10, generalItem.y() + 7, argb(genSel ? TEXT : SUBTEXT, fade), false);

        String hint = trim(textRenderer, Text.translatable("bimbimbambam.gui.sidebar.hint").getString(), SIDEBAR_W - 20);
        ctx.drawText(textRenderer, f(hint), wx + 12, wy + wh - SIDEBAR_FOOT_H + 6, argb(SUBTEXT, 0.6f * fade), false);
    }

    /** Group header: colored dot, name, enabled count and a fold chevron. */
    private void drawGroupHeader(DrawContext ctx, float fade, int mx, int my, Category c, Rect h) {
        boolean folded = COLLAPSED.contains(c);
        boolean hover = h.contains(mx, my);
        int on = 0, total = 0;
        boolean holdsSelected = false;
        for (int i = 0; i < modules.size(); i++) {
            if (modules.get(i).category() != c) continue;
            total++;
            if (modules.get(i).isEnabled()) on++;
            if (i == selected) holdsSelected = true;
        }

        int ty = h.y() + (h.h() - 8) / 2;
        roundRect(ctx, h.x() + 4, h.y() + h.h() / 2 - 2, 4, 4, 2, argb(c.color, fade));
        String label = Text.translatable(c.translationKey()).getString();
        int labelColor = hover || (folded && holdsSelected) ? TEXT : SUBTEXT;
        ctx.drawText(textRenderer, f(label), h.x() + 12, ty, argb(labelColor, fade), false);

        String chevron = folded ? "▸" : "▾";
        int chevronX = h.x() + h.w() - 6 - width(textRenderer, chevron);
        ctx.drawText(textRenderer, f(chevron), chevronX, ty, argb(hover ? TEXT : SUBTEXT, fade), false);

        String count = on + "/" + total;
        int countColor = on > 0 ? GOOD : SUBTEXT;
        ctx.drawText(textRenderer, f(count), chevronX - 6 - width(textRenderer, count), ty,
                argb(countColor, (on > 0 ? 0.9f : 0.6f) * fade), false);
    }

    private void drawScrollbar(DrawContext ctx, float fade) {
        int max = maxScroll();
        if (max <= 0) return;
        int trackH = wh - 16;
        int thumbH = Math.max(18, trackH * wh / (wh + max));
        int thumbY = wy + 8 + Math.round((trackH - thumbH) * (scroll / (float) max));
        int x = wx + WIN_W - 5;
        roundRect(ctx, x, wy + 8, 2, trackH, 1, argb(SURFACE, 0.05f * fade));
        roundRect(ctx, x, thumbY, 2, thumbH, 1, argb(ACCENT, 0.7f * fade));
    }
}
