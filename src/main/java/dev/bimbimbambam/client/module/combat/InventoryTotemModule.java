package dev.bimbimbambam.client.module.combat;

import dev.bimbimbambam.client.module.Category;
import java.util.List;

import dev.bimbimbambam.client.InventoryTotemSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Items;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.slot.SlotActionType;

/**
 * Inventory Totem. When the offhand totem is used up (or, optionally, the offhand is empty), or the
 * chosen hotbar slot is empty, runs: wait → open the inventory → swap a totem into the offhand and/or
 * the hotbar slot → close it.
 *
 * <p>Hotbar refill uses the number-key swap ({@code clickSlot} with button = hotbar index), the same
 * click as pressing 1-9 over a slot. It only fills the slot when it is empty, so nothing you put
 * there yourself is moved; the totem comes from the main inventory first, never from that slot.
 *
 * <p>The swap is vanilla's offhand swap on the player screen handler ({@code clickSlot} with
 * button 40, {@link SlotActionType#SWAP}), the same click as pressing F over a slot. Opening the
 * player inventory sends nothing to the server in vanilla; closing sends the close packet.
 * If you already have the inventory open, it swaps and leaves it open; if another container is
 * open it waits until it closes.
 *
 * <p>Classification: client inventory actions, applied by the server like manual clicks.
 * Anticheats that check inventory actions while moving can flag it. online: any detection = account ban, use an alt.
 */
public final class InventoryTotemModule extends SimpleModule<InventoryTotemSettings> {
    /** Offhand swap button for SlotActionType.SWAP. */
    private static final int OFFHAND_BUTTON = 40;

    private enum Step { IDLE, WAIT_OPEN, WAIT_SWAP, WAIT_CLOSE }

    private Step step = Step.IDLE;
    private long stepAt;
    private boolean openedByUs;
    private boolean hadTotem;

    public InventoryTotemModule(ModSettings root, SettingsStore store) {
        super(root, store, "invtotem", Category.COMBAT, s -> s.invtotem, KeySlot.INVTOTEM_TOGGLE);
    }

    @Override
    protected List<Opt> rows() {
        return List.of(
                new Opt.Slider(key("open"), key("open.desc"), 0, 500, 25, "%.0fms",
                        () -> settings().openDelayMs, v -> settings().openDelayMs = (int) v),
                new Opt.Slider(key("swap"), key("swap.desc"), 0, 500, 25, "%.0fms",
                        () -> settings().swapDelayMs, v -> settings().swapDelayMs = (int) v),
                new Opt.Slider(key("close"), key("close.desc"), 0, 500, 25, "%.0fms",
                        () -> settings().closeDelayMs, v -> settings().closeDelayMs = (int) v),
                new Opt.Toggle(key("empty"), key("empty.desc"),
                        () -> settings().refillEmpty, v -> settings().refillEmpty = v),
                new Opt.Slider(key("hotbar"), key("hotbar.desc"), 0, 9, 1, "%.0f",
                        () -> settings().hotbarSlot, v -> settings().hotbarSlot = (int) v));
    }

    @Override
    protected void onDisable(MinecraftClient client) {
        finish(client);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        InventoryTotemSettings s = settings();
        ClientPlayerEntity player = client.player;
        if (!s.enabled || player == null || client.interactionManager == null || !player.isAlive()) {
            step = Step.IDLE;
            openedByUs = false;
            hadTotem = false;
            return;
        }
        boolean hasTotem = player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING);
        boolean popped = hadTotem && !hasTotem;
        hadTotem = hasTotem;
        long now = System.currentTimeMillis();

        switch (step) {
            case IDLE -> {
                if (needsWork(player, s, popped)) advance(Step.WAIT_OPEN, now);
            }
            case WAIT_OPEN -> {
                if (!needsWork(player, s, false)) {
                    finish(client);
                } else if (now - stepAt >= s.openDelayMs) {
                    if (client.currentScreen == null) {
                        client.setScreen(new InventoryScreen(player));
                        openedByUs = true;
                        advance(Step.WAIT_SWAP, now);
                    } else if (client.currentScreen instanceof InventoryScreen) {
                        openedByUs = false; // you opened it: swap, but leave it open
                        advance(Step.WAIT_SWAP, now);
                    } // another screen (chest, chat, menu): wait until it closes
                }
            }
            case WAIT_SWAP -> {
                if (!(client.currentScreen instanceof InventoryScreen)) {
                    step = Step.IDLE; // closed under us; the next tick re-detects the empty offhand
                } else if (now - stepAt >= s.swapDelayMs) {
                    PlayerInventory inv = player.getInventory();
                    int hotbar = s.hotbarSlot - 1;
                    if (!player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) {
                        int slot = totemSlot(inv, hotbar);
                        if (slot >= 0) {
                            client.interactionManager.clickSlot(player.playerScreenHandler.syncId, screenSlot(slot),
                                    OFFHAND_BUTTON, SlotActionType.SWAP, player);
                        }
                    }
                    if (hotbar >= 0 && inv.getStack(hotbar).isEmpty()) {
                        int slot = totemSlot(inv, hotbar);
                        if (slot >= 0) {
                            client.interactionManager.clickSlot(player.playerScreenHandler.syncId, screenSlot(slot),
                                    hotbar, SlotActionType.SWAP, player);
                        }
                    }
                    advance(Step.WAIT_CLOSE, now);
                }
            }
            case WAIT_CLOSE -> {
                if (now - stepAt >= s.closeDelayMs) finish(client);
            }
        }
    }

    private void advance(Step next, long now) {
        step = next;
        stepAt = now;
    }

    private void finish(MinecraftClient client) {
        if (openedByUs && client.player != null && client.currentScreen instanceof InventoryScreen) {
            client.player.closeHandledScreen();
        }
        openedByUs = false;
        step = Step.IDLE;
    }

    /** Offhand popped / empty with refill on, or the chosen hotbar slot empty, and a totem to use. */
    private static boolean needsWork(ClientPlayerEntity player, InventoryTotemSettings s, boolean popped) {
        PlayerInventory inv = player.getInventory();
        int hotbar = s.hotbarSlot - 1;
        boolean offhand = !player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)
                && (popped || (s.refillEmpty && player.getOffHandStack().isEmpty()));
        boolean bar = hotbar >= 0 && inv.getStack(hotbar).isEmpty();
        return (offhand || bar) && totemSlot(inv, hotbar) >= 0;
    }

    /**
     * Inventory index (0-35) of a totem, hotbar last so a hotbar totem stays usable, never
     * {@code skip} (the kept hotbar slot, -1 for none); -1 if none.
     */
    static int totemSlot(PlayerInventory inv, int skip) {
        for (int i = PlayerInventory.HOTBAR_SIZE; i < PlayerInventory.MAIN_SIZE; i++) {
            if (inv.getStack(i).isOf(Items.TOTEM_OF_UNDYING)) return i;
        }
        for (int i = 0; i < PlayerInventory.HOTBAR_SIZE; i++) {
            if (i != skip && inv.getStack(i).isOf(Items.TOTEM_OF_UNDYING)) return i;
        }
        return -1;
    }

    /** PlayerScreenHandler slot id for an inventory index: hotbar 0-8 → 36-44, main 9-35 → 9-35. */
    static int screenSlot(int inventoryIndex) {
        return inventoryIndex < PlayerInventory.HOTBAR_SIZE
                ? PlayerScreenHandler.HOTBAR_START + inventoryIndex
                : inventoryIndex;
    }
}
