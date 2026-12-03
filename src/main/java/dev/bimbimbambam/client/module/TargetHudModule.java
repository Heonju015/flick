package dev.bimbimbambam.client.module;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.List;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.TargetHudSettings;
import dev.bimbimbambam.client.TargetTracker;
import dev.bimbimbambam.client.hud.HudElement;
import dev.bimbimbambam.client.ui.Opt;
import dev.bimbimbambam.client.ui.UiFx;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.PlayerSkinDrawer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/**
 * Target HUD. A rounded card for the last thing you hit: player head (hurt flash + wobble), name,
 * health with a smooth bar and a slower "ghost" bar for recent damage, absorption in gold, and the four
 * armor pieces plus the held item with durability bars. Pops in on the first hit, fades out
 * {@link TargetHudSettings#timeoutSec} after the last one. Client-side display only.
 */
public final class TargetHudModule extends SimpleModule<TargetHudSettings> implements HudElement {
    private static final int W = 156, H = 46, PAD = 6, HEAD = 30;
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final int GOLD = 0xFFE08A;

    private LivingEntity shown;
    private float alpha, shownHp = -1, ghostHp = -1, lastHp = -1;
    private long appearAt, lastFrame, ghostHoldUntil;

    public TargetHudModule(ModSettings root, SettingsStore store) {
        super(root, store, "targethud", Category.RENDER, s -> s.targethud, KeySlot.TARGETHUD_TOGGLE);
    }

    @Override
    protected List<Opt> options() {
        return List.of(
                new Opt.Slider(key("timeout"), key("timeout.desc"), 2, 30, 1, "%.0f초",
                        () -> settings().timeoutSec, v -> settings().timeoutSec = (int) v),
                new Opt.Toggle(key("head"), key("head.desc"), () -> settings().showHead, v -> settings().showHead = v),
                new Opt.Toggle(key("armor"), key("armor.desc"), () -> settings().showArmor, v -> settings().showArmor = v),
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

    @Override
    public int hudWidth(boolean preview) {
        return W;
    }

    @Override
    public int hudHeight(boolean preview) {
        return H;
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
        setHudPos(TargetHudSettings.DEFAULT_X, TargetHudSettings.DEFAULT_Y);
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
        long now = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 16f : Math.min(100f, now - lastFrame);
        lastFrame = now;

        LivingEntity live = TargetTracker.get(settings().timeoutSec * 1000L);
        if (live != null && live != shown) {
            shown = live;
            appearAt = now;
            shownHp = ghostHp = lastHp = hp(live);
        }
        float targetAlpha = live != null ? 1f : 0f;
        alpha += (targetAlpha - alpha) * Math.min(1f, dt / 90f);
        LivingEntity e = shown;
        float a = alpha;
        float pop = UiFx.backOut((now - appearAt) / 280f);
        if (preview && (e == null || a < 0.05f)) {
            e = client.player;
            a = 1f;
            pop = 1f;
        }
        if (preview && e == null) { // no player (title screen): placeholder card to position
            ctx.getMatrices().pushMatrix();
            ctx.getMatrices().translate(x, y);
            draw(ctx, client.textRenderer, null, 20f, 20f, 0f, 1f);
            ctx.getMatrices().popMatrix();
            return;
        }
        if (e == null || a < 0.01f) {
            if (a < 0.01f) shown = null;
            return;
        }
        if (!preview && live == null && a < 0.02f) return;

        float hp = hp(e), max = Math.max(1f, e.getMaxHealth());
        if (shownHp < 0 || preview) shownHp = ghostHp = hp;
        if (hp < lastHp - 0.01f) ghostHoldUntil = now + 350; // ghost waits a moment, then drains
        lastHp = hp;
        shownHp += (hp - shownHp) * Math.min(1f, dt / 80f);
        if (hp >= ghostHp) ghostHp = hp;
        else if (now > ghostHoldUntil) ghostHp += (hp - ghostHp) * Math.min(1f, dt / 260f);

        float hurt = e.hurtTime / 10f;
        float shake = hurt > 0 ? (float) Math.sin(now / 22.0) * hurt * 1.6f : 0f;
        float scale = 0.85f + 0.15f * pop;

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x + W / 2f + shake, y + H / 2f);
        ctx.getMatrices().scale(scale, scale);
        ctx.getMatrices().translate(-W / 2f, -H / 2f);
        draw(ctx, client.textRenderer, e, hp, max, hurt, a);
        ctx.getMatrices().popMatrix();
    }

    private void draw(DrawContext ctx, TextRenderer tr, LivingEntity e, float hp, float max, float hurt, float a) {
        TargetHudSettings s = settings();
        roundRect(ctx, -1, -1, W + 2, H + 2, 10, argb(lerpRgb(ACCENT_2, ACCENT, 0.5f), 0.22f * a));
        roundRect(ctx, 0, 0, W, H, 9, argb(PANEL, 0.92f * a));

        int left = PAD;
        if (s.showHead) {
            int hx = PAD, hy = (H - HEAD) / 2;
            roundRect(ctx, hx - 1, hy - 1, HEAD + 2, HEAD + 2, 5, argb(lerpRgb(ACCENT_2, 0xFFFFFF, 0.3f), 0.55f * a));
            if (e == null) {
                roundRect(ctx, hx, hy, HEAD, HEAD, 4, argb(ACCENT, 0.35f * a));
                ctx.drawText(tr, f("?"), hx + (HEAD - width(tr, "?")) / 2, hy + 11, argb(TEXT, a), false);
            } else if (e instanceof AbstractClientPlayerEntity p) {
                PlayerSkinDrawer.draw(ctx, p.getSkin(), hx, hy, HEAD, argb(lerpRgb(0xFFFFFF, 0xFF8090, hurt), a));
            } else {
                roundRect(ctx, hx, hy, HEAD, HEAD, 4, argb(ACCENT, 0.35f * a));
                String c = e.getName().getString().isEmpty() ? "?" : e.getName().getString().substring(0, 1);
                ctx.drawText(tr, f(Text.literal(c).formatted(Formatting.BOLD)), hx + (HEAD - width(tr, c)) / 2, hy + 11,
                        argb(TEXT, a), false);
            }
            left = hx + HEAD + 7;
        }
        int right = W - PAD;

        String hpText = "♥ " + fmt(hp);
        int hpW = width(tr, hpText);
        ctx.drawText(tr, f(hpText), right - hpW, 7, argb(ACCENT_2, a), false);
        String rawName = e == null ? Text.translatable("bimbimbambam.gui.targethud.sample").getString() : e.getName().getString();
        Text name = Text.literal(trim(tr, rawName, right - hpW - 6 - left)).formatted(Formatting.BOLD);
        ctx.drawText(tr, f(name), left, 7, argb(TEXT, a), false);

        // health bar: track, ghost (recent damage), health gradient, absorption
        int bx = left, by = 19, bw = right - left, bh = 6;
        roundRect(ctx, bx, by, bw, bh, 3, argb(TRACK_OFF, 0.9f * a));
        float healthOnly = e == null ? hp : Math.min(e.getHealth(), max);
        int ghostW = Math.round(bw * Math.min(1f, Math.min(ghostHp, max) / max));
        if (ghostW > 0) roundRect(ctx, bx, by, ghostW, bh, 3, argb(0xFFFFFF, 0.28f * a));
        int hw = Math.round(bw * Math.min(1f, Math.min(e == null ? hp : shownHp, healthOnly) / max));
        if (hw > 0) roundRectHGradient(ctx, bx, by, hw, bh, 3, argb(ACCENT_2, a), argb(ACCENT, a), true, true);
        float abs = e == null ? 0f : e.getAbsorptionAmount();
        if (abs > 0) {
            int aw = Math.round(bw * Math.min(1f, abs / max));
            roundRect(ctx, bx + bw - aw, by + 1, aw, bh - 2, 2, argb(GOLD, 0.85f * a));
        }

        if (!s.showArmor) return;
        int ix = left, iy = 28;
        for (EquipmentSlot slot : ARMOR) {
            item(ctx, e == null ? ItemStack.EMPTY : e.getEquippedStack(slot), ix, iy, a);
            ix += 18;
        }
        item(ctx, e == null ? ItemStack.EMPTY : e.getMainHandStack(), ix + 4, iy, a);
    }

    /** Item at 3/4 size with a rounded durability bar under it. */
    private static void item(DrawContext ctx, ItemStack stack, int x, int y, float a) {
        roundRect(ctx, x - 1, y - 1, 14, 14, 4, argb(SURFACE, 0.05f * a));
        if (stack.isEmpty()) return;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(x, y);
        ctx.getMatrices().scale(0.75f, 0.75f);
        ctx.drawItem(stack, 0, 0);
        ctx.getMatrices().popMatrix();
        if (stack.isDamageable() && stack.getMaxDamage() > 0) {
            float frac = 1f - stack.getDamage() / (float) stack.getMaxDamage();
            int color = frac > 0.5f ? lerpRgb(0xFFE08A, 0xA8EBD6, (frac - 0.5f) * 2f) : lerpRgb(0xFF8FA3, 0xFFE08A, frac * 2f);
            roundRect(ctx, x, y + 13, 12, 2, 1, argb(TRACK_OFF, a));
            roundRect(ctx, x, y + 13, Math.max(1, Math.round(12 * frac)), 2, 1, argb(color, a));
        }
    }

    private static float hp(LivingEntity e) {
        return e.getHealth() + e.getAbsorptionAmount();
    }

    private static String fmt(float v) {
        float r = Math.round(v * 2f) / 2f;
        return r == (int) r ? Integer.toString((int) r) : String.format("%.1f", r);
    }
}
