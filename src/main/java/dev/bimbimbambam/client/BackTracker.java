package dev.bimbimbambam.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * Holds the last player you hit at its position from {@code latencyMs} ago while it moves away from
 * you, for {@link #COMBAT_TIMEOUT_MS} after the last hit. Client-side only: the entity is repositioned
 * locally each end tick; the server keeps its own position.
 */
public final class BackTracker {
    public static final long COMBAT_TIMEOUT_MS = 1000L;
    private static final double MOVING_AWAY_EPSILON = 0.01;

    private final DelayedHistory<Vec3d> history = new DelayedHistory<>();
    private PlayerEntity target;
    private ClientWorld world;
    private long lastAttackMs;
    private boolean delaying;

    public void onAttack(Entity entity, long nowMs) {
        if (!(entity instanceof PlayerEntity player) || entity instanceof ClientPlayerEntity) return;
        if (player != target) {
            release(true);
            target = player;
        }
        lastAttackMs = nowMs;
    }

    /**
     * @param frozen another feature (Lag freeze) owns other players' positions; don't glide back
     * @param targetFrozen the freeze also covers the target: don't move it, just keep tracking it so
     *                     its real position can be rendered
     */
    public void update(MinecraftClient client, boolean active, int latencyMs, long nowMs, boolean frozen,
                       boolean targetFrozen) {
        if (client.world != world) {
            target = null;
            history.clear();
            delaying = false;
            world = client.world;
        }
        ClientPlayerEntity self = client.player;
        if (!active || self == null || target == null || target.isRemoved() || target.isDead()
                || nowMs - lastAttackMs > COMBAT_TIMEOUT_MS) {
            release(!frozen);
            target = null;
            return;
        }

        if (targetFrozen) {
            history.clear();
            delaying = true;
            return;
        }

        Vec3d serverPos = target.getTrackedPosition().getPos();
        history.add(nowMs, serverPos);
        Vec3d delayedPos = history.delayed(nowMs, latencyMs);
        Vec3d selfPos = self.getEntityPos();
        boolean movingAway = serverPos.squaredDistanceTo(selfPos)
                > delayedPos.squaredDistanceTo(selfPos) + MOVING_AWAY_EPSILON;
        if (!movingAway) {
            release(!frozen);
            history.add(nowMs, serverPos);
            return;
        }
        target.setPosition(delayedPos);
        delaying = true;
    }

    public PlayerEntity target() {
        return target;
    }

    /** The target while it is being held back, else null. */
    public PlayerEntity delayedTarget() {
        return delaying ? target : null;
    }

    /** Hitbox at the target's real (server-tracked) position while delaying, else null. */
    public Box serverBox() {
        PlayerEntity t = delayedTarget();
        if (t == null) return null;
        return t.getDimensions(t.getPose()).getBoxAt(t.getTrackedPosition().getPos());
    }

    /** @param glide interpolate back to the tracked position instead of leaving it where it is */
    private void release(boolean glide) {
        if (glide && delaying && target != null && !target.isRemoved()) {
            target.updateTrackedPositionAndAngles(target.getTrackedPosition().getPos(), target.getYaw(), target.getPitch());
        }
        delaying = false;
        history.clear();
    }
}
