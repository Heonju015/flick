package dev.bimbimbambam.client.module.combat;

import dev.bimbimbambam.client.BodyRotation;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.math.Vec3d;

/**
 * Face a point with the body and head only. A rotation-only packet goes out right away (so the
 * interaction sent after it is aimed), and {@link BodyRotation#SHARED} snaps to the same angles so the
 * movement packets and your third-person model keep it; the camera never moves. The body turns back to
 * the camera on the following ticks (AutoMace ticks the shared rotation every tick, enabled or not).
 */
final class SilentLook {
    private SilentLook() {
    }

    static void at(ClientPlayerEntity player, Vec3d point) {
        float[] a = AuraModule.angles(player.getEyePos(), point);
        rotate(player, a[0], a[1]);
    }

    static void rotate(ClientPlayerEntity player, float yaw, float pitch) {
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(yaw, pitch, player.isOnGround(),
                player.horizontalCollision));
        BodyRotation.SHARED.snap(player.getYaw(), player.getPitch(), yaw, pitch);
    }

    /** Head pitch only (body and yaw stay with the camera): rotation packet now, model keeps it. */
    static void head(ClientPlayerEntity player, float pitch) {
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(player.getYaw(), pitch,
                player.isOnGround(), player.horizontalCollision));
        BodyRotation.SHARED.snapHead(player.getYaw(), player.getPitch(), pitch);
    }

    /** Server rotation back to the camera now (before an attack that has to go where you look). */
    static void release(ClientPlayerEntity player) {
        BodyRotation body = BodyRotation.SHARED;
        if (!body.active()) return;
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(player.getYaw(), player.getPitch(),
                player.isOnGround(), player.horizontalCollision));
        body.reset();
    }
}
