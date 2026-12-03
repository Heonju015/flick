package dev.bimbimbambam.client.module;

import java.util.List;

import dev.bimbimbambam.client.CrystalAuraSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.mixin.ClientPlayerInteractionManagerAccessor;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * CrystalAura. COMBO mode (default) runs one scripted sequence per activation, see {@link Combo}.
 * AUTO mode, per tick, does at most one break and one place, each on its own delay:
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
                new Opt.Choice<>(key("mode"), key("mode.desc"), CrystalAuraSettings.Mode.values(),
                        () -> settings().mode, v -> settings().mode = v),
                new Opt.Choice<>(key("weapon"), key("weapon.desc"), CrystalAuraSettings.Weapon.values(),
                        () -> settings().weapon, v -> settings().weapon = v),
                new Opt.Slider(key("forward"), key("forward.desc"), 2, 3, 1, "%.0f",
                        () -> settings().forward, v -> settings().forward = (int) v),
                new Opt.Choice<>(key("side"), key("side.desc"), CrystalAuraSettings.Side.values(),
                        () -> settings().side, v -> settings().side = v),
                new Opt.Slider(key("crystals"), key("crystals.desc"), 1, 5, 1, "%.0f",
                        () -> settings().crystals, v -> settings().crystals = (int) v),
                new Opt.Slider(key("step_delay"), key("step_delay.desc"), 0, 10, 1, "%.0ft",
                        () -> settings().stepDelay, v -> settings().stepDelay = (int) v),
                new Opt.Toggle(key("disable_after"), key("disable_after.desc"),
                        () -> settings().disableAfter, v -> settings().disableAfter = v),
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
    public void setEnabled(boolean enabled) {
        if (enabled && !isEnabled()) combo.reset();
        super.setEnabled(enabled);
    }

    @Override
    protected void onDisable(MinecraftClient client) {
        combo.reset();
    }

    @Override
    public void cancel(MinecraftClient client) {
        combo.reset();
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        if (settings().mode == CrystalAuraSettings.Mode.COMBO) {
            if (inGame && settings().enabled && client.player != null && client.world != null
                    && client.interactionManager != null) combo.tick(client);
            return;
        }
        autoTick(client, inGame);
    }

    private void autoTick(MinecraftClient client, boolean inGame) {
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

    private final Combo combo = new Combo();

    /**
     * COMBO mode: one step per tick (plus {@code stepDelay}), each step waiting for the server's
     * result before the next: knockback hit → obsidian 2-3 ahead and 1 to the side (feet level,
     * on solid ground, facing direction snapped to the grid) → place a crystal on it, break it,
     * repeat {@code crystals} times. Any step that can't happen in {@link #WAIT_TIMEOUT} ticks
     * aborts with a reason on the action bar. The originally held slot is restored at the end.
     * Crystals 2-3 blocks away hit you hard too; keep a totem in the offhand.
     */
    private final class Combo {
        /** Ticks to get a target into reach and the weapon charged. */
        private static final int HIT_TIMEOUT = 40;
        /** Ticks to see a placed block / crystal appear or a hit crystal vanish. */
        private static final int WAIT_TIMEOUT = 20;
        /** Vanilla entity reach, eye to hitbox. */
        private static final double HIT_REACH = 3.0;
        private static final float CHARGED = 0.9f;

        private enum Step { HIT, OBSIDIAN, WAIT_OBSIDIAN, PLACE_CRYSTAL, WAIT_CRYSTAL, WAIT_GONE }

        private Step step = Step.HIT;
        private int wait, timer, broken, retries, returnSlot = -1;
        private BlockPos base;
        private PlayerEntity target;
        private EndCrystalEntity crystal;

        void reset() {
            step = Step.HIT;
            wait = timer = broken = retries = 0;
            returnSlot = -1;
            base = null;
            target = null;
            crystal = null;
        }

        void tick(MinecraftClient client) {
            ClientPlayerEntity player = client.player;
            ClientWorld world = client.world;
            PlayerInventory inv = player.getInventory();
            CrystalAuraSettings s = settings();
            if (returnSlot < 0) returnSlot = inv.getSelectedSlot();
            if (wait > 0) {
                wait--;
                return;
            }
            timer++;
            switch (step) {
                case HIT -> {
                    PlayerEntity t = targetInReach(world, player);
                    if (t == null) {
                        if (timer > HIT_TIMEOUT) abort(client, "no_target");
                        return;
                    }
                    int slot = weaponSlot(inv, s.weapon);
                    if (slot >= 0 && slot != inv.getSelectedSlot()) inv.setSelectedSlot(slot); // resets the charge
                    if (player.getAttackCooldownProgress(0.5f) < CHARGED) {
                        if (timer > HIT_TIMEOUT) abort(client, "no_target");
                        return;
                    }
                    target = t;
                    client.interactionManager.attackEntity(player, t); // syncs the slot first
                    player.swingHand(Hand.MAIN_HAND);
                    next(Step.OBSIDIAN);
                }
                case OBSIDIAN -> {
                    base = pickBase(world, player, s);
                    if (base == null) {
                        abort(client, "no_spot");
                        return;
                    }
                    if (world.getBlockState(base).isOf(Blocks.OBSIDIAN)) {
                        next(Step.PLACE_CRYSTAL);
                        return;
                    }
                    int slot = hotbarSlot(inv, Items.OBSIDIAN);
                    if (slot < 0) {
                        abort(client, "no_obsidian");
                        return;
                    }
                    inv.setSelectedSlot(slot);
                    BlockPos below = base.down();
                    Vec3d top = new Vec3d(below.getX() + 0.5, below.getY() + 1.0, below.getZ() + 0.5);
                    client.interactionManager.interactBlock(player, Hand.MAIN_HAND,
                            new BlockHitResult(top, Direction.UP, below, false));
                    player.swingHand(Hand.MAIN_HAND);
                    next(Step.WAIT_OBSIDIAN);
                }
                case WAIT_OBSIDIAN -> {
                    if (world.getBlockState(base).isOf(Blocks.OBSIDIAN)) next(Step.PLACE_CRYSTAL);
                    else if (timer > WAIT_TIMEOUT) abort(client, "place_failed");
                }
                case PLACE_CRYSTAL -> {
                    crystal = crystalOn(world, base);
                    if (crystal != null) {
                        breakCrystal(client, player);
                        return;
                    }
                    if (!canPlace(world, base)) {
                        if (timer > WAIT_TIMEOUT) abort(client, "blocked");
                        return;
                    }
                    Hand hand = crystalHand(player, true);
                    if (hand == null) {
                        abort(client, "no_crystals");
                        return;
                    }
                    Vec3d top = new Vec3d(base.getX() + 0.5, base.getY() + 1.0, base.getZ() + 0.5);
                    client.interactionManager.interactBlock(player, hand, new BlockHitResult(top, Direction.UP, base, false));
                    player.swingHand(hand);
                    next(Step.WAIT_CRYSTAL);
                }
                case WAIT_CRYSTAL -> {
                    crystal = crystalOn(world, base);
                    if (crystal != null) breakCrystal(client, player);
                    else if (timer > WAIT_TIMEOUT) abort(client, "crystal_failed");
                }
                case WAIT_GONE -> {
                    if (crystal.isRemoved() || !crystal.isAlive()) {
                        broken++;
                        retries = 0;
                        if (broken >= s.crystals) finish(client, "done");
                        else next(Step.PLACE_CRYSTAL);
                    } else if (timer > WAIT_TIMEOUT) {
                        if (++retries > 2) abort(client, "break_failed");
                        else breakCrystal(client, player); // hit didn't register: hit again
                    }
                }
            }
        }

        private void breakCrystal(MinecraftClient client, ClientPlayerEntity player) {
            client.interactionManager.attackEntity(player, crystal);
            player.swingHand(Hand.MAIN_HAND);
            next(Step.WAIT_GONE);
        }

        private void next(Step s) {
            step = s;
            timer = 0;
            wait = settings().stepDelay;
        }

        private void abort(MinecraftClient client, String reason) {
            finish(client, reason);
            if (isEnabled()) CrystalAuraModule.this.setEnabled(false);
        }

        private void finish(MinecraftClient client, String reason) {
            ClientPlayerEntity player = client.player;
            if (player != null && returnSlot >= 0 && client.interactionManager != null) {
                player.getInventory().setSelectedSlot(returnSlot);
                ((ClientPlayerInteractionManagerAccessor) client.interactionManager).bimbimbambam$syncSelectedSlot();
                player.sendMessage(Text.translatable("bimbimbambam.msg.crystalaura." + reason), true);
            }
            boolean disable = settings().disableAfter;
            reset();
            if (disable && isEnabled()) CrystalAuraModule.this.setEnabled(false);
        }

        /**
         * Feet-level spot {@code forward} blocks ahead (other of 2/3 as fallback) and 1 to the side:
         * already obsidian, or replaceable on a solid top face with nothing standing in it. Both
         * need air above for the crystal. AUTO side tries the side nearer the hit target first.
         */
        private BlockPos pickBase(ClientWorld world, ClientPlayerEntity player, CrystalAuraSettings s) {
            Direction facing = player.getHorizontalFacing();
            BlockPos feet = player.getBlockPos();
            Direction right = facing.rotateYClockwise(), left = facing.rotateYCounterclockwise();
            Direction[] sides = switch (s.side) {
                case RIGHT -> new Direction[] {right};
                case LEFT -> new Direction[] {left};
                case AUTO -> {
                    if (target == null) yield new Direction[] {right, left};
                    Vec3d t = target.getEntityPos();
                    double r = Vec3d.ofCenter(feet.offset(facing, s.forward).offset(right)).squaredDistanceTo(t);
                    double l = Vec3d.ofCenter(feet.offset(facing, s.forward).offset(left)).squaredDistanceTo(t);
                    yield r <= l ? new Direction[] {right, left} : new Direction[] {left, right};
                }
            };
            Vec3d eye = player.getEyePos();
            for (int ahead : new int[] {s.forward, 5 - s.forward}) {
                for (Direction side : sides) {
                    BlockPos pos = feet.offset(facing, ahead).offset(side);
                    if (Vec3d.ofCenter(pos).squaredDistanceTo(eye) > s.placeRange * s.placeRange) continue;
                    if (validBase(world, pos)) return pos.toImmutable();
                }
            }
            return null;
        }

        private boolean validBase(ClientWorld world, BlockPos pos) {
            if (!world.isAir(pos.up())) return false;
            BlockState state = world.getBlockState(pos);
            if (state.isOf(Blocks.OBSIDIAN)) return true;
            BlockPos below = pos.down();
            return state.isReplaceable()
                    && world.getBlockState(below).isSideSolidFullSquare(world, below, Direction.UP)
                    && world.getOtherEntities(null, new Box(pos)).isEmpty();
        }

        private PlayerEntity targetInReach(ClientWorld world, ClientPlayerEntity player) {
            Vec3d eye = player.getEyePos();
            PlayerEntity best = null;
            double bestSq = HIT_REACH * HIT_REACH;
            for (PlayerEntity p : world.getPlayers()) {
                if (p == player || !p.isAlive() || p.isSpectator() || p.isCreative() || player.isTeammate(p)) continue;
                double d = p.getBoundingBox().squaredMagnitude(eye);
                if (d <= bestSq) {
                    bestSq = d;
                    best = p;
                }
            }
            return best;
        }
    }

    private static EndCrystalEntity crystalOn(ClientWorld world, BlockPos base) {
        Box above = new Box(base.up());
        List<EndCrystalEntity> found = world.getEntitiesByClass(EndCrystalEntity.class, above, Entity::isAlive);
        return found.isEmpty() ? null : found.get(0);
    }

    /** Hotbar slot for the knockback hit; -1 keeps the current item. Falls back to the current item. */
    private static int weaponSlot(PlayerInventory inv, CrystalAuraSettings.Weapon weapon) {
        return switch (weapon) {
            case SWORD -> {
                if (inv.getSelectedStack().isIn(ItemTags.SWORDS)) yield -1;
                for (int i = 0; i < PlayerInventory.HOTBAR_SIZE; i++) if (inv.getStack(i).isIn(ItemTags.SWORDS)) yield i;
                yield -1;
            }
            case TOTEM -> {
                if (inv.getSelectedStack().isOf(Items.TOTEM_OF_UNDYING)) yield -1;
                yield hotbarSlot(inv, Items.TOTEM_OF_UNDYING);
            }
            case CURRENT -> -1;
        };
    }

    private static int hotbarSlot(PlayerInventory inv, Item item) {
        for (int i = 0; i < PlayerInventory.HOTBAR_SIZE; i++) if (inv.getStack(i).isOf(item)) return i;
        return -1;
    }

    private static double sq(double v) {
        return v * v;
    }
}
