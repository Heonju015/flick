package dev.bimbimbambam.client.module.combat;

import dev.bimbimbambam.client.module.Category;
import java.util.List;

import dev.bimbimbambam.client.HitSelectSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.Rotations;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;

/**
 * Hit Select. Runs at the head of {@code MinecraftClient.doAttack} (your own left-clicks only, not
 * Aura) and drops a click on a living target when it would be wasted:
 * <ul>
 *   <li>cooldown below {@link HitSelectSettings#minCooldown};</li>
 *   <li>PAUSE / FIRST_HIT: target still in its hurt animation ({@code hurtTime > 0});</li>
 *   <li>FIRST_HIT: you haven't been hit in the last {@link #TRADE_WINDOW_MS} ms and the target is
 *       facing you, so you take the first hit and trade on your knockback.</li>
 * </ul>
 * A dropped click doesn't swing or reset the cooldown, so sprint and charge are kept.
 * {@code hurtTime} is the client copy set by the damage animation packet; the server's actual
 * invulnerability timer isn't sent to clients, so PAUSE approximates it.
 */
public final class HitSelectModule extends SimpleModule<HitSelectSettings> {
    private static final long TRADE_WINDOW_MS = 600;
    /** Target counts as facing away when its look is more than this many degrees off you. */
    private static final float FACING_AWAY_DEG = 90f;

    private static HitSelectModule instance;

    private long lastHurtMs;

    public HitSelectModule(ModSettings root, SettingsStore store) {
        super(root, store, "hitselect", Category.COMBAT, s -> s.hitselect, KeySlot.HITSELECT_TOGGLE);
        instance = this;
    }

    @Override
    protected List<Opt> rows() {
        return List.of(
                new Opt.Choice<>(key("mode"), key("mode.desc"), HitSelectSettings.Mode.values(),
                        () -> settings().mode, v -> settings().mode = v),
                new Opt.Slider(key("cooldown"), key("cooldown.desc"), 0.0, 1.0, 0.05, "%.2f",
                        () -> settings().minCooldown, v -> settings().minCooldown = v));
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        if (client.player != null && client.player.hurtTime > 0) lastHurtMs = System.currentTimeMillis();
    }

    /** @return true to drop this left-click. Called from the doAttack mixin. */
    public static boolean shouldBlock(MinecraftClient client) {
        HitSelectModule m = instance;
        if (m == null || !m.settings().enabled) return false;
        ClientPlayerEntity player = client.player;
        if (player == null || !(client.crosshairTarget instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity target)) return false;

        HitSelectSettings s = m.settings();
        if (s.minCooldown > 0 && player.getAttackCooldownProgress(0.5f) < s.minCooldown) return true;
        if (target.hurtTime > 0) return true;
        if (s.mode == HitSelectSettings.Mode.FIRST_HIT) {
            boolean recentlyHit = System.currentTimeMillis() - m.lastHurtMs < TRADE_WINDOW_MS;
            return !recentlyHit && !facingAway(target, player.getEyePos());
        }
        return false;
    }

    private static boolean facingAway(LivingEntity target, Vec3d viewer) {
        Vec3d pos = target.getEyePos();
        double dx = viewer.x - pos.x, dz = viewer.z - pos.z;
        if (dx * dx + dz * dz < 1e-6) return false;
        float toViewer = Rotations.yawToward(pos.x, pos.z, viewer.x, viewer.z);
        return Math.abs(Rotations.wrapDegrees(target.getHeadYaw() - toViewer)) > FACING_AWAY_DEG;
    }
}
