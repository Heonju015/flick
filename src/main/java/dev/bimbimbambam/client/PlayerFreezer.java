package dev.bimbimbambam.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Pins other players to the pose they had when freezing started (position, rotation, hitbox).
 * Local only; on release they interpolate back to their tracked position. With a refresh interval
 * set, the pin is periodically re-captured to the player's current server position so the frozen
 * copy snaps back onto where the server really has them.
 */
public final class PlayerFreezer {
    private record Snapshot(Vec3d pos, float yaw, float pitch, float bodyYaw, float headYaw, long capturedMs) {
        /** First pin: the player is not frozen yet, so the entity pos is still the real one. */
        static Snapshot of(PlayerEntity p, long nowMs) {
            return new Snapshot(p.getEntityPos(), p.getYaw(), p.getPitch(), p.bodyYaw, p.headYaw, nowMs);
        }

        /**
         * Re-pin to the server's real position. The entity pos is the frozen copy we wrote last tick,
         * so the actual position comes from the tracked (last server-sent) position; angles stay current.
         */
        static Snapshot refreshed(PlayerEntity p, long nowMs) {
            return new Snapshot(p.getTrackedPosition().getPos(), p.getYaw(), p.getPitch(), p.bodyYaw, p.headYaw, nowMs);
        }
    }

    private final Map<PlayerEntity, Snapshot> frozen = new HashMap<>();
    private ClientWorld world;

    /**
     * @param excluded a player left alone (BackTrack's target), or null
     * @param refreshMs re-pin each frozen player to its real server position once this many ms pass
     *                  since its last capture; 0 holds the original pin indefinitely
     */
    public void update(MinecraftClient client, boolean active, Entity excluded, int refreshMs) {
        ClientWorld current = client.world;
        if (current != world) {
            frozen.clear();
            world = current;
        }
        if (current == null || client.player == null) return;
        if (!active) {
            releaseAll();
            return;
        }
        long now = System.currentTimeMillis();
        for (AbstractClientPlayerEntity player : current.getPlayers()) {
            if (player == client.player || player.isRemoved()) continue;
            if (player == excluded) {
                frozen.remove(player);
                continue;
            }
            Snapshot snap = frozen.get(player);
            if (snap == null) {
                snap = Snapshot.of(player, now);
                frozen.put(player, snap);
            } else if (refreshMs > 0 && now - snap.capturedMs() >= refreshMs) {
                snap = Snapshot.refreshed(player, now);
                frozen.put(player, snap);
            }
            apply(player, snap);
        }
        frozen.keySet().removeIf(Entity::isRemoved);
    }

    public int frozenCount() {
        return frozen.size();
    }

    private void releaseAll() {
        var it = frozen.keySet().iterator();
        while (it.hasNext()) {
            PlayerEntity player = it.next();
            it.remove();
            if (player.isRemoved()) continue;
            player.updateTrackedPositionAndAngles(player.getTrackedPosition().getPos(), player.getYaw(), player.getPitch());
        }
    }

    private static void apply(PlayerEntity player, Snapshot s) {
        player.setPosition(s.pos());
        player.lastX = player.lastRenderX = s.pos().x;
        player.lastY = player.lastRenderY = s.pos().y;
        player.lastZ = player.lastRenderZ = s.pos().z;
        player.setYaw(s.yaw());
        player.lastYaw = s.yaw();
        player.setPitch(s.pitch());
        player.lastPitch = s.pitch();
        player.bodyYaw = player.lastBodyYaw = s.bodyYaw();
        player.headYaw = player.lastHeadYaw = s.headYaw();
        player.limbAnimator.setSpeed(0f);
    }
}
