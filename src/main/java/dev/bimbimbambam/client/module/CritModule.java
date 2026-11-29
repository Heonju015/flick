package dev.bimbimbambam.client.module;

import dev.bimbimbambam.client.CritSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.CritSettingsScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.text.Text;

/**
 * Criticals. A vanilla crit needs the server to see you airborne and falling
 * ({@code fallDistance > 0 && !isOnGround()}) with the attack cooldown charged. FakeLag holds your
 * movement packets, so the server often still has you on the ground when it processes the hit and
 * denies the crit. This sends the minimal up-then-down movement right before the attack packet, so
 * the server registers a short fall and counts the crit.
 *
 * <p>Only fires when you are grounded and would otherwise get no crit; a real jump-crit is left
 * alone. The move packets go through the same send path as everything else, so with FakeLag holding
 * they queue in order ahead of the attack and still arrive before it.
 *
 * <p>account-risk: packet crits are a known anticheat signal; use an alt.
 */
public final class CritModule implements Module {
    /** Fall height faked between the two packets. 1/16 block is enough for fallDistance > 0. */
    private static final double HOP = 0.0625; // unverified: some servers want a larger drop; tune if crits miss

    private static CritModule instance;

    private final ModSettings root;
    private final SettingsStore store;

    public CritModule(ModSettings root, SettingsStore store) {
        this.root = root;
        this.store = store;
        instance = this;
    }

    private CritSettings settings() {
        return root.crit;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.crit");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.crit.desc");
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
    public KeySlot toggleKey() {
        return KeySlot.CRIT_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new CritSettingsScreen(parent, root, store);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    @Override
    public void cancel(MinecraftClient client) {
    }

    /**
     * Called from the attack mixin at the HEAD of {@code attackEntity}, before the attack packet is
     * sent. Sends the fake fall so the server scores a crit.
     */
    public static void onAttack(PlayerEntity attacker, Entity target) {
        CritModule module = instance;
        if (module == null || !module.settings().enabled) return;
        if (!(attacker instanceof ClientPlayerEntity player)) return;
        if (!eligible(player)) return;

        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        boolean hc = player.horizontalCollision;
        // Up a hair (airborne), then back down: the second packet is a short fall -> fallDistance > 0.
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(x, y + HOP, z, false, hc));
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.PositionAndOnGround(x, y, z, false, hc));
    }

    /** Only force a crit when a natural one is impossible (grounded, dry, not climbing/riding/gliding). */
    private static boolean eligible(ClientPlayerEntity player) {
        return player.isOnGround()
                && !player.isTouchingWater()
                && !player.isClimbing()
                && !player.hasVehicle()
                && !player.isGliding();
    }
}
