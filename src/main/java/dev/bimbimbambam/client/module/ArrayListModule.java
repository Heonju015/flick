package dev.bimbimbambam.client.module;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import dev.bimbimbambam.client.ArrayListSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.hud.HudElement;
import dev.bimbimbambam.client.ui.Opt;
import dev.bimbimbambam.client.ui.UiFx;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;

/**
 * Module list HUD. Every module that is on gets a little rounded pill (category dot + name). Pills
 * spring in from the nearer screen edge when a module turns on, slide back out when it turns off, and
 * glide to their new row when the order changes. Right-aligned when placed on the right half.
 */
public final class ArrayListModule extends SimpleModule<ArrayListSettings> implements HudElement {
    private static final int ROW_H = 13, ROW_GAP = 2, PAD_X = 6, DOT = 4;
    private static final String[] SAMPLE = {"크리스탈 오라", "타겟 HUD", "블링크", "투시"};

    private static final class Anim {
        float t, vel, y = -1;
    }

    private final Map<Module, Anim> anims = new IdentityHashMap<>();
    private List<Module> modules = List.of();
    private long lastFrame;

    public ArrayListModule(ModSettings root, SettingsStore store) {
        super(root, store, "arraylist", Category.RENDER, s -> s.arraylist, KeySlot.ARRAYLIST_TOGGLE);
    }

    public void setModules(List<Module> modules) {
        this.modules = List.copyOf(modules);
    }

    @Override
    protected List<Opt> options() {
        return List.of(
                new Opt.Choice<>(key("sort"), key("sort.desc"), ArrayListSettings.Sort.values(),
                        () -> settings().sort, v -> settings().sort = v),
                new Opt.Toggle(key("background"), key("background.desc"),
                        () -> settings().background, v -> settings().background = v),
                new Opt.Toggle(key("dot"), key("dot.desc"), () -> settings().dot, v -> settings().dot = v),
                new Opt.Toggle(key("keys"), key("keys.desc"), () -> settings().showKeys, v -> settings().showKeys = v),
                new Opt.Toggle(key("gradient"), key("gradient.desc"),
                        () -> settings().gradient, v -> settings().gradient = v),
                new Opt.Note(key("note"), key("note.desc")));
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    // ---------------------------------------------------------------- HudElement

    @Override
    public Text hudName() {
        return name();
    }

    @Override
    public boolean hudEnabled() {
        return isEnabled();
    }

    @Override
    public void setHudEnabled(boolean on) {
        setEnabled(on);
    }

    private List<Module> shownModules() {
        List<Module> list = new ArrayList<>();
        for (Module m : modules) if (m != this && m.isEnabled()) list.add(m);
        return list;
    }

    private int pillWidth(TextRenderer tr, String name, String keyName) {
        int k = keyName == null ? 0 : width(tr, keyName) + 6 + 5;
        return width(tr, name) + 2 * PAD_X + (settings().dot ? DOT + 4 : 0) + k;
    }

    /** The module's bound toggle key, or null when unbound / hidden. */
    private String keyName(Module m) {
        if (!settings().showKeys || m == null) return null;
        KeySlot slot = m.toggleKey();
        if (slot == null) return null;
        int code = slot.get(root);
        if (code == ModSettings.UNBOUND) return null;
        String s = InputUtil.Type.KEYSYM.createFromCode(code).getLocalizedText().getString();
        return s.length() > 6 ? s.substring(0, 6) : s;
    }

    @Override
    public int hudWidth(boolean preview) {
        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        int w = 40;
        List<Module> list = shownModules();
        if (list.isEmpty() && preview) for (int i = 0; i < SAMPLE.length; i++) w = Math.max(w, pillWidth(tr, SAMPLE[i], sampleKey(i)));
        for (Module m : list) w = Math.max(w, pillWidth(tr, m.name().getString(), keyName(m)));
        return w;
    }

    @Override
    public int hudHeight(boolean preview) {
        int n = shownModules().size();
        if (n == 0 && preview) n = SAMPLE.length;
        return Math.max(ROW_H, n * (ROW_H + ROW_GAP) - ROW_GAP);
    }

    @Override
    public double hudX() {
        return settings().hudX;
    }

    @Override
    public double hudY() {
        return settings().hudY;
    }

    @Override
    public void setHudPos(double x, double y) {
        settings().hudX = x;
        settings().hudY = y;
    }

    @Override
    public void resetHudPos() {
        setHudPos(ArrayListSettings.DEFAULT_X, ArrayListSettings.DEFAULT_Y);
        settings().hudScale = 1.0;
    }

    @Override
    public double hudScale() {
        return settings().hudScale;
    }

    @Override
    public void setHudScale(double scale) {
        settings().hudScale = scale;
    }

    @Override
    public void renderHud(DrawContext ctx, int x, int y, boolean preview) {
        MinecraftClient client = MinecraftClient.getInstance();
        TextRenderer tr = client.textRenderer;
        ArrayListSettings s = settings();
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 16f : Math.min(100f, now - lastFrame);
        lastFrame = now;
        int boxW = hudWidth(preview);
        boolean rightAlign = s.hudX >= 0.5;

        List<Module> shown = shownModules();
        if (shown.isEmpty() && preview) {
            for (int i = 0; i < SAMPLE.length; i++) {
                pill(ctx, tr, SAMPLE[i], sampleKey(i), Category.values()[i % Category.values().length].color,
                        x, y + i * (ROW_H + ROW_GAP), boxW, rightAlign, 1f, i);
            }
            return;
        }

        // springs: on → 1, off → 0; finished "off" entries are dropped
        for (Module m : modules) {
            if (m == this) continue;
            Anim an = anims.get(m);
            boolean on = m.isEnabled();
            if (an == null) {
                if (!on) continue;
                an = new Anim();
                anims.put(m, an);
            }
            float[] sp = UiFx.spring(an.t, an.vel, on ? 1f : 0f, dt);
            an.t = sp[0];
            an.vel = sp[1];
            if (!on && an.t <= 0.005f) anims.remove(m);
        }

        List<Module> order = new ArrayList<>(anims.keySet());
        Comparator<Module> cmp = s.sort == ArrayListSettings.Sort.NAME
                ? Comparator.comparing(m -> m.name().getString())
                : Comparator.comparingInt((Module m) -> -width(tr, m.name().getString())).thenComparing(m -> m.name().getString());
        order.sort(Comparator.comparing((Module m) -> !m.isEnabled()).thenComparing(cmp)); // leaving ones sink
        float rowY = 0;
        int i = 0;
        for (Module m : order) {
            Anim an = anims.get(m);
            float targetY = rowY;
            if (an.y < 0) an.y = targetY;
            an.y += (targetY - an.y) * Math.min(1f, dt / 70f);
            float vis = Math.max(0f, Math.min(1.1f, an.t));
            pill(ctx, tr, m.name().getString(), keyName(m), m.category().color, x, Math.round(y + an.y), boxW, rightAlign, vis, i++);
            rowY += (ROW_H + ROW_GAP) * Math.max(0f, Math.min(1f, an.t));
        }
    }

    private String sampleKey(int i) {
        return settings().showKeys && i % 2 == 0 ? (i == 0 ? "R" : "B") : null;
    }

    private void pill(DrawContext ctx, TextRenderer tr, String name, String keyName, int accent, int x, int y, int boxW,
                      boolean rightAlign, float t, int index) {
        ArrayListSettings s = settings();
        float a = Math.max(0f, Math.min(1f, t));
        if (a <= 0.01f) return;
        int w = pillWidth(tr, name, keyName);
        float slide = (1f - t) * (w + 12);
        int px = rightAlign ? Math.round(x + boxW - w + slide) : Math.round(x - slide);
        if (s.background) {
            roundRect(ctx, px - 1, y - 1, w + 2, ROW_H + 2, 7, argb(accent, 0.20f * a));
            roundRect(ctx, px, y, w, ROW_H, 6, argb(PANEL, 0.84f * a));
        }
        int tx = px + PAD_X;
        if (s.dot) {
            roundRect(ctx, tx, y + (ROW_H - DOT) / 2, DOT, DOT, DOT / 2, argb(accent, a));
            tx += DOT + 4;
        }
        Text label = Text.literal(name);
        if (s.gradient) {
            float shift = (System.currentTimeMillis() % 6000) / 6000f + index * 0.08f;
            int from = pastel(shift), to = pastel(shift + 0.25f);
            gradientText(ctx, tr, label, tx, y + 3, from, to, a);
        } else {
            ctx.drawText(tr, f(label), tx, y + 3, argb(TEXT, a), false);
        }
        if (keyName != null) { // little key chip on the right
            int kw = width(tr, keyName) + 6;
            int kx = px + w - PAD_X + 2 - kw;
            roundRect(ctx, kx, y + 2, kw, ROW_H - 4, 4, argb(accent, 0.22f * a));
            ctx.drawText(tr, f(keyName), kx + 3, y + 3, argb(lerpRgb(accent, 0xFFFFFF, 0.55f), a), false);
        }
    }

    /** Soft looping pastel: pink → lavender → baby blue → mint → back. */
    static int pastel(float u) {
        Category[] cats = Category.values();
        int[] stops = new int[cats.length];
        for (int i = 0; i < cats.length; i++) stops[i] = cats[i].color; // follows the theme
        u = u - (float) Math.floor(u);
        float p = u * stops.length;
        int i = (int) p;
        return lerpRgb(stops[i % stops.length], stops[(i + 1) % stops.length], p - i);
    }
}
