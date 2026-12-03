package dev.bimbimbambam.client.module;

import java.util.ArrayDeque;
import java.util.List;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.KeyStrokesSettings;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.RenderTickCounter;

/**
 * Key Strokes HUD. Reads the vanilla key bindings (so rebinding movement keys is respected).
 * Clicks per second count rising edges of attack/use over the last second, sampled every frame.
 */
public final class KeyStrokesModule extends SimpleModule<KeyStrokesSettings> {
    private static final int KEY = 22;
    private static final int GAP = 2;
    private static final long CPS_WINDOW_MS = 1000;
    /** Caps the click history so a stuck key or macro can't grow it unbounded. */
    private static final int MAX_CLICKS = 100;

    private final ArrayDeque<Long> leftClicks = new ArrayDeque<>();
    private final ArrayDeque<Long> rightClicks = new ArrayDeque<>();
    private boolean leftWasDown, rightWasDown;

    public KeyStrokesModule(ModSettings root, SettingsStore store) {
        super(root, store, "keystrokes", Category.RENDER, s -> s.keystrokes, KeySlot.KEYSTROKES_TOGGLE);
    }

    @Override
    protected List<Opt> options() {
        return List.of(
                new Opt.Slider(key("x"), key("x.desc"), 0, 100, 1, "%.0f%%", () -> settings().x, v -> settings().x = v),
                new Opt.Slider(key("y"), key("y.desc"), 0, 100, 1, "%.0f%%", () -> settings().y, v -> settings().y = v),
                new Opt.Slider(key("scale"), key("scale.desc"), 0.5, 2.0, 0.1, "%.1fx",
                        () -> settings().scale, v -> settings().scale = v),
                new Opt.Toggle(key("cps"), key("cps.desc"), () -> settings().showCps, v -> settings().showCps = v),
                new Opt.Toggle(key("space"), key("space.desc"), () -> settings().showSpace, v -> settings().showSpace = v));
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    public void renderHud(DrawContext ctx, RenderTickCounter counter) {
        KeyStrokesSettings s = settings();
        MinecraftClient client = MinecraftClient.getInstance();
        if (!s.enabled || client.player == null || client.options.hudHidden) return;
        GameOptions o = client.options;

        long now = System.currentTimeMillis();
        boolean left = o.attackKey.isPressed(), right = o.useKey.isPressed();
        if (left && !leftWasDown) push(leftClicks, now);
        if (right && !rightWasDown) push(rightClicks, now);
        leftWasDown = left;
        rightWasDown = right;
        trim(leftClicks, now);
        trim(rightClicks, now);

        int full = 3 * KEY + 2 * GAP;
        int height = 3 * (KEY + GAP) + (s.showSpace ? 12 + GAP : 0);
        float scale = (float) s.scale;
        int maxX = Math.max(0, Math.round(ctx.getScaledWindowWidth() / scale) - full);
        int maxY = Math.max(0, Math.round(ctx.getScaledWindowHeight() / scale) - height);
        int x0 = (int) (maxX * s.x / 100.0), y0 = (int) (maxY * s.y / 100.0);

        TextRenderer tr = client.textRenderer;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().scale(scale, scale);
        int row1 = y0, row2 = y0 + KEY + GAP, row3 = row2 + KEY + GAP;
        key(ctx, tr, x0 + KEY + GAP, row1, KEY, KEY, label(o.forwardKey), o.forwardKey.isPressed());
        key(ctx, tr, x0, row2, KEY, KEY, label(o.leftKey), o.leftKey.isPressed());
        key(ctx, tr, x0 + KEY + GAP, row2, KEY, KEY, label(o.backKey), o.backKey.isPressed());
        key(ctx, tr, x0 + 2 * (KEY + GAP), row2, KEY, KEY, label(o.rightKey), o.rightKey.isPressed());
        int half = (full - GAP) / 2;
        key(ctx, tr, x0, row3, half, KEY, s.showCps ? leftClicks.size() + " 클릭" : "좌클릭", left);
        key(ctx, tr, x0 + half + GAP, row3, full - half - GAP, KEY, s.showCps ? rightClicks.size() + " 클릭" : "우클릭", right);
        if (s.showSpace) {
            int sy = row3 + KEY + GAP;
            boolean down = o.jumpKey.isPressed();
            ctx.fill(x0, sy, x0 + full, sy + 12, down ? 0xC0FFFFFF : 0x80000000);
            int bar = full / 3;
            ctx.fill(x0 + (full - bar) / 2, sy + 5, x0 + (full + bar) / 2, sy + 7, down ? 0xFF000000 : 0xFFFFFFFF);
        }
        ctx.getMatrices().popMatrix();
    }

    private static void key(DrawContext ctx, TextRenderer tr, int x, int y, int w, int h, String text, boolean down) {
        ctx.fill(x, y, x + w, y + h, down ? 0xC0FFFFFF : 0x80000000);
        int tw = dev.bimbimbambam.client.ui.Ui.width(tr, text);
        ctx.drawText(tr, dev.bimbimbambam.client.ui.Ui.f(text), x + (w - tw) / 2, y + (h - 8) / 2, down ? 0xFF000000 : 0xFFFFFFFF, false);
    }

    private static String label(KeyBinding binding) {
        String s = binding.getBoundKeyLocalizedText().getString();
        return s.length() > 3 ? s.substring(0, 3) : s;
    }

    private static void push(ArrayDeque<Long> clicks, long now) {
        if (clicks.size() >= MAX_CLICKS) clicks.pollFirst();
        clicks.addLast(now);
    }

    private static void trim(ArrayDeque<Long> clicks, long now) {
        while (!clicks.isEmpty() && now - clicks.peekFirst() > CPS_WINDOW_MS) clicks.pollFirst();
    }
}
