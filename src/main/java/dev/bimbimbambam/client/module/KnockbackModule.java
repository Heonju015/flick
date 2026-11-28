package dev.bimbimbambam.client.module;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.KnockbackSettings;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.KnockbackSettingsScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/**
 * Knockback: when you are hit, the knockback push the server sends you is dropped, so you
 * don't move. Damage is unaffected (the server applies it).
 *
 * Vanilla sends a hit as a damage packet for you, then, in the same server tick, a velocity
 * packet carrying the knockback. {@code ClientPlayNetworkHandlerMixin} reports the first and asks
 * about the second: a velocity packet for you within {@link #HIT_WINDOW_MS} of taking damage is
 * dropped. Velocity the server sends without a hit (fishing rod pull, plugin launch pads) and
 * explosion knockback (wind charges, TNT) still apply.
 *
 * Both hooks run on the main thread (after the handler's main-thread hop).
 */
public final class KnockbackModule implements Module {
    /** Damage and its knockback leave the server in the same tick; this covers network jitter. */
    public static final long HIT_WINDOW_MS = 250;

    /** Read by the mixin; set once at client init. */
    private static KnockbackModule instance;

    private final ModSettings root;
    private final SettingsStore store;
    private long lastHurtMs = Long.MIN_VALUE / 2;

    public KnockbackModule(ModSettings root, SettingsStore store) {
        this.root = root;
        this.store = store;
        instance = this;
    }

    private KnockbackSettings settings() {
        return root.knockback;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.knockback");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.knockback.desc");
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
        return KeySlot.KNOCKBACK_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new KnockbackSettingsScreen(parent, root, store);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        // Purely packet-driven.
    }

    @Override
    public void cancel(MinecraftClient client) {
        // Nothing in flight.
    }

    // ---------------------------------------------------------------- packet hooks (main thread)

    /** A damage packet arrived for {@code entityId}. */
    public static void onDamage(int entityId) {
        KnockbackModule module = instance;
        if (module == null || !isSelf(entityId)) return;
        module.lastHurtMs = Util.getMeasuringTimeMs();
    }

    /** @return true to drop this velocity packet (knockback from a hit on you) */
    public static boolean shouldDropVelocity(int entityId) {
        KnockbackModule module = instance;
        if (module == null || !module.settings().enabled || !isSelf(entityId)) return false;
        return withinHitWindow(Util.getMeasuringTimeMs(), module.lastHurtMs);
    }

    static boolean withinHitWindow(long nowMs, long lastHurtMs) {
        long since = nowMs - lastHurtMs;
        return since >= 0 && since <= HIT_WINDOW_MS;
    }

    private static boolean isSelf(int entityId) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        return player != null && player.getId() == entityId;
    }
}
