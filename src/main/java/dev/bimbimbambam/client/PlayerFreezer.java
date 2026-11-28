package dev.bimbimbambam.client;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;

/**
 * Client-side only: while active, other players are pinned to where they were when the freeze
 * started (or when they first came into view), so they look like they're standing still.
 *
 * Position updates from the server keep arriving and keep updating each entity's
 * {@code TrackedPosition}; this just re-applies the snapshot at the end of every client tick,
 * after interpolation has run. The pinned position is also the hitbox, so the crosshair
 * targets the frozen image. On release, each player interpolates to its latest tracked position.
 *
 * Whether an attack on the frozen image deals damage is decided by the server against its own
 * positions, not this one; see the Lag module's description.
 *
 * Limit: a server teleport applied between ticks can show for up to one frame (≤ 50 ms) before
 * the next re-apply.
 */
public final class PlayerFreezer {
    private record Snapshot(Vec3d pos, float yaw, float pitch, float bodyYaw, float headYaw) {
        static Snapshot of(PlayerEntity p) {
            return new Snapshot(p.getEntityPos(), p.getYaw(), p.getPitch(), p.bodyYaw, p.headYaw);
        }
    }

    private final Map<PlayerEntity, Snapshot> frozen = new HashMap<>();
    private ClientWorld world;

    /**
     * Call once per client tick, at the end of the tick. Main thread only.
     * @param excluded a player left alone this tick (the one BackTrack is delaying), or null; it is
     *                 frozen again where it stands once it is no longer excluded
     */
    public void update(MinecraftClient client, boolean active, Entity excluded) {
        ClientWorld current = client.world;
        if (current != world) {
            // New world or disconnected: the old entities are gone, nothing to release.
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
        frozen.keySet().removeIf(PlayerEntity::isRemoved);
    }

    public int frozenCount() {
        return frozen.size();
    }

    private void releaseAll() {
        for (Iterator<PlayerEntity> it = frozen.keySet().iterator(); it.hasNext(); ) {
            PlayerEntity player = it.next();
            it.remove();
            if (player.isRemoved()) continue;
            // Glide to where the server says the player is now; the next rotation packet fixes yaw/pitch.
            player.updateTrackedPositionAndAngles(player.getTrackedPosition().getPos(), player.getYaw(), player.getPitch());
        }
    }

    private static void apply(PlayerEntity player, Snapshot s) {
        player.setPosition(s.pos()); // also moves the hitbox
        player.lastX = player.lastRenderX = s.pos().x;
        player.lastY = player.lastRenderY = s.pos().y;
        player.lastZ = player.lastRenderZ = s.pos().z;
        player.setYaw(s.yaw());
        player.lastYaw = s.yaw();
        player.setPitch(s.pitch());
        player.lastPitch = s.pitch();
        player.bodyYaw = player.lastBodyYaw = s.bodyYaw();
        player.headYaw = player.lastHeadYaw = s.headYaw();
        // Interpolation still nudges the entity inside each tick; without this the legs keep walking.
        player.limbAnimator.setSpeed(0f);
    }
}
