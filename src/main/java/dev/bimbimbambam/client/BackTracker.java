package dev.bimbimbambam.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * BackTrack, client-side: after you attack a player, while that player is moving away from you,
 * it is shown (and its hitbox placed) at its server position from {@code latency} ago instead of
 * the latest one. As soon as it stops moving away, or you stop attacking it, it glides back to
 * its real position. Only the target is affected; nothing else lags.
 *
 * Server position updates keep arriving and keep updating the entity's {@code TrackedPosition}
 * (the "server pos"); this samples it every tick and re-applies the delayed one at the end of
 * the tick, after interpolation. Whether a hit on the delayed position deals damage is decided by
 * the server against its own positions.
 *
 * Main thread only.
 */
public final class BackTracker {
    /** Stop backtracking a target this long after the last attack on it. */
    public static final long COMBAT_TIMEOUT_MS = 1000;
    /** Ignore tiny distance differences (interpolation noise) when deciding "moving away". */
    private static final double MOVING_AWAY_EPSILON = 0.01;

    private final DelayedHistory<Vec3d> history = new DelayedHistory<>();
    private PlayerEntity target;
    private ClientWorld world;
    private long lastAttackMs;
    private boolean delaying;

    /** Called when the local player attacks {@code entity}. */
    public void onAttack(Entity entity, long nowMs) {
        if (!(entity instanceof PlayerEntity player) || entity instanceof ClientPlayerEntity) return;
        if (player != target) {
            release();
            target = player;
        }
        lastAttackMs = nowMs;
    }

    /** Call once per client tick, at the end of the tick. */
    public void update(MinecraftClient client, boolean active, int latencyMs, long nowMs) {
        if (client.world != world) {
            // Entities of the old world are gone; nothing to release.
            target = null;
            history.clear();
            delaying = false;
            world = client.world;
        }
        ClientPlayerEntity self = client.player;
        if (!active || self == null || target == null || target.isRemoved() || target.isDead()
                || nowMs - lastAttackMs > COMBAT_TIMEOUT_MS) {
            release();
            target = null;
            return;
        }

        Vec3d serverPos = target.getTrackedPosition().getPos();
        history.add(nowMs, serverPos);
        Vec3d delayedPos = history.delayed(nowMs, latencyMs);

        Vec3d selfPos = self.getEntityPos();
        boolean movingAway = serverPos.squaredDistanceTo(selfPos) > delayedPos.squaredDistanceTo(selfPos) + MOVING_AWAY_EPSILON;
        if (!movingAway) {
            // Coming closer (or standing): the real position is better. Restart the delay from here.
            release();
            history.add(nowMs, serverPos);
            return;
        }
        target.setPosition(delayedPos); // moves the hitbox too; lastRenderX stays for smooth motion
        delaying = true;
    }

    /** Player in combat (attacked within the timeout), delayed or not; null when none. */
    public PlayerEntity target() {
        return target;
    }

    /** Target whose position is being delayed right now, or null. */
    public PlayerEntity delayedTarget() {
        return delaying ? target : null;
    }

    /** Hitbox at the target's latest server position, or null when nothing is delayed. */
    public Box serverBox() {
        PlayerEntity t = delayedTarget();
        if (t == null) return null;
        return t.getDimensions(t.getPose()).getBoxAt(t.getTrackedPosition().getPos());
    }

    private void release() {
        if (delaying && target != null && !target.isRemoved()) {
            target.updateTrackedPositionAndAngles(target.getTrackedPosition().getPos(), target.getYaw(), target.getPitch());
        }
        delaying = false;
        history.clear();
    }
}
