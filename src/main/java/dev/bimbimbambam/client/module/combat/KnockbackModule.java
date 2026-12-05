package dev.bimbimbambam.client.module.combat;

import java.util.List;
import dev.bimbimbambam.client.module.option.Option;
import dev.bimbimbambam.client.module.ConfigModule;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.KnockbackSettings;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/**
 * Cancels velocity updates for the local player that arrive within {@link #HIT_WINDOW_MS} of a damage
 * packet for it, i.e. hit knockback. Damage itself is server-side and still applies; velocity not
 * preceded by damage (explosions without damage, rods, server pushes) is left alone.
 */
public final class KnockbackModule extends ConfigModule<KnockbackSettings> {
    public static final long HIT_WINDOW_MS = 250L;
    private static KnockbackModule instance;

    private long lastHurtMs = Long.MIN_VALUE / 2;

    public KnockbackModule(ModSettings root, SettingsStore store) {
        super("knockback", Category.MOVEMENT, root, store, s -> s.knockback, c -> List.of(
                Option.key(KeySlot.KNOCKBACK_TOGGLE),
                Option.note("bimbimbambam.gui.knockback.note", "bimbimbambam.gui.knockback.note.desc")));
        instance = this;
    }

    private KnockbackSettings settings() {
        return config();
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    @Override
    public void cancel(MinecraftClient client) {
    }

    /** Main thread, after {@code onEntityDamage} is forced onto it. */
    public static void onDamage(int entityId) {
        KnockbackModule module = instance;
        if (module == null || !isSelf(entityId)) return;
        module.lastHurtMs = Util.getMeasuringTimeMs();
    }

    /** Main thread, from {@code onEntityVelocityUpdate}. @return true to cancel the packet */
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

    @Override
    public KeySlot toggleKey() {
        return KeySlot.KNOCKBACK_TOGGLE;
    }

    @Override
    protected void onToggled(boolean enabled) {
        if (!enabled) cancel(MinecraftClient.getInstance());
    }
}
