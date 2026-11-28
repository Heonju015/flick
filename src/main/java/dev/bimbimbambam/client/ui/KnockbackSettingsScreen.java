package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.KnockbackSettings;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/** Settings of the Knockback module, opened by right-clicking its card. */
public final class KnockbackSettingsScreen extends BaseScreen {
    private static final int ROWS = 3;

    private float knobT;
    private Rect rowEnabled, rowToggle, rowNote;
    private Rect switchRect, toggleKeyBox;

    public KnockbackSettingsScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.module.knockback"), parent, root, store);
        this.knobT = kb().enabled ? 1f : 0f;
    }

    private KnockbackSettings kb() {
        return root.knockback;
    }

    @Override
    protected int contentHeight() {
        return ROWS * ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        rowEnabled = rowAt(top);
        switchRect = controlAt(rowEnabled, 26, 12);
        rowToggle = rowAt(top + ROW_H);
        toggleKeyBox = controlAt(rowToggle, 90, 16);
        rowNote = rowAt(top + 2 * ROW_H);
    }

    @Override
    protected Text subtitle() {
        return Text.translatable("bimbimbambam.gui.knockback.subtitle");
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.sub.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        if (rowEnabled.contains(mx, my)) {
            kb().enabled = !kb().enabled;
        } else if (toggleKeyBox.contains(mx, my)) {
            listen(KeySlot.KNOCKBACK_TOGGLE);
        } else {
            return false;
        }
        return true;
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobT = approach(knobT, kb().enabled ? 1f : 0f, dtMs);
        drawRowBase(ctx, fade, mx, my, rowEnabled, "bimbimbambam.gui.enabled", "bimbimbambam.gui.knockback.enabled.desc");
        drawSwitch(ctx, fade, switchRect, knobT);
        drawKeyRow(ctx, fade, mx, my, rowToggle, toggleKeyBox, KeySlot.KNOCKBACK_TOGGLE);
        drawRowBase(ctx, fade, mx, my, rowNote, "bimbimbambam.gui.knockback.note", "bimbimbambam.gui.knockback.note.desc");
    }
}
