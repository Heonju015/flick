package dev.bimbimbambam.client.module;

import java.util.List;

import dev.bimbimbambam.client.CrystalAuraSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * CrystalAura. Per tick, at most one break and one place, each on its own delay:
 * <ol>
 *   <li>Break: the closest end crystal within place range that sits near the target and at least
 *       {@code selfDistance} from you.</li>
 *   <li>Place: on obsidian/bedrock with air above and no entity in the 1×2×1 spawn box (the exact
 *       {@code EndCrystalItem.useOnBlock} rules), nearest to the target, within range of your eye.</li>
 * </ol>
 * {@code selfDistance} is a distance guard, not an explosion-damage calculation: at 3 blocks a
 * crystal still hits hard without armor. Interactions go through vanilla {@code interactBlock} and
 * {@code attackEntity}, so the server applies its normal reach checks (block interaction range + 1.0,
 * entity range + 3.0). No rotation is sent; anticheats that check look direction on use will flag it.
 * online: any detection = account ban, use an alt.
 */
public final class CrystalAuraModule extends SimpleModule<CrystalAuraSettings> {
    private int placeTimer;
    private int breakTimer;

    public CrystalAuraModule(ModSettings root, SettingsStore store) {
        super(root, store, "crystalaura", Category.COMBAT, s -> s.crystalaura, KeySlot.CRYSTALAURA_TOGGLE);
    }

    @Override
    protected List<Opt> options() {
        return List.of(
                new Opt.Toggle(key("place"), key("place.desc"), () -> settings().place, v -> settings().place = v),
                new Opt.Toggle(key("break"), key("break.desc"), () -> settings().breakCrystals, v -> settings().breakCrystals = v),
                new Opt.Slider(key("target_range"), key("target_range.desc"), 4, 12, 0.5, "%.1f",
                        () -> settings().targetRange, v -> settings().targetRange = v),
                new Opt.Slider(key("place_range"), key("place_range.desc"), 2, 6, 0.1, "%.1f",
                        () -> settings().placeRange, v -> settings().placeRange = v),
                new Opt.Slider(key("near_target"), key("near_target.desc"), 1, 6, 0.5, "%.1f",
                        () -> settings().maxTargetDistance, v -> settings().maxTargetDistance = v),
                new Opt.Slider(key("self"), key("self.desc"), 0, 6, 0.5, "%.1f",
                        () -> settings().selfDistance, v -> settings().selfDistance = v),
                new Opt.Slider(key("place_delay"), key("place_delay.desc"), 0, 20, 1, "%.0ft",
                        () -> settings().placeDelay, v -> settings().placeDelay = (int) v),
                new Opt.Slider(key("break_delay"), key("break_delay.desc"), 0, 20, 1, "%.0ft",
                        () -> settings().breakDelay, v -> settings().breakDelay = (int) v),
                new Opt.Toggle(key("switch"), key("switch.desc"), () -> settings().autoSwitch, v -> settings().autoSwitch = v));
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        if (placeTimer > 0) placeTimer--;
        if (breakTimer > 0) breakTimer--;
        CrystalAuraSettings s = settings();
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (!inGame || !s.enabled || player == null || world == null || client.interactionManager == null
                || player.isSpectator() || player.isUsingItem()) return;

        PlayerEntity target = nearestTarget(world, player, s.targetRange);
        if (target == null) return;

        if (s.breakCrystals && breakTimer == 0) {
            EndCrystalEntity crystal = crystalToBreak(world, player, target, s);
            if (crystal != null) {
                client.interactionManager.attackEntity(player, crystal);
                player.swingHand(Hand.MAIN_HAND);
                breakTimer = s.breakDelay;
            }
        }

        if (s.place && placeTimer == 0) {
            Hand hand = crystalHand(player, s.autoSwitch);
            if (hand == null) return;
            BlockPos base = bestPlacement(world, player, target, s);
            if (base == null) return;
            Vec3d hitVec = new Vec3d(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
            client.interactionManager.interactBlock(player, hand, new BlockHitResult(hitVec, Direction.UP, base, false));
            player.swingHand(hand);
            placeTimer = s.placeDelay;
        }
    }

    private static PlayerEntity nearestTarget(ClientWorld world, ClientPlayerEntity player, double range) {
        PlayerEntity best = null;
        double bestSq = range * range;
        for (PlayerEntity p : world.getPlayers()) {
            if (p == player || !p.isAlive() || p.isSpectator() || p.isCreative() || player.isTeammate(p)) continue;
            double d = p.squaredDistanceTo(player);
            if (d <= bestSq) {
                bestSq = d;
                best = p;
            }
        }
        return best;
    }

    private static EndCrystalEntity crystalToBreak(ClientWorld world, ClientPlayerEntity player, PlayerEntity target,
                                                   CrystalAuraSettings s) {
        Vec3d eye = player.getEyePos();
        Box search = player.getBoundingBox().expand(s.placeRange + 2);
        EndCrystalEntity best = null;
        double bestSq = Double.MAX_VALUE;
        for (EndCrystalEntity c : world.getEntitiesByClass(EndCrystalEntity.class, search, EndCrystalEntity::isAlive)) {
            double eyeSq = c.getBoundingBox().squaredMagnitude(eye);
            if (eyeSq > s.placeRange * s.placeRange) continue;
            if (c.squaredDistanceTo(player) < s.selfDistance * s.selfDistance) continue;
            if (c.squaredDistanceTo(target) > sq(s.maxTargetDistance + 1)) continue;
            if (eyeSq < bestSq) {
                bestSq = eyeSq;
                best = c;
            }
        }
        return best;
    }

    private static BlockPos bestPlacement(ClientWorld world, ClientPlayerEntity player, PlayerEntity target,
                                          CrystalAuraSettings s) {
        Vec3d eye = player.getEyePos();
        Vec3d feet = target.getEntityPos();
        int r = (int) Math.ceil(s.maxTargetDistance) + 1;
        BlockPos center = target.getBlockPos();
        BlockPos best = null;
        double bestTarget = Double.MAX_VALUE, bestSelf = 0;
        for (BlockPos pos : BlockPos.iterate(center.add(-r, -2, -r), center.add(r, 1, r))) {
            Vec3d top = new Vec3d(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
            if (top.squaredDistanceTo(eye) > s.placeRange * s.placeRange) continue;
            double toTarget = top.squaredDistanceTo(feet);
            if (toTarget > s.maxTargetDistance * s.maxTargetDistance) continue;
            double toSelf = top.squaredDistanceTo(player.getEntityPos());
            if (toSelf < s.selfDistance * s.selfDistance) continue;
            if (!canPlace(world, pos)) continue;
            if (toTarget < bestTarget || (toTarget == bestTarget && toSelf > bestSelf)) {
                bestTarget = toTarget;
                bestSelf = toSelf;
                best = pos.toImmutable();
            }
        }
        return best;
    }

    /** Mirrors {@code EndCrystalItem.useOnBlock}. */
    static boolean canPlace(ClientWorld world, BlockPos base) {
        BlockState state = world.getBlockState(base);
        if (!state.isOf(Blocks.OBSIDIAN) && !state.isOf(Blocks.BEDROCK)) return false;
        BlockPos up = base.up();
        if (!world.isAir(up)) return false;
        Box spawn = new Box(up.getX(), up.getY(), up.getZ(), up.getX() + 1, up.getY() + 2, up.getZ() + 1);
        return world.getOtherEntities(null, spawn).isEmpty();
    }

    /** Hand holding crystals; with autoSwitch, selects a hotbar crystal (synced by interactBlock). */
    private static Hand crystalHand(ClientPlayerEntity player, boolean autoSwitch) {
        if (player.getMainHandStack().isOf(Items.END_CRYSTAL)) return Hand.MAIN_HAND;
        if (player.getOffHandStack().isOf(Items.END_CRYSTAL)) return Hand.OFF_HAND;
        if (!autoSwitch) return null;
        PlayerInventory inv = player.getInventory();
        for (int slot = 0; slot < PlayerInventory.HOTBAR_SIZE; slot++) {
            if (inv.getStack(slot).isOf(Items.END_CRYSTAL)) {
                inv.setSelectedSlot(slot);
                return Hand.MAIN_HAND;
            }
        }
        return null;
    }

    private static double sq(double v) {
        return v * v;
    }
}
