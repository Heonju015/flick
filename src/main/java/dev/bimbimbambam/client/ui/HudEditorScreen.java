package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.FeatureSettings.HudConfig;
import dev.bimbimbambam.client.hud.HudRenderer;
import dev.bimbimbambam.client.module.hud.HudModule;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;

/**
 * Drag enabled HUD elements around; the wheel scales the hovered one, right-click resets its
 * scale, R puts everything back in the automatic columns. Edges and screen centre snap.
 * Disabled elements are not shown: enable them in the HUD tab.
 */
public final class HudEditorScreen extends Screen {
    private static final int SNAP = 4;

    private final Screen parent;
    private final ModSettings root;
    private final SettingsStore store;
    private final List<HudModule<?>> elements;
    /** Bounds drawn this frame, parallel to {@link #drawn}. */
    private final List<Rect> rects = new ArrayList<>();
    private final List<HudModule<?>> drawn = new ArrayList<>();

    private HudModule<?> dragging;
    private double grabX, grabY;
    private boolean snapX, snapY;

    public HudEditorScreen(Screen parent, ModSettings root, SettingsStore store, List<HudModule<?>> elements) {
        super(Text.translatable("bimbimbambam.gui.hud_editor"));
        this.parent = parent;
        this.root = root;
        this.store = store;
        this.elements = elements;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        store.save(root);
        if (client != null) client.setScreen(parent);
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, argb(0x000000, 0.30f));
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta);
        int guide = argb(SURFACE, 0.10f);
        ctx.fill(width / 2, 0, width / 2 + 1, height, guide);
        ctx.fill(0, height / 2, width, height / 2 + 1, guide);
        if (snapX) ctx.fill(width / 2, 0, width / 2 + 1, height, argb(ACCENT, 0.7f));
        if (snapY) ctx.fill(0, height / 2, width, height / 2 + 1, argb(ACCENT, 0.7f));

        rects.clear();
        drawn.clear();
        if (client != null) {
            for (HudRenderer.Placed p : HudRenderer.layout(width, height, client, textRenderer, elements, true)) {
                HudRenderer.draw(ctx, client, textRenderer, p, true);
                rects.add(p.rect());
                drawn.add(p.module());
            }
        }

        HudModule<?> hovered = dragging != null ? dragging : at(mx, my);
        for (int i = 0; i < drawn.size(); i++) {
            Rect r = rects.get(i);
            boolean active = drawn.get(i) == hovered;
            ctx.drawStrokedRectangle(r.x() - 1, r.y() - 1, r.w() + 2, r.h() + 2,
                    active ? argb(ACCENT, 1f) : argb(SURFACE, 0.30f));
            if (active) {
                Text label = Text.translatable("bimbimbambam.gui.hud_editor.label", drawn.get(i).name(),
                        drawn.get(i).config().scale);
                int ly = r.y() >= 12 ? r.y() - 11 : r.y() + r.h() + 3;
                ctx.drawText(textRenderer, label, Math.min(r.x(), width - textRenderer.getWidth(label) - 2), ly,
                        argb(ACCENT, 1f), true);
            }
        }

        Text hint = drawn.isEmpty()
                ? Text.translatable("bimbimbambam.gui.hud_editor.empty")
                : Text.translatable("bimbimbambam.gui.hud_editor.hint");
        int hw = textRenderer.getWidth(hint) + 16;
        roundRect(ctx, (width - hw) / 2, height - 26, hw, 16, argb(PANEL, 0.85f));
        ctx.drawText(textRenderer, hint, (width - hw) / 2 + 8, height - 22, argb(TEXT, 1f), false);
    }

    /** Topmost element under the cursor (last drawn wins). */
    private HudModule<?> at(double mx, double my) {
        for (int i = drawn.size() - 1; i >= 0; i--) if (rects.get(i).contains(mx, my)) return drawn.get(i);
        return null;
    }

    private Rect rectOf(HudModule<?> m) {
        int i = drawn.indexOf(m);
        return i < 0 ? null : rects.get(i);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        HudModule<?> m = at(click.x(), click.y());
        if (m == null) return super.mouseClicked(click, doubled);
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            m.config().scale = 100;
            return true;
        }
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            Rect r = rectOf(m);
            dragging = m;
            grabX = click.x() - r.x();
            grabY = click.y() - r.y();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragging == null) return super.mouseDragged(click, dx, dy);
        Rect r = rectOf(dragging);
        if (r == null) return true;
        HudConfig c = dragging.config();

        int nx = (int) Math.round(click.x() - grabX), ny = (int) Math.round(click.y() - grabY);
        snapX = Math.abs(nx + r.w() / 2 - width / 2) <= SNAP;
        snapY = Math.abs(ny + r.h() / 2 - height / 2) <= SNAP;
        if (snapX) nx = width / 2 - r.w() / 2;
        if (snapY) ny = height / 2 - r.h() / 2;

        c.placed = true;
        c.x = fraction(nx, width - r.w());
        c.y = fraction(ny, height - r.h());
        return true;
    }

    /** Position → fraction of the free space, snapping to the edges. */
    private static float fraction(int pos, int free) {
        if (free <= 0) return 0f;
        if (pos <= SNAP) return 0f;
        if (pos >= free - SNAP) return 1f;
        return pos / (float) free;
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (dragging != null) {
            dragging = null;
            snapX = snapY = false;
            store.save(root);
            return true;
        }
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        HudModule<?> m = at(mx, my);
        if (m == null || vertical == 0) return super.mouseScrolled(mx, my, horizontal, vertical);
        HudConfig c = m.config();
        c.scale = Math.max(HudConfig.MIN_SCALE, Math.min(HudConfig.MAX_SCALE, c.scale + (vertical > 0 ? 10 : -10)));
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        if (input.key() == GLFW.GLFW_KEY_R && dragging == null) {
            // Back to the automatic column layout. Target HUD keeps its spot by the crosshair.
            for (HudModule<?> m : elements) {
                HudConfig c = m.config();
                HudConfig defaults = m.defaultConfig();
                c.placed = defaults.placed;
                c.x = defaults.x;
                c.y = defaults.y;
                c.scale = 100;
            }
            store.save(root);
            return true;
        }
        return super.keyPressed(input);
    }
}
