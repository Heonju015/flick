package dev.bimbimbambam.client.module;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.SpearSettings;
import dev.bimbimbambam.client.SwapGate;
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
import net.minecraft.util.Util;

/**
 * Spear swap: left-click while holding a wind charge → select a hotbar spear,
 * run vanilla's own attack with it, select the wind charge again.
 *
 * Driven from {@code MinecraftClientMixin} at the head of {@code doAttack}, so the
 * spear attack is exactly vanilla's (piercing jab, reach, minimum-charge check).
 * The client normally syncs the held slot in {@code ClientPlayerInteractionManager.tick()},
 * which runs before input handling.
 *
 * After the jab the spear stays selected for a random {@link #MIN_HOLD_MS}..{@link #MAX_HOLD_MS} ms, then
 * the wind charge is selected again and synced explicitly. The hold is shorter than a client tick (50 ms),
 * so the return is checked every rendered frame ({@link #onFrame}); {@link #onTick} is the fallback when
 * no world frame is drawn. The actual hold is therefore rounded up to the next frame.
 */
public final class SpearModule implements Module {
    /** Read by the mixin; set once at client init. */
    private static SpearModule instance;

    public static final long MIN_HOLD_MS = 20;
    public static final long MAX_HOLD_MS = 30;

    private final ModSettings root;
    private final SettingsStore store;

    /** Wind charge slot to go back to after the hold, or -1 when no return is pending. */
    private int returnSlot = -1;
    /** Spear slot that is being held; a manual slot change cancels the return. */
    private int heldSpearSlot = -1;
    private long returnAtMs;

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
    public Category category() {
        return Category.COMBAT;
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
        if (returnSlot < 0) return;
        if (Util.getMeasuringTimeMs() >= returnAtMs || !inGame) swapBack(client);
    }

    /** Per-frame check so a sub-tick hold is honoured; registered on a world render event. */
    public void onFrame(MinecraftClient client) {
        if (returnSlot < 0) return;
        boolean inGame = client.player != null && client.currentScreen == null && client.isWindowFocused();
        if (Util.getMeasuringTimeMs() >= returnAtMs || !inGame) swapBack(client);
    }

    @Override
    public void cancel(MinecraftClient client) {
        swapBack(client);
    }

    /** Selects the wind charge again (unless the player picked another slot meanwhile) and syncs it. */
    private void swapBack(MinecraftClient client) {
        if (returnSlot < 0) return;
        int slot = returnSlot;
        returnSlot = -1;
        ClientPlayerEntity player = client.player;
        if (player == null || client.interactionManager == null) return;
        PlayerInventory inventory = player.getInventory();
        if (inventory.getSelectedSlot() != heldSpearSlot) return; // player switched slots themselves
        inventory.setSelectedSlot(slot);
        ((ClientPlayerInteractionManagerAccessor) client.interactionManager).bimbimbambam$syncSelectedSlot();
        SwapGate.SHARED.record(SwapGate.Source.SPEAR, Util.getMeasuringTimeMs());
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

        // AutoMace swapped moments ago: swallow this click instead of swapping again too soon.
        long now = Util.getMeasuringTimeMs();
        if (!SwapGate.SHARED.canSwap(SwapGate.Source.SPEAR, now)) return Boolean.FALSE;
        SwapGate.SHARED.record(SwapGate.Source.SPEAR, now);

        int windSlot = inventory.getSelectedSlot();
        inventory.setSelectedSlot(spearSlot);
        boolean result = vanillaAttack.getAsBoolean(); // attackEntity syncs the spear slot first
        // Keep the spear in hand briefly so the swap is visible; onTick swaps back.
        module.returnSlot = windSlot;
        module.heldSpearSlot = spearSlot;
        module.returnAtMs = now + ThreadLocalRandom.current().nextLong(MIN_HOLD_MS, MAX_HOLD_MS + 1);
        return result;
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
