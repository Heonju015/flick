package dev.bimbimbambam.client.module;

import java.util.function.BooleanSupplier;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.SpearSettings;
import dev.bimbimbambam.client.mixin.ClientPlayerInteractionManagerAccessor;
import dev.bimbimbambam.client.ui.SpearSettingsScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.text.Text;

/**
 * Spear swap: left-click while holding a wind charge → select a hotbar spear,
 * run vanilla's own attack with it, select the wind charge again.
 *
 * Driven from {@code MinecraftClientMixin} at the head of {@code doAttack}, so the
 * spear attack is exactly vanilla's (piercing jab, reach, minimum-charge check).
 * The client normally syncs the held slot in {@code ClientPlayerInteractionManager.tick()},
 * which runs before input handling; the swap back is synced explicitly so the server
 * receives slot(spear) → attack → slot(wind charge) in the same tick.
 */
public final class SpearModule implements Module {
    /** Read by the mixin; set once at client init. */
    private static SpearModule instance;

    /** How the held slot is re-synced after the swap. Swappable so the injector can drop the mixin. */
    public interface SlotSync {
        void sync(Object interactionManager);
    }

    /**
     * Default (Fabric mod) path: the loom-remapped accessor invoker. The injector replaces this
     * with a reflective call via {@code SpearModule.setSlotSync}, since no mixin is applied there.
     */
    private static volatile SlotSync slotSync = interactionManager ->
            ((ClientPlayerInteractionManagerAccessor) interactionManager).bimbimbambam$syncSelectedSlot();

    public static void setSlotSync(SlotSync sync) {
        slotSync = sync;
    }

    private final ModSettings root;
    private final SettingsStore store;

    public SpearModule(ModSettings root, SettingsStore store) {
        this.root = root;
        this.store = store;
        instance = this;
    }

    private SpearSettings settings() {
        return root.spear;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.spear");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.spear.desc");
    }

    @Override
    public boolean isEnabled() {
        return settings().enabled;
    }

    @Override
    public void setEnabled(boolean enabled) {
        settings().enabled = enabled;
        store.save(root);
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new SpearSettingsScreen(parent, root, store);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        // Purely event-driven (left-click); nothing to do per tick.
    }

    @Override
    public void cancel(MinecraftClient client) {
        // Swaps complete synchronously inside one doAttack call; nothing can be in flight.
    }

    // ---------------------------------------------------------------- attack hook

    /**
     * Called by the mixin at the head of {@code MinecraftClient.doAttack()}.
     *
     * @param vanillaAttack runs the original doAttack (the mixin guards against re-entry)
     * @return the attack result if the swap happened, or null to let vanilla proceed untouched
     */
    public static Boolean tryAttack(MinecraftClient client, BooleanSupplier vanillaAttack) {
        SpearModule module = instance;
        if (module == null || !module.settings().enabled) return null;

        ClientPlayerEntity player = client.player;
        if (player == null || client.interactionManager == null) return null;
        if (!player.getMainHandStack().isOf(Items.WIND_CHARGE)) return null;

        PlayerInventory inventory = player.getInventory();
        int spearSlot = findSpearSlot(inventory, module.settings().priority);
        if (spearSlot < 0) return null; // no spear: plain wind-charge left-click

        int windSlot = inventory.getSelectedSlot();
        inventory.setSelectedSlot(spearSlot);
        try {
            return vanillaAttack.getAsBoolean();
        } finally {
            inventory.setSelectedSlot(windSlot);
            slotSync.sync(client.interactionManager);
        }
    }

    /** Hotbar slot the swap would use right now, or -1. Also used by the settings screen preview. */
    public static int findSpearSlot(PlayerInventory inventory, SpearSettings.Priority priority) {
        int[] tiers = new int[PlayerInventory.HOTBAR_SIZE];
        for (int slot = 0; slot < tiers.length; slot++) tiers[slot] = spearTier(inventory.getStack(slot));
        return SpearSettings.pickSlot(tiers, priority);
    }

    /**
     * Material tier of a spear, higher is stronger; -1 if not a spear. Based on the base
     * material only, enchantments are not considered. Unknown items in the spears tag
     * (e.g. added by a datapack) rank lowest.
     */
    static int spearTier(ItemStack stack) {
        if (stack.isEmpty() || !stack.isIn(ItemTags.SPEARS)) return -1;
        Item item = stack.getItem();
        if (item == Items.NETHERITE_SPEAR) return 6;
        if (item == Items.DIAMOND_SPEAR) return 5;
        if (item == Items.IRON_SPEAR) return 4;
        if (item == Items.COPPER_SPEAR) return 3;
        if (item == Items.STONE_SPEAR) return 2;
        if (item == Items.GOLDEN_SPEAR || item == Items.WOODEN_SPEAR) return 1;
        return 0;
    }
}
