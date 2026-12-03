package dev.bimbimbambam.client.module;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import dev.bimbimbambam.client.HitSoundSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.Opt;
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
 * Hit Sound. Plays one of the mod's own bright little sounds (assets/bimbimbambam/sounds/hit) when
 * you hit a player: when the server confirms the damage (default) or the moment you click. With
 * "combo", hits within 1.5 s of each other climb a major scale. With "mute vanilla", the attack
 * sounds the server sends back for your own hit (strong / weak / crit / knockback / sweep / no damage,
 * near you or the target, within 0.7 s) are dropped. Client-side only; others hear nothing different.
 */
public final class HitSoundModule extends SimpleModule<HitSoundSettings> {
    private static final int[] SCALE = {0, 2, 4, 5, 7, 9, 11, 12};
    private static final long COMBO_MS = 1500, PENDING_MS = 1000, MUTE_MS = 700;
    private static final Set<Identifier> VANILLA_ATTACK = Set.of(
            SoundEvents.ENTITY_PLAYER_ATTACK_STRONG.id(), SoundEvents.ENTITY_PLAYER_ATTACK_WEAK.id(),
            SoundEvents.ENTITY_PLAYER_ATTACK_CRIT.id(), SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK.id(),
            SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP.id(), SoundEvents.ENTITY_PLAYER_ATTACK_NODAMAGE.id());

    private static HitSoundModule instance;

    private int pendingId = -1;
    private long attackAt, lastPlayAt;
    private Vec3d attackPos;
    private int combo;

    public HitSoundModule(ModSettings root, SettingsStore store) {
        super(root, store, "hitsound", Category.MISC, s -> s.hitsound, KeySlot.HITSOUND_TOGGLE);
        instance = this;
    }

    @Override
    protected List<Opt> options() {
        return List.of(
                new Opt.Choice<>(key("sound"), key("sound.desc"), HitSoundSettings.Sound.values(),
                        () -> settings().sound, v -> {
                            settings().sound = v;
                            preview(v);
                        }),
                new Opt.Slider(key("volume"), key("volume.desc"), 0, 100, 5, "%.0f%%",
                        () -> settings().volume, v -> settings().volume = (int) v),
                new Opt.Choice<>(key("timing"), key("timing.desc"), HitSoundSettings.Timing.values(),
                        () -> settings().timing, v -> settings().timing = v),
                new Opt.Toggle(key("combo"), key("combo.desc"), () -> settings().combo, v -> settings().combo = v),
                new Opt.Toggle(key("mute"), key("mute.desc"), () -> settings().muteVanilla, v -> settings().muteVanilla = v),
                new Opt.Toggle(key("players"), key("players.desc"), () -> settings().playersOnly, v -> settings().playersOnly = v));
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    /** From attackEntity HEAD. */
    public static void onAttack(Entity target) {
        HitSoundModule m = instance;
        if (m == null || !m.settings().enabled || !(target instanceof LivingEntity)) return;
        if (m.settings().playersOnly && !(target instanceof PlayerEntity)) return;
        m.attackAt = System.currentTimeMillis();
        m.attackPos = target.getEntityPos();
        m.pendingId = target.getId();
        if (m.settings().timing == HitSoundSettings.Timing.INSTANT) {
            m.pendingId = -1;
            m.playHit();
        }
    }

    /** From the damage packet handler (main thread). */
    public static void onDamage(EntityDamageS2CPacket packet) {
        HitSoundModule m = instance;
        MinecraftClient client = MinecraftClient.getInstance();
        if (m == null || !m.settings().enabled || client.player == null || m.pendingId < 0) return;
        if (packet.entityId() != m.pendingId || System.currentTimeMillis() - m.attackAt > PENDING_MS) return;
        int me = client.player.getId();
        if (packet.sourceCauseId() != me && packet.sourceDirectId() != me) return;
        m.pendingId = -1;
        m.playHit();
    }

    /** From SoundManager.play HEAD: true = drop this sound. */
    public static boolean shouldMute(SoundInstance sound) {
        HitSoundModule m = instance;
        if (m == null || !m.settings().enabled || !m.settings().muteVanilla || m.attackPos == null) return false;
        if (System.currentTimeMillis() - m.attackAt > MUTE_MS || !VANILLA_ATTACK.contains(sound.getId())) return false;
        MinecraftClient client = MinecraftClient.getInstance();
        Vec3d at = new Vec3d(sound.getX(), sound.getY(), sound.getZ());
        return at.squaredDistanceTo(m.attackPos) < 16
                || (client.player != null && at.squaredDistanceTo(client.player.getEntityPos()) < 16);
    }

    private void playHit() {
        long now = System.currentTimeMillis();
        combo = settings().combo && now - lastPlayAt < COMBO_MS ? combo + 1 : 0;
        lastPlayAt = now;
        float pitch = (float) Math.pow(2, SCALE[Math.min(combo, SCALE.length - 1)] / 12.0);
        HitSoundSettings.Sound s = settings().sound;
        if (s == HitSoundSettings.Sound.RANDOM) {
            HitSoundSettings.Sound[] all = HitSoundSettings.Sound.values();
            s = all[ThreadLocalRandom.current().nextInt(all.length - 1)];
        }
        play(s, pitch);
    }

    private void preview(HitSoundSettings.Sound s) {
        play(s == HitSoundSettings.Sound.RANDOM ? HitSoundSettings.Sound.STAR : s, 1f);
    }

    private void play(HitSoundSettings.Sound s, float pitch) {
        float vol = settings().volume / 100f;
        if (vol <= 0f) return;
        SoundEvent event = SoundEvent.of(Identifier.of("bimbimbambam", "hit." + s.name().toLowerCase(Locale.ROOT)));
        MinecraftClient.getInstance().getSoundManager().play(PositionedSoundInstance.ui(event, pitch, vol));
    }
}
