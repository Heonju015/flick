package dev.bimbimbambam.client.feature;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.feature.FeatureSettings.HitSoundConfig;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/**
 * Hit Sound: plays one of the mod's own sounds when you hit something, when the server confirms the
 * damage (default) or the moment you click. Combo: hits within 1.5 s climb a major scale. While on,
 * vanilla's sounds for your own hit (swoosh / crit / the target's hurt sound, near you or the target,
 * within 1 s) are dropped so only the chosen sound plays. Client-side only.
 */
public final class HitSound {
    private HitSound() {}

    private static final int[] SCALE = {0, 2, 4, 5, 7, 9, 11, 12};
    private static final long COMBO_MS = 1500, PENDING_MS = 1000, MUTE_MS = 1000;
    private static final Set<Identifier> VANILLA_ATTACK = Set.of(
            SoundEvents.ENTITY_PLAYER_ATTACK_STRONG.id(), SoundEvents.ENTITY_PLAYER_ATTACK_WEAK.id(),
            SoundEvents.ENTITY_PLAYER_ATTACK_CRIT.id(), SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK.id(),
            SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP.id(), SoundEvents.ENTITY_PLAYER_ATTACK_NODAMAGE.id(),
            SoundEvents.ENTITY_PLAYER_HURT.id());

    private static int pendingId = -1;
    private static long attackAt, lastPlayAt;
    private static Vec3d attackPos;
    private static Entity attackTarget;
    private static int combo;

    private static HitSoundConfig config() {
        ModSettings s = BimbimbambamClient.settings();
        return s == null ? null : s.features.hitSound;
    }

    /** From the attack callback. */
    public static void onAttack(Entity target) {
        HitSoundConfig c = config();
        if (c == null || !c.enabled || !(target instanceof LivingEntity)) return;
        if (c.playersOnly && !(target instanceof PlayerEntity)) return;
        attackAt = System.currentTimeMillis();
        attackPos = target.getEntityPos();
        attackTarget = target;
        pendingId = target.getId();
        if (c.timing == HitSoundConfig.Timing.INSTANT) {
            pendingId = -1;
            playHit(c);
        }
    }

    /** From the damage packet handler (main thread). */
    public static void onDamage(EntityDamageS2CPacket packet) {
        HitSoundConfig c = config();
        MinecraftClient client = MinecraftClient.getInstance();
        if (c == null || !c.enabled || client.player == null || pendingId < 0) return;
        if (packet.entityId() != pendingId || System.currentTimeMillis() - attackAt > PENDING_MS) return;
        int me = client.player.getId();
        if (packet.sourceCauseId() != me && packet.sourceDirectId() != me) return;
        pendingId = -1;
        playHit(c);
    }

    /** From SoundManager.play: true drops the sound. */
    public static boolean shouldMute(SoundInstance sound) {
        HitSoundConfig c = config();
        if (c == null || !c.enabled || attackPos == null) return false;
        if (System.currentTimeMillis() - attackAt > MUTE_MS) return false;
        Identifier id = sound.getId();
        boolean hurt = id.getPath().endsWith(".hurt") || id.getPath().contains(".hurt_");
        if (!VANILLA_ATTACK.contains(id) && !hurt) return false;
        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d at = new Vec3d(sound.getX(), sound.getY(), sound.getZ());
        Vec3d targetNow = attackTarget != null && !attackTarget.isRemoved() ? attackTarget.getEntityPos() : attackPos;
        if (hurt) return at.squaredDistanceTo(targetNow) < 9 || at.squaredDistanceTo(attackPos) < 9;
        return at.squaredDistanceTo(targetNow) < 16 || at.squaredDistanceTo(attackPos) < 16
                || (client.player != null && at.squaredDistanceTo(client.player.getEntityPos()) < 16);
    }

    private static void playHit(HitSoundConfig c) {
        long now = System.currentTimeMillis();
        combo = c.combo && now - lastPlayAt < COMBO_MS ? combo + 1 : 0;
        lastPlayAt = now;
        float pitch = (float) Math.pow(2, SCALE[Math.min(combo, SCALE.length - 1)] / 12.0);
        HitSoundConfig.Sound s = c.sound;
        if (s == HitSoundConfig.Sound.RANDOM) {
            HitSoundConfig.Sound[] all = HitSoundConfig.Sound.values();
            s = all[ThreadLocalRandom.current().nextInt(all.length - 1)];
        }
        play(c, s, pitch);
    }

    /** Plays the chosen sound once (settings preview). */
    public static void preview() {
        HitSoundConfig c = config();
        if (c != null) play(c, c.sound == HitSoundConfig.Sound.RANDOM ? HitSoundConfig.Sound.STAR : c.sound, 1f);
    }

    private static void play(HitSoundConfig c, HitSoundConfig.Sound s, float pitch) {
        float vol = c.volume / 100f;
        if (vol <= 0f) return;
        SoundEvent event = SoundEvent.of(Identifier.of("bimbimbambam", "hit." + s.name().toLowerCase(Locale.ROOT)));
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(event, pitch, vol));
    }
}
