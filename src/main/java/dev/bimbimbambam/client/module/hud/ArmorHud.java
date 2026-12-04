package dev.bimbimbambam.client.module.hud;

import static dev.bimbimbambam.client.ui.Ui.*;

import java.util.ArrayList;
import java.util.List;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.FeatureSettings.ArmorConfig;
import dev.bimbimbambam.client.module.option.Option;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/** Worn armor (helmet first) and the held item, each with remaining durability. */
public final class ArmorHud extends HudModule<ArmorConfig> {
    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final int ROW = 18;

    private final List<ItemStack> stacks = new ArrayList<>();

    public ArmorHud(ModSettings root, SettingsStore store) {
        super("armor", root, store, s -> s.features.armor);
    }

    @Override
    protected List<Option> extraOptions(ArmorConfig c) {
        return List.of(
                Option.bool("bimbimbambam.opt.durability", () -> c.durability, v -> c.durability = v),
                Option.bool("bimbimbambam.opt.main_hand", () -> c.mainHand, v -> c.mainHand = v));
    }

    @Override
    public Size measure(MinecraftClient client, TextRenderer tr, boolean preview) {
        stacks.clear();
        if (client.player != null) {
            for (EquipmentSlot slot : ARMOR) {
                ItemStack s = client.player.getEquippedStack(slot);
                if (!s.isEmpty()) stacks.add(s);
            }
            if (config().mainHand && !client.player.getMainHandStack().isEmpty()) {
                stacks.add(client.player.getMainHandStack());
            }
        }
        if (stacks.isEmpty()) {
            if (!preview) return null;
            stacks.add(new ItemStack(Items.DIAMOND_HELMET));
            stacks.add(new ItemStack(Items.DIAMOND_CHESTPLATE));
            stacks.add(new ItemStack(Items.DIAMOND_LEGGINGS));
            stacks.add(new ItemStack(Items.DIAMOND_BOOTS));
        }
        int textW = 0;
        if (config().durability) {
            for (ItemStack s : stacks) textW = Math.max(textW, tr.getWidth(durabilityText(s)));
        }
        return new Size(PAD + 16 + (textW > 0 ? 4 + textW : 0) + PAD, 2 + stacks.size() * ROW);
    }

    @Override
    public void render(DrawContext ctx, MinecraftClient client, TextRenderer tr, Size size, boolean preview) {
        drawBox(ctx, size.w(), size.h());
        int y = 2;
        for (ItemStack s : stacks) {
            ctx.drawItem(s, PAD, y);
            if (config().durability) {
                String text = durabilityText(s);
                if (!text.isEmpty()) {
                    int color = s.isDamageable() ? s.getItemBarColor() : TEXT;
                    ctx.drawText(tr, text, PAD + 20, y + 4, argb(color, 1f), true);
                }
            } else {
                ctx.drawStackOverlay(tr, s, PAD, y);
            }
            y += ROW;
        }
    }

    private static String durabilityText(ItemStack s) {
        if (s.isDamageable()) return String.valueOf(s.getMaxDamage() - s.getDamage());
        return s.getCount() > 1 ? String.valueOf(s.getCount()) : "";
    }
}
