package dev.bimbimbambam.client.module.combat;

import java.util.List;
import dev.bimbimbambam.client.module.option.Option;
import dev.bimbimbambam.client.module.ConfigModule;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.KeepDistanceSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

/**
 * Keep Distance. Each start tick, finds the nearest other player within {@link #ENGAGE_RANGE} and
 * drives the player's horizontal velocity toward the ring at {@link KeepDistanceSettings#distance}:
 * push out when too close, close in when too far. It moves you with normal movement, so the server
 * sees ordinary position updates; it does not touch your attack reach.
 *
 * <p>account-risk: automated movement at a fixed range is an anticheat signal; use an alt.
 */
public final class KeepDistanceModule extends ConfigModule<KeepDistanceSettings> {
    /** Only react to a target within this horizontal distance (blocks). */
    private static final double ENGAGE_RANGE = 8.0;
    /** No correction while within this of the target gap, so you don't jitter on the ring. */
    private static final double DEAD_ZONE = 0.15;
    /** Max horizontal velocity the correction applies per tick (~sprint speed). */
    private static final double MAX_STEP = 0.35; // unverified: raise for a snappier hold, lower to be subtle

    public KeepDistanceModule(ModSettings root, SettingsStore store) {
        super("keepdist", Category.MOVEMENT, root, store, s -> s.keepdist, c -> List.of(
                Option.key(KeySlot.KEEPDIST_TOGGLE),
                Option.decimal("bimbimbambam.gui.keepdist.distance", KeepDistanceSettings.MIN_DISTANCE,
                        KeepDistanceSettings.MAX_DISTANCE, KeepDistanceSettings.DISTANCE_STEP, "%.1f",
                        "bimbimbambam.gui.keepdist.distance.value", () -> c.distance, v -> c.distance = v),
                Option.note("bimbimbambam.gui.keepdist.note", "bimbimbambam.gui.keepdist.note.desc")));
    }

    private KeepDistanceSettings settings() {
        return config();
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        if (!inGame || !settings().enabled) return;
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) return;

        PlayerEntity target = nearestTarget(client, player);
        if (target == null) return;

        double dx = player.getX() - target.getX();
        double dz = player.getZ() - target.getZ();
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d < 1.0e-3) return; // on top of each other: no horizontal direction

        double diff = settings().distance - d; // > 0 too close (push out), < 0 too far (close in)
        if (Math.abs(diff) < DEAD_ZONE) return;

        // Unit vector from the target toward the player; move along it by the clamped gap error.
        double step = Math.max(-MAX_STEP, Math.min(MAX_STEP, diff));
        double vx = dx / d * step;
        double vz = dz / d * step;
        player.setVelocity(new Vec3d(vx, player.getVelocity().y, vz));
    }

    private static PlayerEntity nearestTarget(MinecraftClient client, ClientPlayerEntity self) {
        double bestSq = ENGAGE_RANGE * ENGAGE_RANGE;
        PlayerEntity best = null;
        for (PlayerEntity p : client.world.getPlayers()) {
            if (p == self || p.isRemoved() || !p.isAlive() || p.isSpectator() || self.isTeammate(p)) continue;
            double dx = p.getX() - self.getX();
            double dz = p.getZ() - self.getZ();
            double horizSq = dx * dx + dz * dz;
            if (horizSq <= bestSq) {
                bestSq = horizSq;
                best = p;
            }
        }
        return best;
    }

    @Override
    public void cancel(MinecraftClient client) {
    }

    @Override
    public KeySlot toggleKey() {
        return KeySlot.KEEPDIST_TOGGLE;
    }

    @Override
    protected void onToggled(boolean enabled) {
        if (!enabled) cancel(MinecraftClient.getInstance());
    }
}
