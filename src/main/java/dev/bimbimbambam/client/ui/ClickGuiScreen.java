package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.Theme;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.module.ConfigModule;
import dev.bimbimbambam.client.module.Module;
import dev.bimbimbambam.client.module.hud.HudModule;
import dev.bimbimbambam.client.module.option.Option;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/**
 * The client menu: a window with a sidebar (logo, one page per {@link Category}, CLIENT, and the
 * HUD editor button) and a main area with a searchable grid of module cards. A card's switch
 * (or a left-click anywhere on it) toggles the module; its "⋯" button or a right-click opens the
 * module's settings inside the same window. Typing anywhere searches every module.
 */
public final class ClickGuiScreen extends BaseScreen {
    private static final int RADIUS = 10, NAV_H = 20, CARD_H = 42, CARD_GAP = 6;
    private static final long OPEN_MS = 220, CARD_IN_MS = 240, CARD_STAGGER_MS = 22;
    /** Pages: every category, then CLIENT. */
    private static final int CLIENT_TAB = Category.values().length;
    private static final Icon[] TAB_ICONS = {Icon.HUD, Icon.VISUAL, Icon.UTILITY, Icon.CLIENT};
    /** Remembered across openings. */
    private static int lastTab;

    private final List<Module> modules;
    private final List<HudModule<?>> hudElements;
    private final float[] switchT, hoverT;
    private final List<Option> clientOptions;
    private final float[] clientKnobs;
    private final String version;

    private int tab = lastTab;
    /** Module whose settings are open in the main area, or null for the card grid. */
    private ConfigModule<?> detail;
    private List<Option> detailOptions = List.of();
    private float[] detailKnobs = new float[0];

    private final StringBuilder query = new StringBuilder();
    private boolean searchFocused;

    private long pageAt = Util.getMeasuringTimeMs();
    private float scroll, scrollTarget, navY = -1;
    private long lastFrame = Util.getMeasuringTimeMs();

    private Rect win, side, content, search, editorButton, backButton;
    private final List<Rect> navRects = new ArrayList<>();

    public ClickGuiScreen(List<Module> modules, List<HudModule<?>> hudElements, ModSettings root, SettingsStore store) {
        super(Text.literal("bambam"), null, root, store);
        this.modules = List.copyOf(modules);
        this.hudElements = List.copyOf(hudElements);
        this.switchT = new float[this.modules.size()];
        this.hoverT = new float[this.modules.size()];
        for (int i = 0; i < switchT.length; i++) switchT[i] = this.modules.get(i).isEnabled() ? 1f : 0f;

        Theme.ThemeSettings theme = root.theme;
        this.clientOptions = List.of(
                Option.key(KeySlot.MENU),
                Option.color("bimbimbambam.opt.theme.accent", () -> theme.accent, v -> {
                    theme.accent = v;
                    Ui.applyTheme(theme);
                }),
                Option.choice("bimbimbambam.opt.theme.mode", Theme.Mode.values(), () -> theme.mode, v -> theme.mode = v),
                Option.integer("bimbimbambam.opt.theme.speed", 1, 20, 1, "bimbimbambam.opt.value.seconds",
                        () -> theme.speed, v -> theme.speed = v),
                Option.bool("bimbimbambam.opt.theme.font", () -> theme.customFont, v -> {
                    theme.customFont = v;
                    Ui.applyTheme(theme);
                }));
        this.clientKnobs = new float[clientOptions.size()];
        this.version = FabricLoader.getInstance().getModContainer("bimbimbambam")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    // ------------------------------------------------------------ layout

    // BaseScreen's panel layout is unused: this screen lays itself out in init().
    @Override
    protected int contentHeight() {
        return 0;
    }

    @Override
    protected void layoutContent(int top) { }

    @Override
    protected Text subtitle() {
        return Text.empty();
    }

    @Override
    protected Text hint() {
        return Text.empty();
    }

    @Override
    protected void init() {
        int w = Math.max(300, Math.min(440, width - 24));
        int h = Math.max(200, Math.min(270, height - 24));
        win = new Rect((width - w) / 2, (height - h) / 2, w, h);
        int sideW = w < 340 ? 86 : 104;
        side = new Rect(win.x(), win.y(), sideW, h);

        navRects.clear();
        for (int i = 0; i <= CLIENT_TAB; i++) {
            navRects.add(new Rect(side.x() + 7, side.y() + 50 + i * (NAV_H + 3), side.w() - 14, NAV_H));
        }
        editorButton = new Rect(side.x() + 8, side.y() + h - 30, side.w() - 16, 20);

        int mainX = side.x() + side.w();
        int mainW = win.w() - side.w();
        int searchW = Math.min(118, mainW / 2 - 10);
        search = new Rect(mainX + mainW - 12 - searchW, win.y() + 12, searchW, 18);
        backButton = new Rect(mainX + 10, win.y() + 12, 14, 18);
        content = new Rect(mainX + 12, win.y() + 44, mainW - 24, h - 44 - 10);
        clampScroll();
        scroll = scrollTarget;
    }

    /** Exposed for the client gametest: a sidebar page's button. */
    public Rect navRect(int page) {
        return navRects.get(page);
    }

    /** Exposed for the client gametest: the i-th visible module card. */
    public Rect cardRect(int i) {
        return card(i);
    }

    /** Exposed for the client gametest. */
    public Rect editorButton() {
        return editorButton;
    }

    private boolean searching() {
        return query.length() > 0 && detail == null;
    }

    /** Cards shown now: the search hits across every page, or the current page's modules. */
    private List<Module> visibleModules() {
        List<Module> list = new ArrayList<>();
        if (searching()) {
            String q = query.toString().toLowerCase(Locale.ROOT);
            for (Module m : modules) {
                if (m.name().getString().toLowerCase(Locale.ROOT).contains(q)
                        || m.description().getString().toLowerCase(Locale.ROOT).contains(q)) list.add(m);
            }
            return list;
        }
        if (tab == CLIENT_TAB) return list;
        Category category = Category.values()[tab];
        for (Module m : modules) if (m.category() == category) list.add(m);
        return list;
    }

    private int columns() {
        return content.w() >= 250 ? 2 : 1;
    }

    private Rect card(int i) {
        int cols = columns();
        int cw = (content.w() - CARD_GAP * (cols - 1)) / cols;
        int x = content.x() + (i % cols) * (cw + CARD_GAP);
        int y = content.y() + (i / cols) * (CARD_H + CARD_GAP) - Math.round(scroll);
        return new Rect(x, y, cw, CARD_H);
    }

    /** Option rows of the CLIENT page or the open module, at their scrolled position. */
    private Rect row(int i) {
        return new Rect(content.x(), content.y() + i * ROW_H - Math.round(scroll), content.w(), ROW_H);
    }

    private int pageHeight() {
        if (detail != null) return (detailOptions.size() + 1) * ROW_H;
        if (!searching() && tab == CLIENT_TAB) return clientOptions.size() * ROW_H + 40;
        int rows = (visibleModules().size() + columns() - 1) / columns();
        return Math.max(0, rows * (CARD_H + CARD_GAP) - CARD_GAP);
    }

    private void clampScroll() {
        if (content == null) return;
        scrollTarget = Math.max(0, Math.min(Math.max(0, pageHeight() - content.h()), scrollTarget));
    }

    private void resetPage() {
        scroll = scrollTarget = 0;
        pageAt = Util.getMeasuringTimeMs();
    }

    private void openDetail(Module m) {
        if (!(m instanceof ConfigModule<?> cm)) {
            open(m.createSettingsScreen(this));
            return;
        }
        detail = cm;
        detailOptions = cm.options();
        detailKnobs = new float[detailOptions.size() + 1];
        detailKnobs[0] = cm.isEnabled() ? 1f : 0f;
        for (int i = 0; i < detailOptions.size(); i++) {
            if (detailOptions.get(i) instanceof Option.Bool b) detailKnobs[i + 1] = b.get().getAsBoolean() ? 1f : 0f;
        }
        searchFocused = false;
        resetPage();
    }

    private void closeDetail() {
        store.save(root);
        detail = null;
        resetPage();
    }

    // ------------------------------------------------------------ input

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        boolean left = button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
        searchFocused = left && detail == null && search.contains(mx, my);
        if (searchFocused) return true;

        for (int i = 0; i < navRects.size(); i++) {
            if (left && navRects.get(i).contains(mx, my)) {
                if (tab != i || detail != null || query.length() > 0) {
                    tab = lastTab = i;
                    detail = null;
                    query.setLength(0);
                    resetPage();
                }
                return true;
            }
        }
        if (left && editorButton.contains(mx, my)) {
            store.save(root);
            open(new HudEditorScreen(this, root, store, hudElements));
            return true;
        }
        if (detail != null && left && backButton.contains(mx, my)) {
            closeDetail();
            return true;
        }
        if (!content.contains(mx, my)) return false;

        if (detail != null) {
            if (row(0).contains(mx, my)) {
                if (!left) return false;
                detail.setEnabled(!detail.isEnabled());
                return true;
            }
            for (int i = 0; i < detailOptions.size(); i++) {
                if (clickOption(row(i + 1), detailOptions.get(i), mx, my, button)) return true;
            }
            return false;
        }
        if (!searching() && tab == CLIENT_TAB) {
            for (int i = 0; i < clientOptions.size(); i++) {
                if (clickOption(row(i), clientOptions.get(i), mx, my, button)) return true;
            }
            return false;
        }

        List<Module> list = visibleModules();
        for (int i = 0; i < list.size(); i++) {
            Rect c = card(i);
            if (!c.contains(mx, my)) continue;
            Module m = list.get(i);
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT || left && dotsRect(c).contains(mx, my)) openDetail(m);
            else if (left) m.setEnabled(!m.isEnabled());
            else return false;
            return true;
        }
        return false;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        if (!content.contains(mx, my)) return false;
        if (detail != null) {
            for (int i = 0; i < detailOptions.size(); i++) {
                if (scrollOption(row(i + 1), detailOptions.get(i), mx, my, vertical)) return true;
            }
        } else if (!searching() && tab == CLIENT_TAB) {
            for (int i = 0; i < clientOptions.size(); i++) {
                if (scrollOption(row(i), clientOptions.get(i), mx, my, vertical)) return true;
            }
        }
        scrollTarget -= (float) vertical * 28;
        clampScroll();
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (listening() != null) return super.keyPressed(input);
        int key = input.key();
        if (searchFocused) {
            switch (key) {
                case GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> searchFocused = false;
                case GLFW.GLFW_KEY_BACKSPACE -> {
                    if (query.length() > 0) {
                        query.setLength(query.length() - 1);
                        resetPage();
                    }
                }
                default -> { }
            }
            return true; // the menu key types into the box instead of closing the menu
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (detail != null) {
                closeDetail();
                return true;
            }
            if (query.length() > 0) {
                query.setLength(0);
                resetPage();
                return true;
            }
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean charTyped(CharInput input) {
        if (listening() != null || detail != null || !input.isValidChar()) return false;
        String s = input.asString();
        if (s.isBlank() && query.length() == 0) return false;
        // Type anywhere to search.
        searchFocused = true;
        if (query.length() < 24) {
            query.append(s);
            resetPage();
        }
        return true;
    }

    // ------------------------------------------------------------ render

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        long now = Util.getMeasuringTimeMs();
        float dt = Math.min(100f, now - lastFrame);
        lastFrame = now;
        float open = easeOut(Math.min(1f, (now - openedAt()) / (float) OPEN_MS));
        scroll = approach(scroll, scrollTarget, dt);

        float s = 0.96f + 0.04f * open;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(width / 2f, height / 2f);
        ctx.getMatrices().scale(s, s);
        ctx.getMatrices().translate(-width / 2f, -height / 2f);

        shadow(ctx, win, RADIUS, open);
        round(ctx, win, RADIUS, argb(PANEL, GLASS * open));
        drawSidebar(ctx, open, mx, my, dt, now);
        drawHeader(ctx, open, mx, my, now);

        ctx.enableScissor(content.x() - 2, content.y(), content.x() + content.w() + 2, content.y() + content.h());
        if (detail != null) drawDetail(ctx, open, mx, my, dt);
        else if (!searching() && tab == CLIENT_TAB) drawClient(ctx, open, mx, my, dt);
        else drawCards(ctx, open, mx, my, dt, now);
        ctx.disableScissor();
        // Soft edges where the list scrolls under the header and the window bottom.
        if (scroll > 1) ctx.fillGradient(content.x() - 2, content.y(), content.x() + content.w() + 2, content.y() + 8,
                argb(PANEL, 0.5f * open), argb(PANEL, 0f));
        if (scroll < Math.max(0, pageHeight() - content.h()) - 1) ctx.fillGradient(content.x() - 2,
                content.y() + content.h() - 12, content.x() + content.w() + 2, content.y() + content.h(),
                argb(PANEL, 0f), argb(PANEL, 0.5f * open));
        drawScrollbar(ctx, open);
        drawToast(ctx, open);
        outline(ctx, win, SURFACE, SURFACE, 0.06f * open);

        ctx.getMatrices().popMatrix();
    }

    private void drawSidebar(DrawContext ctx, float a, int mx, int my, float dt, long now) {
        round(ctx, side, RADIUS, argb(PANEL_2, 0.45f * a));
        ctx.fill(side.x() + side.w() - RADIUS, side.y(), side.x() + side.w(), side.y() + side.h(), argb(PANEL_2, 0.45f * a));
        ctx.fill(side.x() + side.w() - 1, side.y() + 8, side.x() + side.w(), side.y() + side.h() - 8, argb(SURFACE, 0.05f * a));

        // Logo: gradient letters, slightly enlarged, and the version below.
        String logo = "bambam";
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(side.x() + 12, side.y() + 13);
        ctx.getMatrices().scale(1.5f, 1.5f);
        int x = 0;
        for (int i = 0; i < logo.length(); i++) {
            String ch = String.valueOf(logo.charAt(i));
            uiText(ctx, textRenderer, ch, x, 0, argb(Theme.color(root.theme, i * 0.07f, now), a), true);
            x += uiWidth(textRenderer, ch);
        }
        ctx.getMatrices().popMatrix();
        uiText(ctx, textRenderer, "v" + version, side.x() + 13, side.y() + 30, argb(SUBTEXT, 0.8f * a), false);

        // Nav: a highlight that slides between items.
        int active = searching() ? -1 : tab;
        if (active >= 0) {
            float target = navRects.get(active).y();
            navY = navY < 0 ? target : approach(navY, target, dt * 0.8f);
            Rect r = navRects.get(active);
            int y = Math.round(navY);
            round(ctx, r.x(), y, r.w(), r.h(), 5, argb(ACCENT, 0.14f * a));
            round(ctx, r.x(), y + 5, 2, r.h() - 10, 1, argb(ACCENT, a));
        }
        for (int i = 0; i < navRects.size(); i++) {
            Rect r = navRects.get(i);
            boolean on = i == active, hover = r.contains(mx, my);
            if (hover && !on) round(ctx, r, 5, argb(SURFACE, 0.05f * a));
            int color = on ? ACCENT : hover ? TEXT : SUBTEXT;
            icon(ctx, TAB_ICONS[i], r.x() + 8, r.y() + 6, argb(color, a));
            Text label = Text.translatable(i == CLIENT_TAB ? "bimbimbambam.category.client" : Category.values()[i].translationKey());
            String str = uiTrim(textRenderer, label.getString(), r.w() - 40);
            uiText(ctx, textRenderer, str, r.x() + 22, r.y() + 6, argb(on ? TEXT : color, a), false);
            if (i < CLIENT_TAB) {
                Category cat = Category.values()[i];
                long count = modules.stream().filter(m -> m.category() == cat && m.isEnabled()).count();
                if (count > 0) {
                    String n = String.valueOf(count);
                    uiText(ctx, textRenderer, n, r.x() + r.w() - 7 - uiWidth(textRenderer, n), r.y() + 6,
                            argb(on ? ACCENT : SUBTEXT, 0.9f * a), false);
                }
            }
        }

        // HUD editor button.
        boolean hover = editorButton.contains(mx, my);
        round(ctx, editorButton, 5, argb(ACCENT, (hover ? 0.95f : 0.80f) * a));
        hGradient(ctx, editorButton.x() + 3, editorButton.y(), editorButton.w() - 6, 1, 0xFFFFFF, 0xFFFFFF, 0.3f * a);
        Text label = Text.translatable("bimbimbambam.gui.hud_editor");
        String str = uiTrim(textRenderer, label.getString(), editorButton.w() - 24);
        int tw = 12 + uiWidth(textRenderer, str);
        int bx = editorButton.x() + (editorButton.w() - tw) / 2;
        icon(ctx, Icon.MOVE, bx, editorButton.y() + 6, argb(ON_ACCENT, a));
        uiText(ctx, textRenderer, str, bx + 12, editorButton.y() + 6, argb(ON_ACCENT, a), false);
    }

    private void drawHeader(DrawContext ctx, float a, int mx, int my, long now) {
        int x = content.x();
        Text title, sub;
        if (detail != null) {
            boolean hover = backButton.contains(mx, my);
            if (hover) round(ctx, backButton, 4, argb(SURFACE, 0.08f * a));
            icon(ctx, Icon.BACK, backButton.x() + 3, backButton.y() + 5, argb(hover ? ACCENT : SUBTEXT, a));
            x = backButton.x() + backButton.w() + 6;
            title = detail.name();
            sub = detail.description();
        } else if (searching()) {
            title = Text.translatable("bimbimbambam.gui.search.title");
            sub = Text.translatable("bimbimbambam.gui.search.count", visibleModules().size());
        } else if (tab == CLIENT_TAB) {
            title = Text.translatable("bimbimbambam.category.client");
            sub = Text.translatable("bimbimbambam.gui.client.subtitle");
        } else {
            List<Module> list = visibleModules();
            title = Text.translatable(Category.values()[tab].translationKey());
            sub = Text.translatable("bimbimbambam.gui.main.badge", list.stream().filter(Module::isEnabled).count(), list.size());
        }
        int maxW = (detail == null ? search.x() - 8 : content.x() + content.w()) - x;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x, win.y() + 12);
        ctx.getMatrices().scale(1.25f, 1.25f);
        uiText(ctx, textRenderer, uiTrim(textRenderer, title.getString(), Math.round(maxW / 1.25f)), 0, 0, argb(TEXT, a), true);
        ctx.getMatrices().popMatrix();
        uiText(ctx, textRenderer, uiTrim(textRenderer, sub.getString(), maxW), x, win.y() + 27, argb(SUBTEXT, a), false);

        if (detail == null) drawSearch(ctx, a, mx, my, now);
        ctx.fill(content.x(), win.y() + 40, content.x() + content.w(), win.y() + 41, argb(SURFACE, 0.05f * a));
    }

    private void drawSearch(DrawContext ctx, float a, int mx, int my, long now) {
        boolean hover = search.contains(mx, my);
        round(ctx, search, 9, argb(SURFACE, (searchFocused ? 0.10f : hover ? 0.08f : 0.05f) * a));
        if (searchFocused) outline(ctx, search, ACCENT, ACCENT_2, 0.6f * a);
        icon(ctx, Icon.SEARCH, search.x() + 7, search.y() + 5, argb(searchFocused ? ACCENT : SUBTEXT, a));
        int tx = search.x() + 19, maxW = search.w() - 26;
        if (query.length() == 0 && !searchFocused) {
            uiText(ctx, textRenderer, uiTrim(textRenderer, Text.translatable("bimbimbambam.gui.search").getString(), maxW),
                    tx, search.y() + 5, argb(SUBTEXT, 0.8f * a), false);
        } else {
            String q = query.toString();
            while (uiWidth(textRenderer, q) > maxW - 3 && q.length() > 1) q = q.substring(1);
            uiText(ctx, textRenderer, q, tx, search.y() + 5, argb(TEXT, a), false);
            if (searchFocused && now / 500 % 2 == 0) {
                int cx = tx + uiWidth(textRenderer, q) + 1;
                ctx.fill(cx, search.y() + 4, cx + 1, search.y() + 13, argb(ACCENT, a));
            }
        }
    }

    private void drawCards(DrawContext ctx, float a, int mx, int my, float dt, long now) {
        List<Module> list = visibleModules();
        boolean inside = content.contains(mx, my);
        if (list.isEmpty()) {
            Text empty = Text.translatable(searching() ? "bimbimbambam.gui.search.none" : "bimbimbambam.gui.main.empty");
            uiText(ctx, textRenderer, empty, content.x() + (content.w() - uiWidth(textRenderer, empty)) / 2,
                    content.y() + 30, argb(SUBTEXT, a), false);
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int g = modules.indexOf(m);
            Rect c = card(i);
            boolean hover = inside && c.contains(mx, my);
            switchT[g] = approach(switchT[g], m.isEnabled() ? 1f : 0f, dt);
            hoverT[g] = approach(hoverT[g], hover ? 1f : 0f, dt);
            if (c.y() + c.h() < content.y() || c.y() > content.y() + content.h()) continue;

            float in = easeOut(Math.max(0f, Math.min(1f, (now - pageAt - i * CARD_STAGGER_MS) / (float) CARD_IN_MS)));
            if (in <= 0f) continue;
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(0, Math.round((1f - in) * 10f));
            drawCard(ctx, a * in, hover ? mx : -1, hover ? my : -1, c, m, switchT[g], hoverT[g]);
            ctx.getMatrices().popMatrix();
        }
    }

    private Rect dotsRect(Rect c) {
        return new Rect(c.x() + c.w() - 22, c.y() + c.h() - 15, 16, 11);
    }

    private void drawCard(DrawContext ctx, float a, int mx, int my, Rect c, Module m, float on, float hover) {
        round(ctx, c, 7, argb(SURFACE, (0.04f + 0.035f * hover) * a));
        if (on > 0.01f) {
            round(ctx, c, 7, argb(ACCENT, 0.06f * on * a));
            outline(ctx, c, ACCENT, ACCENT_2, 0.55f * on * a);
        } else {
            outline(ctx, c, SURFACE, SURFACE, 0.05f * a);
        }

        // Icon tile with the module's initial.
        Rect tile = new Rect(c.x() + 8, c.y() + 10, 22, 22);
        round(ctx, tile, 6, argb(lerpRgb(TRACK_OFF, ACCENT, on), (0.55f + 0.45f * on) * a));
        if (on > 0.01f) hGradient(ctx, tile.x() + 3, tile.y(), tile.w() - 6, 1, 0xFFFFFF, 0xFFFFFF, 0.35f * on * a);
        String name = m.name().getString();
        String initial = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
        uiText(ctx, textRenderer, initial, tile.x() + (tile.w() - uiWidth(textRenderer, initial)) / 2 + 1, tile.y() + 7,
                argb(lerpRgb(TEXT, ON_ACCENT, on), a), false);

        int tx = c.x() + 37;
        uiText(ctx, textRenderer, ellipsize(name, c.w() - 37 - 34), tx, c.y() + 10, argb(TEXT, a), false);
        uiText(ctx, textRenderer, ellipsize(m.description().getString(), c.w() - 37 - 24), tx, c.y() + 23,
                argb(SUBTEXT, 0.9f * a), false);

        toggle(ctx, new Rect(c.x() + c.w() - 30, c.y() + 8, 22, 12), on, a);
        Rect dots = dotsRect(c);
        boolean dh = dots.contains(mx, my);
        if (dh) round(ctx, dots, 4, argb(SURFACE, 0.12f * a));
        icon(ctx, Icon.DOTS, dots.x() + 4, dots.y() + 1, argb(dh ? ACCENT : SUBTEXT, a));
    }

    private String ellipsize(String s, int maxW) {
        if (uiWidth(textRenderer, s) <= maxW) return s;
        return uiTrim(textRenderer, s, maxW - uiWidth(textRenderer, "…")).stripTrailing() + "…";
    }

    private void drawDetail(DrawContext ctx, float a, int mx, int my, float dt) {
        float in = easeOut(Math.min(1f, (Util.getMeasuringTimeMs() - pageAt) / (float) CARD_IN_MS));
        a *= in;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(Math.round((1f - in) * 12f), 0);
        Rect enabled = row(0);
        detailKnobs[0] = approach(detailKnobs[0], detail.isEnabled() ? 1f : 0f, dt);
        drawRowBase(ctx, a, mx, my, enabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.enabled.desc");
        drawSwitch(ctx, a, controlAt(enabled, 24, 12), detailKnobs[0]);
        ctx.fill(content.x() + 8, enabled.y() + ROW_H - 1, content.x() + content.w() - 8, enabled.y() + ROW_H,
                argb(SURFACE, 0.05f * a));
        for (int i = 0; i < detailOptions.size(); i++) {
            detailKnobs[i + 1] = drawOption(ctx, a, mx, my, row(i + 1), detailOptions.get(i), detailKnobs[i + 1], dt);
        }
        if (detailOptions.isEmpty()) {
            Text none = Text.translatable("bimbimbambam.gui.no_options");
            uiText(ctx, textRenderer, none, content.x() + 8, row(1).y() + 9, argb(SUBTEXT, a), false);
        }
        ctx.getMatrices().popMatrix();
    }

    private void drawClient(DrawContext ctx, float a, int mx, int my, float dt) {
        for (int i = 0; i < clientOptions.size(); i++) {
            clientKnobs[i] = drawOption(ctx, a, mx, my, row(i), clientOptions.get(i), clientKnobs[i], dt);
        }
        // Theme preview strip and credits.
        int y = row(clientOptions.size()).y() + 10;
        long now = Util.getMeasuringTimeMs();
        int w = content.w() - 16;
        for (int i = 0; i < w; i += 2) {
            ctx.fill(content.x() + 8 + i, y, content.x() + 10 + i, y + 4,
                    argb(Theme.color(root.theme, i / (float) w, now), 0.9f * a));
        }
        Text about = Text.translatable("bimbimbambam.gui.about", version, keyName(root.menuKey));
        uiText(ctx, textRenderer, about, content.x() + 8, y + 12, argb(SUBTEXT, 0.8f * a), false);
    }

    private void drawScrollbar(DrawContext ctx, float a) {
        int max = Math.max(0, pageHeight() - content.h());
        if (max <= 0) return;
        int trackH = content.h();
        int thumbH = Math.max(14, trackH * content.h() / (content.h() + max));
        int thumbY = content.y() + Math.round((trackH - thumbH) * (scroll / max));
        int x = content.x() + content.w() + 5;
        round(ctx, x, thumbY, 2, thumbH, 1, argb(ACCENT, 0.7f * a));
    }

    /** Key-capture hint or a notice, as a pill at the bottom of the window. */
    private void drawToast(DrawContext ctx, float a) {
        Text line = notice();
        int color = WARN;
        if (line == null && listening() != null) {
            line = Text.translatable("bimbimbambam.gui.hint.listening");
            color = ACCENT;
        }
        if (line == null) return;
        int w = uiWidth(textRenderer, line) + 20;
        int x = content.x() + (content.w() - w) / 2, y = win.y() + win.h() - 24;
        shadow(ctx, new Rect(x, y, w, 16), 8, a * 0.6f);
        round(ctx, x, y, w, 16, 8, argb(PANEL_2, 0.92f * a));
        outline(ctx, new Rect(x, y, w, 16), color, color, 0.6f * a);
        uiText(ctx, textRenderer, line, x + 10, y + 4, argb(color, a), false);
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) { }
}
