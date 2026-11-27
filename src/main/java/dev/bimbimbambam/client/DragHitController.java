package dev.bimbimbambam.client;

import java.util.Optional;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

/**
 * Automates the manual drag hit: look where the target should fly, hit, look back.
 *
 * Vanilla applies the sprint / Knockback-enchant bonus along the attacker's
 * yaw at the moment the attack packet is handled, so the server must have
 * the redirected yaw before the attack arrives. Sequence, driven from
 * START_CLIENT_TICK:
 *
 *   tick N   : set yaw to the knock direction. The player's own tick later in
 *              tick N sends it as the normal movement/look packet.
 *   tick N+1 : send the attack (queued after tick N's look packet), then
 *              restore the yaw, which goes out with tick N+1's movement packet.
 *
 * The server sees look(dir) → attack → look(original): the same order as
 * doing it by hand, compressed to one tick.
 */
public final class DragHitController {
    private enum Phase { IDLE, WAITING_FOR_CHARGE, ROTATED }

    private final FlickSettings settings;
    /** Persists settings after a change made from in-game (mode switch key). */
    private final Runnable saveSettings;
    private Phase phase = Phase.IDLE;
    private LivingEntity target;
    private int waitedTicks;
    private float savedYaw;
    private float savedPitch;

    public DragHitController(FlickSettings settings, Runnable saveSettings) {
        this.settings = settings;
        this.saveSettings = saveSettings;
    }

    public void cycleMode(ClientPlayerEntity player) {
        settings.mode = settings.mode.next();
        saveSettings.run();
        player.sendMessage(Text.translatable(settings.mode.translationKey()), true);
    }

    /** Aborts an in-flight sequence (e.g. the settings menu opened), restoring rotation if already turned. */
    public void cancel(ClientPlayerEntity player) {
        if (phase == Phase.ROTATED && player != null) restoreRotation(player);
        reset();
    }

    /** Called on the drag-hit key press edge. Ignored while a hit is in progress. */
    public void request(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || phase != Phase.IDLE) return;

        Entity looked = client.targetedEntity;
        if (!(looked instanceof LivingEntity living) || looked == player || !living.isAlive()) {
            player.sendMessage(Text.translatable("bimbimbambam.msg.no_target"), true);
            return;
        }
        target = living;
        waitedTicks = 0;
        phase = Phase.WAITING_FOR_CHARGE;
    }

    public void onStartTick(MinecraftClient client) {
        if (phase == Phase.IDLE) return;

        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.interactionManager == null) {
            // Disconnected or world unloaded mid-sequence; nothing to restore.
            reset();
            return;
        }

        if (!targetStillValid(client, player)) {
            if (phase == Phase.ROTATED) restoreRotation(player);
            player.sendMessage(Text.translatable("bimbimbambam.msg.target_lost"), true);
            reset();
            return;
        }

        switch (phase) {
            case WAITING_FOR_CHARGE -> tickWaiting(client, player);
            case ROTATED -> tickRotated(client, player);
            default -> { }
        }
    }

    private void tickWaiting(MinecraftClient client, ClientPlayerEntity player) {
        if (player.getAttackCooldownProgress(0.0f) < CombatConstants.MIN_ATTACK_CHARGE) {
            if (++waitedTicks > CombatConstants.COOLDOWN_TIMEOUT_TICKS) {
                player.sendMessage(Text.translatable("bimbimbambam.msg.cooldown_timeout"), true);
                reset();
            }
            return;
        }

        Optional<Float> knockYaw = computeKnockYaw(client, player);
        if (knockYaw.isEmpty()) {
            reset();
            return;
        }

        savedYaw = player.getYaw();
        savedPitch = player.getPitch();
        player.setYaw(Rotations.nearestEquivalent(savedYaw, knockYaw.get()));
        phase = Phase.ROTATED;
    }

    private void tickRotated(MinecraftClient client, ClientPlayerEntity player) {
        client.interactionManager.attackEntity(player, target);
        player.swingHand(Hand.MAIN_HAND);
        restoreRotation(player);
        reset();
    }

    /** Yaw the attacker must face so the yaw-directed knockback pushes the target the right way. */
    private Optional<Float> computeKnockYaw(MinecraftClient client, ClientPlayerEntity player) {
        double tx = target.getX();
        double tz = target.getZ();

        double destX;
        double destZ;
        if (settings.mode == HitMode.WEB) {
            Optional<BlockPos> web = WebFinder.nearestCobweb(
                    client.world, tx, target.getY(), tz, settings.webSearchRadius);
            if (web.isEmpty()) {
                player.sendMessage(Text.translatable("bimbimbambam.msg.no_web"), true);
                return Optional.empty();
            }
            destX = web.get().getX() + 0.5;
            destZ = web.get().getZ() + 0.5;
        } else {
            destX = player.getX();
            destZ = player.getZ();
        }

        double dx = destX - tx;
        double dz = destZ - tz;
        if (dx * dx + dz * dz < 1.0e-4) {
            // Target is already standing in the web (or on top of us): no horizontal direction.
            player.sendMessage(Text.translatable("bimbimbambam.msg.no_web"), true);
            return Optional.empty();
        }
        return Optional.of(Rotations.yawToward(tx, tz, destX, destZ));
    }

    private boolean targetStillValid(MinecraftClient client, ClientPlayerEntity player) {
        if (target == null || target.isRemoved() || !target.isAlive()) return false;
        // Same instance still tracked by the current world (guards against dimension change / reconnect).
        if (client.world.getEntityById(target.getId()) != target) return false;

        double range = player.getEntityInteractionRange();
        Vec3d eye = player.getEyePos();
        return target.getBoundingBox().squaredMagnitude(eye) <= range * range;
    }

    private void restoreRotation(ClientPlayerEntity player) {
        player.setYaw(savedYaw);
        player.setPitch(savedPitch);
    }

    private void reset() {
        phase = Phase.IDLE;
        target = null;
        waitedTicks = 0;
    }
}
