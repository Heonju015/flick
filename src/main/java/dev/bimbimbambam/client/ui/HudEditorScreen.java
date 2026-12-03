package dev.bimbimbambam.client.ui;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.List;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.hud.HudElement;
import dev.bimbimbambam.client.hud.HudElements;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Util;

/**
 * HUD editor. Every HUD element is shown (with placeholder content when it has nothing to show; off
 * ones dimmed). Drag to move: edges and centre lines snap, with a guide line while snapped. Right-click
 * turns an element's module on/off. "Reset" puts everything back. ESC returns to the menu and saves.
 */
public final class HudEditorScreen extends Screen {
    private static final int SNAP = 5;
    private static final long FADE_MS = 200;

    private final Screen parent;
    private final ModSettings root;
    private final SettingsStore store;
    private final List<HudElement> elements = HudElements.all();
    private final long openedAt = Util.getMeasuringTimeMs();

    private HudElement drag;
    private int dragOffX, dragOffY;
    private boolean guideX, guideY;
    private int guideXPos, guideYPos;
    private float[] hoverT;
    private long lastFrame = openedAt;

    public HudEditorScreen(Screen parent, ModSettings root, SettingsStore store) {
        super(Text.translatable("bimbimbambam.gui.hud_edit"));
        this.parent = parent;
        this.root = root;
        this.store = store;
        this.hoverT = new float[elements.size()];
        UiFx.open();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void close() {
        store.save(root);
        UiFx.close();
        if (client != null) client.setScreen(parent);
    }

    private Rect bounds(HudElement e) {
        int w = e.hudWidth(true), h = e.hudHeight(true);
        return new Rect(HudElement.originX(e, width, true), HudElement.originY(e, height, true), w, h);
    }

    private Rect resetButton() {
        String label = Text.translatable("bimbimbambam.gui.hudedit.reset").getString();
        int w = width(textRenderer, label) + 20;
        return new Rect((width - w) / 2, height - 46, w, 16);
    }

    private HudElement at(double mx, double my) {
        for (int i = elements.size() - 1; i >= 0; i--) {
            Rect r = bounds(elements.get(i));
            if (new Rect(r.x() - 2, r.y() - 2, r.w() + 4, r.h() + 4).contains(mx, my)) return elements.get(i);
        }
        return null;
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean keyPressed(KeyInput input) {
        if (input.key() == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT && resetButton().contains(mx, my)) {
            for (HudElement e : elements) e.resetHudPos();
            UiFx.page();
            return true;
        }
        HudElement e = at(mx, my);
        if (e == null) return super.mouseClicked(click, doubled);
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            e.setHudEnabled(!e.hudEnabled());
            UiFx.toggle(e.hudEnabled());
            return true;
        }
        if (click.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            Rect r = bounds(e);
            drag = e;
            dragOffX = (int) mx - r.x();
            dragOffY = (int) my - r.y();
            UiFx.page();
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    /** Polled each frame (like the click GUI): follows the cursor while the left button is held. */
    private void updateDrag(int mx, int my) {
        guideX = guideY = false;
        if (drag == null) return;
        boolean held = client != null
                && GLFW.glfwGetMouseButton(client.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (!held) {
            drag = null;
            store.save(root);
            return;
        }
        int w = drag.hudWidth(true), h = drag.hudHeight(true);
        int x = mx - dragOffX, y = my - dragOffY;
        int roomX = Math.max(1, width - w), roomY = Math.max(1, height - h);
        // snap: left / centre / right, top / centre / bottom
        int[] xs = {0, roomX / 2, roomX};
        int[] ys = {0, roomY / 2, roomY};
        for (int i = 0; i < 3; i++) {
            if (Math.abs(x - xs[i]) <= SNAP) {
                x = xs[i];
                guideX = true;
                guideXPos = i == 0 ? 0 : i == 1 ? width / 2 : width - 1;
            }
            if (Math.abs(y - ys[i]) <= SNAP) {
                y = ys[i];
                guideY = true;
                guideYPos = i == 0 ? 0 : i == 1 ? height / 2 : height - 1;
            }
        }
        x = Math.max(0, Math.min(roomX, x));
        y = Math.max(0, Math.min(roomY, y));
        drag.setHudPos(width > w ? x / (double) (width - w) : 0, height > h ? y / (double) (height - h) : 0);
    }

    // ---------------------------------------------------------------- render

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        float fade = easeOut(Math.min(1f, (Util.getMeasuringTimeMs() - openedAt) / (float) FADE_MS));
        ctx.fillGradient(0, 0, width, height, argb(0x0C0A1A, 0.28f * fade), argb(0x14102A, 0.45f * fade));
        for (int gx = 8; gx < width; gx += 16) {          // soft dot grid
            for (int gy = 8; gy < height; gy += 16) ctx.fill(gx, gy, gx + 1, gy + 1, argb(0xFFFFFF, 0.06f * fade));
        }
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        Ui.smoothFont = root.smoothFont;
        long now = Util.getMeasuringTimeMs();
        float fade = easeOut(Math.min(1f, (now - openedAt) / (float) FADE_MS));
        float dt = Math.min(100f, now - lastFrame);
        lastFrame = now;
        updateDrag(mouseX, mouseY);
        super.render(ctx, mouseX, mouseY, delta);

        if (guideX) ctx.fill(guideXPos, 0, guideXPos + 1, height, argb(ACCENT, 0.6f * fade));
        if (guideY) ctx.fill(0, guideYPos, width, guideYPos + 1, argb(ACCENT, 0.6f * fade));

        HudElement hover = drag != null ? drag : at(mouseX, mouseY);
        for (int i = 0; i < elements.size(); i++) {
            HudElement e = elements.get(i);
            Rect r = bounds(e);
            hoverT[i] += ((e == hover ? 1f : 0f) - hoverT[i]) * Math.min(1f, dt / 70f);
            float ht = hoverT[i];

            // soft frame behind the element
            roundRect(ctx, r.x() - 4, r.y() - 4, r.w() + 8, r.h() + 8, 7,
                    argb(e.hudEnabled() ? ACCENT : SUBTEXT, (0.10f + 0.12f * ht) * fade));
            e.renderHud(ctx, r.x(), r.y(), true);
            if (!e.hudEnabled()) roundRect(ctx, r.x() - 4, r.y() - 4, r.w() + 8, r.h() + 8, 7, argb(PANEL, 0.55f * fade));
            outline(ctx, r.x() - 4, r.y() - 4, r.w() + 8, r.h() + 8, argb(e == drag ? ACCENT_2 : ACCENT, (0.35f + 0.5f * ht) * fade));

            // name tag above
            String name = e.hudName().getString()
                    + (e.hudEnabled() ? "" : " · " + Text.translatable("bimbimbambam.gui.hudedit.off").getString());
            int tw = width(textRenderer, name) + 12;
            int tx = Math.max(2, Math.min(width - tw - 2, r.x() + (r.w() - tw) / 2));
            int ty = r.y() - 19 >= 2 ? r.y() - 19 : r.y() + r.h() + 7;
            roundRect(ctx, tx, ty, tw, 12, 6, argb(PANEL, (0.75f + 0.2f * ht) * fade));
            ctx.drawText(textRenderer, f(name), tx + 6, ty + 2, argb(e.hudEnabled() ? TEXT : SUBTEXT, fade), false);
        }

        // title, reset button, hint
        Text title = Text.translatable("bimbimbambam.gui.hud_edit").formatted(Formatting.BOLD);
        int titleW = glyphRunWidth(textRenderer, f(title));
        gradientText(ctx, textRenderer, f(title), (width - titleW) / 2, 10, ACCENT, ACCENT_2, fade);

        Rect reset = resetButton();
        boolean rh = reset.contains(mouseX, mouseY);
        roundRect(ctx, reset.x(), reset.y(), reset.w(), reset.h(), 8, argb(rh ? ACCENT : PANEL, (rh ? 0.55f : 0.85f) * fade));
        String rl = Text.translatable("bimbimbambam.gui.hudedit.reset").getString();
        ctx.drawText(textRenderer, f(rl), reset.x() + (reset.w() - width(textRenderer, rl)) / 2, reset.y() + 4, argb(TEXT, fade), false);

        String hint = Text.translatable("bimbimbambam.gui.hudedit.hint").getString();
        int hw = width(textRenderer, hint) + 20;
        roundRect(ctx, (width - hw) / 2, height - 24, hw, 16, 8, argb(PANEL, 0.9f * fade));
        ctx.drawText(textRenderer, f(hint), (width - hw) / 2 + 10, height - 20, argb(SUBTEXT, fade), false);
    }

    private static void outline(DrawContext ctx, int x, int y, int w, int h, int color) {
        int r = 6;
        ctx.fill(x + r, y, x + w - r, y + 1, color);
        ctx.fill(x + r, y + h - 1, x + w - r, y + h, color);
        ctx.fill(x, y + r, x + 1, y + h - r, color);
        ctx.fill(x + w - 1, y + r, x + w, y + h - r, color);
        roundCorner(ctx, x, y, w, h, color);
    }

    private static void roundCorner(DrawContext ctx, int x, int y, int w, int h, int color) {
        // quarter arcs (radius 6) drawn as short steps at each corner
        int[][] steps = {{6, 0}, {4, 1}, {2, 2}, {1, 4}, {0, 6}};
        for (int i = 0; i + 1 < steps.length; i++) {
            int ax = steps[i][0], ay = steps[i][1], bx = steps[i + 1][0], by = steps[i + 1][1];
            for (int[] c : new int[][] {{1, 1}, {-1, 1}, {1, -1}, {-1, -1}}) {
                int ox = c[0] > 0 ? x : x + w - 1, oy = c[1] > 0 ? y : y + h - 1;
                int x0 = ox + c[0] * Math.min(ax, bx), x1 = ox + c[0] * Math.max(ax, bx);
                int y0 = oy + c[1] * Math.min(ay, by), y1 = oy + c[1] * Math.max(ay, by);
                ctx.fill(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1) + 1, Math.max(y0, y1) + 1, color);
            }
        }
    }
}
