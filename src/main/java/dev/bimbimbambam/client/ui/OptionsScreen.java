package dev.bimbimbambam.client.ui;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.module.ConfigModule;
import dev.bimbimbambam.client.module.option.Option;
import dev.bimbimbambam.client.ui.Ui.Rect;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Settings screen generated from a {@link ConfigModule}'s options: an Enabled switch, then one row
 * per option. Left-click steps forward, right-click back; the wheel adjusts sliders.
 */
public final class OptionsScreen extends BaseScreen {
    private final ConfigModule<?> module;
    private final List<Option> options;
    private final List<Rect> rows = new ArrayList<>();
    private final float[] knobs;
    private Rect enabledRow, enabledSwitch;

    public OptionsScreen(Screen parent, ModSettings root, SettingsStore store, ConfigModule<?> module) {
        super(module.name(), parent, root, store);
        this.module = module;
        this.options = module.options();
        this.knobs = new float[options.size() + 1];
        knobs[0] = module.isEnabled() ? 1f : 0f;
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i) instanceof Option.Bool b) knobs[i + 1] = b.get().getAsBoolean() ? 1f : 0f;
        }
    }

    @Override
    protected int contentHeight() {
        return (options.size() + 1) * ROW_H + 8;
    }

    @Override
    protected void layoutContent(int top) {
        enabledRow = rowAt(top);
        enabledSwitch = controlAt(enabledRow, 26, 12);
        rows.clear();
        for (int i = 0; i < options.size(); i++) rows.add(rowAt(top + (i + 1) * ROW_H));
    }

    @Override
    protected Text subtitle() {
        return module.description();
    }

    @Override
    protected Text badge() {
        return Text.translatable(module.category().translationKey());
    }

    @Override
    protected Text hint() {
        return Text.translatable("bimbimbambam.gui.options.hint", keyName(root.menuKey));
    }

    @Override
    protected boolean clickContent(double mx, double my, int button) {
        if (enabledRow.contains(mx, my)) {
            if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
            module.setEnabled(!module.isEnabled());
            return true;
        }
        for (int i = 0; i < options.size(); i++) {
            if (clickOption(rows.get(i), options.get(i), mx, my, button)) return true;
        }
        return false;
    }

    @Override
    protected boolean scrollContent(double mx, double my, double vertical) {
        for (int i = 0; i < options.size(); i++) {
            if (scrollOption(rows.get(i), options.get(i), mx, my, vertical)) return true;
        }
        return false;
    }

    @Override
    protected void drawContent(DrawContext ctx, float fade, int mx, int my, float dtMs) {
        knobs[0] = approach(knobs[0], module.isEnabled() ? 1f : 0f, dtMs);
        drawRowBase(ctx, fade, mx, my, enabledRow, "bimbimbambam.gui.enabled", "bimbimbambam.gui.enabled.desc");
        drawSwitch(ctx, fade, enabledSwitch, knobs[0]);
        for (int i = 0; i < options.size(); i++) {
            knobs[i + 1] = drawOption(ctx, fade, mx, my, rows.get(i), options.get(i), knobs[i + 1], dtMs);
        }
    }
}
