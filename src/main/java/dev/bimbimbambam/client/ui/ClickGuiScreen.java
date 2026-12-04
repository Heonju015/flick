package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.Theme;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.module.Module;
import dev.bimbimbambam.client.module.hud.HudModule;
import dev.bimbimbambam.client.module.option.Option;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/**
 * Top-level menu. One tab per {@link Category} with a scrollable list of module cards
 * (left-click toggles, right-click opens settings), plus a CLIENT tab for the menu key,
 * the HUD editor and the theme.
 */
public final class ClickGuiScreen extends BaseScreen {
    private static final int TAB_H = 16, TABS_BLOCK = 24;
    private static final int CARD_H = 32, CARD_GAP = 6, CARD_STRIDE = CARD_H + CARD_GAP;
    /** Tabs: every category, then CLIENT. */
    private static final int CLIENT_TAB = Category.values().length;
    /** Remembered across openings. */
    private static int lastTab;

    private final List<Module> modules;
    private final List<HudModule<?>> hudElements;
    private final float[] pillT;
    private final List<Option> clientOptions;
    private final float[] clientKnobs;

    private int tab = lastTab;
    private int visibleCards;
    private float scroll, scrollTarget;
    private Rect listRect;
    private final List<Rect> tabRects = new ArrayList<>();
    private final List<Rect> clientRows = new ArrayList<>();
    private Rect editorRow, editorButton;

    public ClickGuiScreen(List<Module> modules, List<HudModule<?>> hudElements, ModSettings root, SettingsStore store) {
        super(Text.literal("bimbimbambam"), null, root, store);
        this.modules = List.copyOf(modules);
        this.hudElements = List.copyOf(hudElements);
        this.pillT = new float[this.modules.size()];
        for (int i = 0; i < pillT.length; i++) pillT[i] = this.modules.get(i).isEnabled() ? 1f : 0f;

        Theme.ThemeSettings theme = root.theme;
        this.clientOptions = List.of(
                Option.key(KeySlot.MENU),
                Option.color("bimbimbambam.opt.theme.accent", () -> theme.accent, v -> {
                    theme.accent = v;
                    Ui.applyTheme(theme);
                }),
                Option.choice("bimbimbambam.opt.theme.mode", Theme.Mode.values(), () -> theme.mode, v -> theme.mode = v),
                Option.integer("bimbimbambam.opt.theme.speed", 1, 20, 1, "bimbimbambam.opt.value.seconds",
                        () -> theme.speed, v -> theme.speed = v));
        this.clientKnobs = new float[clientOptions.size()];
    }

    private List<Module> tabModules() {
        List<Module> list = new ArrayList<>();
        if (tab == CLIENT_TAB) return list;
        Category category = Category.values()[tab];
        for (Module m : modules) if (m.category() == category) list.add(m);
        return list;
    }

    private int clientRowsHeight() {
        return (clientOptions.size() + 1) * ROW_H;
    }

    @Override
    protected int contentHeight() {
        // Fit as many cards as the window allows (3..6), but never less than the CLIENT rows.
        int free = height - HEADER_H - FOOTER_H - TABS_BLOCK - 24;
        visibleCards = Math.max(3, Math.min(6, free / CARD_STRIDE));
        return TABS_BLOCK + Math.max(visibleCards * CARD_STRIDE, clientRowsHeight()) + 4;
    }

    @Override
    protected void layoutContent(int top) {
        tabRects.clear();
        int count = CLIENT_TAB + 1;
        int inner = PANEL_W - 2 * (PAD - 4);
        int tw = inner / count;
        for (int i = 0; i < count; i++) {
            tabRects.add(new Rect(px + PAD - 4 + i * tw, top + 4, tw - 2, TAB_H));
        }
        int listTop = top + TABS_BLOCK;
        listRect = new Rect(px + PAD - 4, listTop, inner, Math.max(visibleCards * CARD_STRIDE, clientRowsHeight()));

        clientRows.clear();
        for (int i = 0; i < clientOptions.size(); i++) clientRows.add(rowAt(listTop + i * ROW_H));
        editorRow = rowAt(listTop + clientOptions.size() * ROW_H);
        editorButton = controlAt(editorRow, 90, 16);
        clampScroll();
        scroll = scrollTarget;
    }

    private int maxScroll() {
        int content = tabModules().size() * CARD_STRIDE;
        return Math.max(0, content - listRect.h());
    }

    private void clampScroll() {
        scrollTarget = Math.max(0, Math.min(maxScroll(), scrollTarget));
    }

    /** Card rect at its scrolled position. */
    private Rect card(int indexInTab) {
        int y = listRect.y() + indexInTab * CARD_STRIDE - Math.round(scroll);
        return new Rect(listRect.x(), y, listRect.w(), CARD_H);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.main.subtitle");
    }

    @Override
    protected Text badge() {
        long on = modules.stream().filter(Module::isEnabled).count();
        return Text.translatable("bimbimbambam.gui.main.badge", on, modules.size());
    }

    @Override
    protected Text hint() {
        return tab == CLIENT_TAB
                ? Text.translatable("bimbimbambam.gui.options.hint", keyName(root.menuKey))
                : Text.translatable("bimbimbambam.gui.main.hint", keyName(root.menuKey));
    }

    // ------------------------------------------------------------ input

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        for (int i = 0; i < tabRects.size(); i++) {
            if (tabRects.get(i).contains(mx, my) && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                if (tab != i) {
                    tab = lastTab = i;
                    scroll = scrollTarget = 0;
                }
                return true;
            }
        }
        if (!listRect.contains(mx, my)) return false;

        if (tab == CLIENT_TAB) {
            for (int i = 0; i < clientOptions.size(); i++) {
                if (clickOption(clientRows.get(i), clientOptions.get(i), mx, my, button)) return true;
            }
            if (editorRow.contains(mx, my) && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                store.save(root);
                open(new HudEditorScreen(this, root, store, hudElements));
                return true;
            }
            return false;
        }

        List<Module> list = tabModules();
        for (int i = 0; i < list.size(); i++) {
            if (!card(i).contains(mx, my)) continue;
            Module module = list.get(i);
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) module.setEnabled(!module.isEnabled());
            else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) open(module.createSettingsScreen(this));
            else return false;
            return true;
        }
        return false;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        if (!listRect.contains(mx, my)) return false;
        if (tab == CLIENT_TAB) {
            for (int i = 0; i < clientOptions.size(); i++) {
                if (scrollOption(clientRows.get(i), clientOptions.get(i), mx, my, vertical)) return true;
            }
            return false;
        }
        scrollTarget -= (float) vertical * CARD_STRIDE;
        clampScroll();
        return true;
    }

    // ------------------------------------------------------------ render

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        drawTabs(ctx, fade, mx, my);
        if (tab == CLIENT_TAB) {
            drawClientTab(ctx, fade, mx, my, dtMs);
            return;
        }

        scroll = approach(scroll, scrollTarget, dtMs);
        List<Module> list = tabModules();
        boolean inList = listRect.contains(mx, my);
        ctx.enableScissor(listRect.x(), listRect.y(), listRect.x() + listRect.w(), listRect.y() + listRect.h());
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int g = modules.indexOf(m);
            pillT[g] = approach(pillT[g], m.isEnabled() ? 1f : 0f, dtMs);
            Rect c = card(i);
            if (c.y() + c.h() < listRect.y() || c.y() > listRect.y() + listRect.h()) continue;
            drawCard(ctx, fade, inList ? mx : -1, inList ? my : -1, c, m, pillT[g]);
        }
        ctx.disableScissor();

        // Scrollbar when the tab overflows.
        int max = maxScroll();
        if (max > 0) {
            int trackH = listRect.h();
            int thumbH = Math.max(12, trackH * listRect.h() / (listRect.h() + max));
            int thumbY = listRect.y() + Math.round((trackH - thumbH) * (scroll / max));
            int x = listRect.x() + listRect.w() + 2;
            ctx.fill(x, listRect.y(), x + 1, listRect.y() + trackH, argb(SURFACE, 0.06f * fade));
            ctx.fill(x, thumbY, x + 1, thumbY + thumbH, argb(ACCENT, 0.8f * fade));
        }
        if (list.isEmpty()) {
            Text empty = Text.translatable("bimbimbambam.gui.main.empty");
            ctx.drawText(textRenderer, empty, px + (PANEL_W - textRenderer.getWidth(empty)) / 2, listRect.y() + 20,
                    argb(SUBTEXT, fade), false);
        }
    }

    private void drawTabs(DrawContext ctx, float fade, int mx, int my) {
        for (int i = 0; i < tabRects.size(); i++) {
            Rect r = tabRects.get(i);
            boolean selected = i == tab;
            if (selected) roundRect(ctx, r, argb(ACCENT, 0.9f * fade));
            else if (r.contains(mx, my)) roundRect(ctx, r, argb(SURFACE, 0.10f * fade));
            else roundRect(ctx, r, argb(SURFACE, 0.04f * fade));
            Text label = Text.translatable(i == CLIENT_TAB ? "bimbimbambam.category.client"
                    : Category.values()[i].translationKey());
            String s = textRenderer.trimToWidth(label.getString(), r.w() - 4);
            int color = selected ? argb(ON_ACCENT, fade) : argb(TEXT, 0.8f * fade);
            ctx.drawText(textRenderer, s, r.x() + (r.w() - textRenderer.getWidth(s)) / 2, r.y() + 4, color, false);
        }
    }

    private void drawClientTab(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        for (int i = 0; i < clientOptions.size(); i++) {
            clientKnobs[i] = drawOption(ctx, fade, mx, my, clientRows.get(i), clientOptions.get(i), clientKnobs[i], dtMs);
        }
        drawRowBase(ctx, fade, mx, my, editorRow, "bimbimbambam.gui.hud_editor", "bimbimbambam.gui.hud_editor.desc");
        boolean hover = editorButton.contains(mx, my);
        roundRect(ctx, editorButton, argb(ACCENT, (hover ? 1f : 0.8f) * fade));
        Text open = Text.translatable("bimbimbambam.gui.open");
        ctx.drawText(textRenderer, open, editorButton.x() + (editorButton.w() - textRenderer.getWidth(open)) / 2,
                editorButton.y() + 4, argb(ON_ACCENT, fade), false);
    }

    private void drawCard(DrawContext ctx, float fade, int mx, int my, Rect card, Module module, float onT) {
        boolean hover = card.contains(mx, my);
        roundRect(ctx, card, argb(SURFACE, (hover ? 0.09f : 0.05f) * fade));
        // Status stripe on the left edge.
        ctx.fill(card.x(), card.y() + 3, card.x() + 2, card.y() + card.h() - 3,
                argb(lerpRgb(TRACK_OFF, ACCENT, onT), fade));

        int right = card.x() + card.w() - 8;
        String chevron = "›";
        int cw = textRenderer.getWidth(chevron);
        Text state = Text.translatable(module.isEnabled() ? "bimbimbambam.gui.on" : "bimbimbambam.gui.off");
        int pw = Math.max(28, textRenderer.getWidth(state) + 12);
        Rect pill = new Rect(right - cw - 8 - pw, card.y() + 9, pw, 14);

        int tx = card.x() + 10;
        int textW = pill.x() - 6 - tx;
        String name = textRenderer.trimToWidth(module.name().getString(), textW);
        String desc = textRenderer.trimToWidth(module.description().getString(), textW);
        ctx.drawText(textRenderer, name, tx, card.y() + 7, argb(lerpRgb(TEXT, ACCENT, onT), fade), false);
        ctx.drawText(textRenderer, desc, tx, card.y() + 19, argb(SUBTEXT, 0.85f * fade), false);

        ctx.drawText(textRenderer, chevron, right - cw, card.y() + 12, argb(hover ? ACCENT : SUBTEXT, fade), false);
        roundRect(ctx, pill, argb(lerpRgb(TRACK_OFF, ACCENT, onT), (0.35f + 0.65f * onT) * fade));
        int stateColor = lerpRgb(TEXT, ON_ACCENT, onT);
        ctx.drawText(textRenderer, state, pill.x() + (pill.w() - textRenderer.getWidth(state)) / 2,
                pill.y() + 3, argb(stateColor, fade), false);
    }
}
