package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.SpearSettings;
import dev.bimbimbambam.client.SpearSettings.Priority;
import dev.bimbimbambam.client.module.SpearModule;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;

/** Settings of the Spear module, opened by right-clicking its card. */
public final class SpearSettingsScreen extends BaseScreen {
    private static final int ROWS = 4;

    private float knobT;
    private Rect rowEnabled, rowPriority, rowPreview, rowToggle;
    private Rect switchRect, segStrongest, segFirst, toggleKeyBox;

    public SpearSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.spear"), parent, root, store);
        this.knobT = spear().enabled ? 1f : 0f;
    }

    private SpearSettings spear() {
        return root.spear;
    }

    @Override
    protected int contentHeight() {
        return ROWS * ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        rowEnabled = rowAt(top);
        switchRect = controlAt(rowEnabled, 26, 12);

        rowPriority = rowAt(top + ROW_H);
        segFirst = controlAt(rowPriority, 62, 16);
        segStrongest = new Rect(segFirst.x() - 62, segFirst.y(), 62, 16);

        rowToggle = rowAt(top + 2 * ROW_H);
        toggleKeyBox = controlAt(rowToggle, 90, 16);

        rowPreview = rowAt(top + 3 * ROW_H);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.spear.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (rowEnabled.contains(mx, my)) {
            spear().enabled = !spear().enabled;
        } else if (segStrongest.contains(mx, my)) {
            spear().priority = Priority.STRONGEST;
        } else if (segFirst.contains(mx, my)) {
            spear().priority = Priority.FIRST_SLOT;
        } else if (toggleKeyBox.contains(mx, my)) {
            listen(KeySlot.SPEAR_TOGGLE);
        } else {
            return false;
        }
        return true;
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, spear().enabled ? 1f : 0f, dtMs);

        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.spear.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);

        drawRowBase(ctx, fade, mx, my, rowPriority, "bimbimbambam.gui.spear.priority", "bimbimbambam.gui.spear.priority.desc");
        roundRect(ctx, segStrongest.x() - 1, segStrongest.y() - 1, segStrongest.w() + segFirst.w() + 2,
                segStrongest.h() + 2, argb(SURFACE, 0.08f * fade));
        drawSegment(ctx, fade, mx, my, segStrongest, Priority.STRONGEST);
        drawSegment(ctx, fade, mx, my, segFirst, Priority.FIRST_SLOT);

        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.SPEAR_TOGGLE);
        drawPreviewRow(ctx, fade);
    }

    private void drawSegment(DrawContext ctx, float fade, int mx, int my, Rect r, Priority priority) {
        boolean selected = spear().priority == priority;
        if (selected) {
            roundRect(ctx, r, argb(ACCENT, fade));
        } else if (r.contains(mx, my)) {
            roundRect(ctx, r, argb(SURFACE, 0.10f * fade));
        }
        Text t = Text.translatable(priority.translationKey());
        int color = selected ? argb(ON_ACCENT, fade) : argb(TEXT, 0.8f * fade);
        ctx.drawText(textRenderer, t, r.x() + (r.w() - textRenderer.getWidth(t)) / 2, r.y() + 4, color, false);
    }

    /** Live preview of the spear the swap would pick from the current hotbar. */
    private void drawPreviewRow(DrawContext ctx, float fade) {
        ctx.drawText(textRenderer, Text.translatable("bimbimbambam.gui.spear.preview"), px + PAD, rowPreview.y() + 5,
                argb(TEXT, fade), false);

        Text status;
        int color;
        ItemStack stack = ItemStack.EMPTY;
        if (client == null || client.player == null) {
            status = Text.translatable("bimbimbambam.gui.spear.preview.no_world");
            color = SUBTEXT;
        } else {
            int slot = SpearModule.findSpearSlot(client.player.getInventory(), spear().priority);
            if (slot < 0) {
                status = Text.translatable("bimbimbambam.gui.spear.preview.none");
                color = WARN;
            } else {
                stack = client.player.getInventory().getStack(slot);
                status = Text.translatable("bimbimbambam.gui.spear.preview.slot", stack.getName(), slot + 1);
                color = ACCENT;
            }
        }
        ctx.drawText(textRenderer, status, px + PAD, rowPreview.y() + 15, argb(color, fade), false);

        if (!stack.isEmpty()) {
            Rect box = controlAt(rowPreview, 20, 20);
            roundRect(ctx, box, argb(SURFACE, 0.08f * fade));
            ctx.drawItem(stack, box.x() + 2, box.y() + 2);
        }
    }
}
