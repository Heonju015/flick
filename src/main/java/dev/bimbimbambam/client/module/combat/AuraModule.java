package dev.bimbimbambam.client.module.combat;

import dev.bimbimbambam.client.module.Category;
import java.util.List;

import dev.bimbimbambam.client.AuraSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.Rotations;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.SmoothAim;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Aura. Each tick picks the best living target inside range and the FOV cone; once the attack
 * cooldown is charged it attacks through vanilla's {@code attackEntity} (so Criticals and BackTrack
 * still see the hit) and swings. Rotation runs per frame so SMOOTH turns at the same speed at any
 * FPS; with rotation on, the hit waits until the view is within {@link #HIT_ANGLE} of the target.
 *
 * <p>Classification: client input automation. Vanilla accepts hits up to range + 3.0 blocks; an
 * anticheat checks reach, rotation and hit timing. online: any detection = account ban, use an alt.
 */
public final class AuraModule extends SimpleModule<AuraSettings> {
    /** With rotation on, attack only once the view is this close (degrees) to the aim point. */
    private static final float HIT_ANGLE = 15f;

    private LivingEntity target;
    private long lastFrameNs;

    public AuraModule(ModSettings root, SettingsStore store) {
        super(root, store, "aura", Category.COMBAT, s -> s.aura, KeySlot.AURA_TOGGLE);
    }

    @Override
    protected List<Opt> rows() {
        return List.of(
                new Opt.Slider(key("range"), key("range.desc"), AuraSettings.MIN_RANGE, AuraSettings.MAX_RANGE,
                        AuraSettings.RANGE_STEP, "%.1f", () -> settings().range, v -> settings().range = v),
                new Opt.Slider(key("fov"), key("fov.desc"), 30, 360, 10, "%.0f°", () -> settings().fov, v -> settings().fov = v),
                new Opt.Slider(key("cooldown"), key("cooldown.desc"), 0.5, 1.0, 0.05, "%.2f",
                        () -> settings().cooldown, v -> settings().cooldown = v),
                new Opt.Choice<>(key("rotate"), key("rotate.desc"), AuraSettings.Rotate.values(),
                        () -> settings().rotate, v -> settings().rotate = v),
                new Opt.Slider(key("speed"), key("speed.desc"), 90, 1800, 30, "%.0f°/s",
                        () -> settings().rotateSpeed, v -> settings().rotateSpeed = v),
                new Opt.Choice<>(key("priority"), key("priority.desc"), AuraSettings.Priority.values(),
                        () -> settings().priority, v -> settings().priority = v),
                new Opt.Toggle(key("players"), key("players.desc"), () -> settings().players, v -> settings().players = v),
                new Opt.Toggle(key("mobs"), key("mobs.desc"), () -> settings().mobs, v -> settings().mobs = v),
                new Opt.Toggle(key("teams"), key("teams.desc"), () -> settings().skipTeammates, v -> settings().skipTeammates = v),
                new Opt.Toggle(key("weapon"), key("weapon.desc"), () -> settings().weaponOnly, v -> settings().weaponOnly = v));
    }

    @Override
    protected void onDisable(MinecraftClient client) {
        target = null;
    }

    @Override
    public void cancel(MinecraftClient client) {
        target = null;
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        AuraSettings s = settings();
        ClientPlayerEntity player = client.player;
        if (!inGame || !s.enabled || player == null || client.world == null || client.interactionManager == null
                || player.isSpectator() || (s.weaponOnly && !isWeapon(player.getMainHandStack()))) {
            target = null;
            return;
        }

        target = pickTarget(client, player, s);
        if (target == null) return;
        if (player.getAttackCooldownProgress(0.5f) < s.cooldown) return;
        if (player.isUsingItem()) return; // vanilla can't attack mid-use either

        Vec3d aim = aimPoint(player.getEyePos(), target.getBoundingBox());
        if (s.rotate != AuraSettings.Rotate.NONE && angleTo(player, aim) > HIT_ANGLE) return;

        client.interactionManager.attackEntity(player, target);
        player.swingHand(Hand.MAIN_HAND);
    }

    /** Per-frame rotation toward the current target. Called from the world render event. */
    public void onFrame(MinecraftClient client) {
        long now = System.nanoTime();
        float dt = lastFrameNs == 0 ? 0f : (now - lastFrameNs) / 1.0e9f;
        lastFrameNs = now;

        AuraSettings s = settings();
        ClientPlayerEntity player = client.player;
        LivingEntity t = target;
        if (!s.enabled || s.rotate == AuraSettings.Rotate.NONE || player == null || t == null
                || !t.isAlive() || client.currentScreen != null) return;

        Vec3d aim = aimPoint(player.getEyePos(), t.getBoundingBox());
        float[] want = angles(player.getEyePos(), aim);
        if (s.rotate == AuraSettings.Rotate.SNAP) {
            player.setYaw(Rotations.nearestEquivalent(player.getYaw(), want[0]));
            player.setPitch(want[1]);
            return;
        }
        float[] d = SmoothAim.step(player.getYaw(), player.getPitch(), want[0], want[1], (float) s.rotateSpeed, dt);
        player.setYaw(player.getYaw() + d[0]);
        player.setPitch(MathHelper.clamp(player.getPitch() + d[1], -90f, 90f));
    }

    private static LivingEntity pickTarget(MinecraftClient client, ClientPlayerEntity player, AuraSettings s) {
        Vec3d eye = player.getEyePos();
        double rangeSq = s.range * s.range;
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (Entity e : client.world.getEntities()) {
            if (!(e instanceof LivingEntity living) || e == player || !living.isAlive() || e.isRemoved()) continue;
            if (e instanceof PlayerEntity p) {
                if (!s.players || p.isSpectator() || p.isCreative()) continue;
            } else if (!s.mobs || !(e instanceof Monster)) {
                continue;
            }
            if (s.skipTeammates && player.isTeammate(e)) continue;

            Box box = living.getBoundingBox();
            double distSq = box.squaredMagnitude(eye);
            if (distSq > rangeSq) continue;
            double angle = angleTo(player, aimPoint(eye, box));
            if (s.fov < 360 && angle > s.fov / 2) continue;

            double score = switch (s.priority) {
                case DISTANCE -> distSq;
                case ANGLE -> angle;
                case HEALTH -> living.getHealth() + living.getAbsorptionAmount();
            };
            if (score < bestScore) {
                bestScore = score;
                best = living;
            }
        }
        return best;
    }

    /** Box center horizontally, eye height clamped into the box vertically. */
    static Vec3d aimPoint(Vec3d eye, Box box) {
        double inset = Math.min(0.1, box.getLengthY() / 4);
        double y = MathHelper.clamp(eye.y, box.minY + inset, box.maxY - inset);
        return new Vec3d((box.minX + box.maxX) / 2, y, (box.minZ + box.maxZ) / 2);
    }

    /** {yaw, pitch} in Minecraft degrees from {@code from} looking at {@code to}. */
    static float[] angles(Vec3d from, Vec3d to) {
        double dx = to.x - from.x, dy = to.y - from.y, dz = to.z - from.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = horiz < 1e-6 ? 0f : Rotations.yawToward(from.x, from.z, to.x, to.z);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horiz));
        return new float[] {yaw, MathHelper.clamp(pitch, -90f, 90f)};
    }

    private static float angleTo(ClientPlayerEntity player, Vec3d point) {
        float[] a = angles(player.getEyePos(), point);
        float dYaw = Rotations.wrapDegrees(a[0] - player.getYaw());
        float dPitch = a[1] - player.getPitch();
        return (float) Math.sqrt(dYaw * dYaw + dPitch * dPitch);
    }

    private static boolean isWeapon(ItemStack stack) {
        return stack.isIn(ItemTags.SWORDS) || stack.isIn(ItemTags.AXES) || stack.isIn(ItemTags.SPEARS)
                || stack.isOf(Items.MACE) || stack.isOf(Items.TRIDENT);
    }
}
