package dev.bimbimbambam.client.module;

import java.util.List;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.PearlOnHitSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.mixin.ClientPlayerInteractionManagerAccessor;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.util.Hand;

/**
 * Pearl on Hit. When the server reports damage on you from an attacker (a player, unless
 * "players only" is off), the next tick throws an ender pearl at {@link PearlOnHitSettings#pitch}
 * (90 = straight down): select a hotbar pearl, send the look, use it, restore your view and slot.
 * Same throw path as Pearl Catch. Skipped while the pearl is on cooldown or a screen is open.
 *
 * <p>A pearl at your feet teleports you onto the same spot and costs the usual pearl damage.
 * online: any detection = account ban, use an alt.
 */
public final class PearlOnHitModule extends SimpleModule<PearlOnHitSettings> {
    private static PearlOnHitModule instance;

    private boolean pending;
    private long lastThrowMs;

    public PearlOnHitModule(ModSettings root, SettingsStore store) {
        super(root, store, "pearlhit", Category.COMBAT, s -> s.pearlhit, KeySlot.PEARLHIT_TOGGLE);
        instance = this;
    }

    @Override
    protected List<Opt> options() {
        return List.of(
                new Opt.Toggle(key("players"), key("players.desc"),
                        () -> settings().playersOnly, v -> settings().playersOnly = v),
                new Opt.Slider(key("pitch"), key("pitch.desc"), 30, 90, 5, "%.0f°",
                        () -> settings().pitch, v -> settings().pitch = v),
                new Opt.Slider(key("cooldown"), key("cooldown.desc"), 250, 5000, 250, "%.0fms",
                        () -> settings().cooldownMs, v -> settings().cooldownMs = (int) v),
                new Opt.Slider(key("health"), key("health.desc"), 0, 40, 1, "%.0f",
                        () -> settings().healthBelow, v -> settings().healthBelow = v),
                new Opt.Toggle(key("switch_back"), key("switch_back.desc"),
                        () -> settings().switchBack, v -> settings().switchBack = v));
    }

    @Override
    protected void onDisable(MinecraftClient client) {
        pending = false;
    }

    /** Main thread, from the damage packet handler. */
    public static void onDamage(EntityDamageS2CPacket packet) {
        PearlOnHitModule m = instance;
        MinecraftClient client = MinecraftClient.getInstance();
        if (m == null || !m.settings().enabled || client.player == null || client.world == null) return;
        if (packet.entityId() != client.player.getId()) return;
        Entity attacker = packet.sourceCauseId() < 0 ? null : client.world.getEntityById(packet.sourceCauseId());
        if (attacker == null || attacker == client.player) return;
        if (m.settings().playersOnly && !(attacker instanceof PlayerEntity)) return;
        m.pending = true;
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        if (!pending) return;
        pending = false;
        PearlOnHitSettings s = settings();
        ClientPlayerEntity player = client.player;
        if (!s.enabled || !inGame || player == null || client.interactionManager == null || player.isUsingItem()) return;
        long now = System.currentTimeMillis();
        if (now - lastThrowMs < s.cooldownMs) return;
        if (s.healthBelow > 0 && player.getHealth() + player.getAbsorptionAmount() > s.healthBelow) return;

        PlayerInventory inv = player.getInventory();
        int slot = -1;
        for (int i = 0; i < PlayerInventory.HOTBAR_SIZE; i++) {
            if (inv.getStack(i).isOf(Items.ENDER_PEARL)) {
                slot = i;
                break;
            }
        }
        if (slot < 0 || player.getItemCooldownManager().isCoolingDown(inv.getStack(slot))) return;

        int returnSlot = inv.getSelectedSlot();
        float yaw = player.getYaw(), camPitch = player.getPitch();
        float pitch = (float) s.pitch;
        inv.setSelectedSlot(slot);
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(yaw, pitch, player.isOnGround(),
                player.horizontalCollision));
        player.setPitch(pitch);
        client.interactionManager.interactItem(player, Hand.MAIN_HAND); // syncs the slot, uses with this pitch
        player.setPitch(camPitch);
        if (s.switchBack && returnSlot != slot) {
            inv.setSelectedSlot(returnSlot);
            ((ClientPlayerInteractionManagerAccessor) client.interactionManager).bimbimbambam$syncSelectedSlot();
        }
        lastThrowMs = now;
    }
}
