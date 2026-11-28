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
 * Local only; on release they interpolate back to their tracked position.
 */
public final class PlayerFreezer {
    private record Snapshot(Vec3d pos, float yaw, float pitch, float bodyYaw, float headYaw) {
        static Snapshot of(PlayerEntity p) {
            return new Snapshot(p.getEntityPos(), p.getYaw(), p.getPitch(), p.bodyYaw, p.headYaw);
        }
    }

    private final Map<PlayerEntity, Snapshot> frozen = new HashMap<>();
    private ClientWorld world;

    /** @param excluded a player left alone (BackTrack's target), or null */
    public void update(MinecraftClient client, boolean active, Entity excluded) {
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
        for (AbstractClientPlayerEntity player : current.getPlayers()) {
            if (player == client.player || player.isRemoved()) continue;
            if (player == excluded) {
                frozen.remove(player);
                continue;
            }
            apply(player, frozen.computeIfAbsent(player, Snapshot::of));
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
