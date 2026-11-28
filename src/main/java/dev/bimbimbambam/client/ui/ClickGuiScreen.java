package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.module.Module;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;

/** Top-level menu: module cards (left-click toggles, right-click opens settings) and global settings. */
public final class ClickGuiScreen extends BaseScreen {
    private static final int SECTION_H = 16;
    private static final int CARD_H = 32;
    private static final int CARD_GAP = 6;

    private final List<Module> modules;
    private final List<Rect> cards = new ArrayList<>();
    private final float[] pillT;
    private Rect menuRow, menuKeyBox;

    public ClickGuiScreen(List<Module> modules, ModSettings root, SettingsStore store) {
        super(Text.literal("bimbimbambam"), null, root, store);
        this.modules = List.copyOf(modules);
        this.pillT = new float[this.modules.size()];
        for (int i = 0; i < pillT.length; i++) pillT[i] = this.modules.get(i).isEnabled() ? 1f : 0f;
    }

    @Override
    protected int contentHeight() {
        return SECTION_H + modules.size() * (CARD_H + CARD_GAP) + 4 + SECTION_H + ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        cards.clear();
        int y = top + SECTION_H;
        for (int i = 0; i < modules.size(); i++) {
            cards.add(new Rect(px + PAD - 4, y, PANEL_W - 2 * (PAD - 4), CARD_H));
            y += CARD_H + CARD_GAP;
        }
        y += 4 + SECTION_H;
        menuRow = rowAt(y);
        menuKeyBox = controlAt(menuRow, 90, 16);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.main.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.main.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        for (int i = 0; i < cards.size(); i++) {
            if (!cards.get(i).contains(mx, my)) continue;
            Module module = modules.get(i);
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                module.setEnabled(!module.isEnabled());
            } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                open(module.createSettingsScreen(this));
            } else {
                return false;
            }
            return true;
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && menuKeyBox.contains(mx, my)) {
            listen(KeySlot.MENU);
            return true;
        }
        return false;
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        int top = py + HEADER_H;
        drawSectionLabel(ctx, fade, top, Text.translatable("bimbimbambam.gui.section.modules"));

        for (int i = 0; i < modules.size(); i++) {
            pillT[i] = approach(pillT[i], modules.get(i).isEnabled() ? 1f : 0f, dtMs);
            drawCard(ctx, fade, mx, my, cards.get(i), modules.get(i), pillT[i]);
        }

        drawSectionLabel(ctx, fade, menuRow.y() - SECTION_H, Text.translatable("bimbimbambam.gui.section.general"));
        drawKeyRow(ctx, fade, mx, my, menuRow, menuKeyBox, KeySlot.MENU);
    }

    private void drawCard(DrawContext ctx, float fade, int mx, int my, Rect card, Module module, float onT) {
        boolean hover = card.contains(mx, my);
        roundRect(ctx, card, argb(SURFACE, (hover ? 0.09f : 0.05f) * fade));
        // Status stripe on the left edge.
        ctx.fill(card.x(), card.y() + 3, card.x() + 2, card.y() + card.h() - 3,
                argb(lerpRgb(TRACK_OFF, ACCENT, onT), fade));

        int tx = card.x() + 10;
        ctx.drawText(textRenderer, module.name(), tx, card.y() + 7, argb(lerpRgb(TEXT, ACCENT, onT), fade), false);
        int key = module.toggleKey().get(root);
        if (key != ModSettings.UNBOUND) {
            Text keyText = Text.literal("[").append(keyName(key)).append("]");
            ctx.drawText(textRenderer, keyText, tx + textRenderer.getWidth(module.name()) + 5, card.y() + 7,
                    argb(SUBTEXT, 0.9f * fade), false);
        }
        ctx.drawText(textRenderer, module.description(), tx, card.y() + 19, argb(SUBTEXT, 0.85f * fade), false);

        // Right side: settings chevron, then ON/OFF pill.
        int right = card.x() + card.w() - 8;
        String chevron = "›";
        int cw = textRenderer.getWidth(chevron);
        ctx.drawText(textRenderer, chevron, right - cw, card.y() + 12, argb(hover ? ACCENT : SUBTEXT, fade), false);

        Text state = Text.translatable(module.isEnabled() ? "bimbimbambam.gui.on" : "bimbimbambam.gui.off");
        int pw = Math.max(28, textRenderer.getWidth(state) + 12);
        Rect pill = new Rect(right - cw - 8 - pw, card.y() + 9, pw, 14);
        roundRect(ctx, pill, argb(lerpRgb(TRACK_OFF, ACCENT, onT), (0.35f + 0.65f * onT) * fade));
        int stateColor = lerpRgb(TEXT, ON_ACCENT, onT);
        ctx.drawText(textRenderer, state, pill.x() + (pill.w() - textRenderer.getWidth(state)) / 2,
                pill.y() + 3, argb(stateColor, fade), false);
    }
}
