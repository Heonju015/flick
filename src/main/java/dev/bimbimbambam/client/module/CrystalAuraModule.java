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
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * CrystalAura. Runs for as long as it is on.
 * <ul>
 *   <li>COMBO (default): {@link Combo}, repeated: knockback hit, obsidian, crystals ×N.</li>
 *   <li>AUTO: per tick at most one break and one place near the nearest player.</li>
 *   <li>Pearl on hit (both modes): when a player damages you, throw a hotbar pearl straight down.</li>
 * </ul>
 *
 * <p>Silent look: before each placement and each crystal hit, a rotation-only movement packet turns
 * you toward the exact point server-side; the camera never moves. When a tick passes without one,
 * your camera rotation is sent back, so the server only sees you looking away while it is working.
 *
 * <p>Reach is vanilla's: placements within {@code getBlockInteractionRange()} (4.5), hits within
 * {@code getEntityInteractionRange()} (3.0), eye to target. Crystals 2-3 blocks away hurt you too;
 * keep a totem in the offhand. online: any detection = account ban, use an alt.
 */
public final class CrystalAuraModule extends SimpleModule<CrystalAuraSettings> {
    private static CrystalAuraModule instance;

    private int placeTimer;
    private int breakTimer;
    private final Combo combo = new Combo();

    /** The server currently has a silent rotation from us, not the camera's. */
    private boolean lookedAway;
    private boolean lookedThisTick;
    private boolean pearlPending;
    private long lastPearlMs;

    public CrystalAuraModule(ModSettings root, SettingsStore store) {
        super(root, store, "crystalaura", Category.COMBAT, s -> s.crystalaura, KeySlot.CRYSTALAURA_TOGGLE);
        instance = this;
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
                new Opt.Toggle(key("pearl"), key("pearl.desc"), () -> settings().pearlOnHit, v -> settings().pearlOnHit = v),
                new Opt.Slider(key("pearl_cooldown"), key("pearl_cooldown.desc"), 250, 5000, 250, "%.0fms",
                        () -> settings().pearlCooldownMs, v -> settings().pearlCooldownMs = (int) v),
                new Opt.Toggle(key("place"), key("place.desc"), () -> settings().place, v -> settings().place = v),
                new Opt.Toggle(key("break"), key("break.desc"), () -> settings().breakCrystals, v -> settings().breakCrystals = v),
                new Opt.Slider(key("target_range"), key("target_range.desc"), 4, 12, 0.5, "%.1f",
                        () -> settings().targetRange, v -> settings().targetRange = v),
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
        if (enabled && !isEnabled()) combo.reset(MinecraftClient.getInstance(), false);
        super.setEnabled(enabled);
    }

    @Override
    protected void onDisable(MinecraftClient client) {
        combo.reset(client, true);
        pearlPending = false;
        lookBack(client.player);
    }

    @Override
    public void cancel(MinecraftClient client) {
        combo.reset(client, true);
        lookBack(client.player);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        lookedThisTick = false;
        ClientPlayerEntity player = client.player;
        boolean ready = inGame && settings().enabled && player != null && client.world != null
                && client.interactionManager != null && !player.isSpectator();
        if (ready) {
            if (pearlPending) throwPearl(client, player);
            if (settings().mode == CrystalAuraSettings.Mode.COMBO) combo.tick(client);
            else autoTick(client, player);
        }
        pearlPending = false;
        if (!lookedThisTick) lookBack(player);
    }

    // ---------------------------------------------------------------- silent look

    /** Rotation-only packet toward {@code point}; the camera is untouched. */
    private void lookAt(ClientPlayerEntity player, Vec3d point) {
        float[] a = AuraModule.angles(player.getEyePos(), point);
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(a[0], a[1], player.isOnGround(),
                player.horizontalCollision));
        lookedAway = true;
        lookedThisTick = true;
    }

    /** Hands the server back the camera rotation after a silent look. */
    private void lookBack(ClientPlayerEntity player) {
        if (!lookedAway || player == null) return;
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(player.getYaw(), player.getPitch(),
                player.isOnGround(), player.horizontalCollision));
        lookedAway = false;
    }

    private void placeOn(MinecraftClient client, ClientPlayerEntity player, Hand hand, BlockPos block) {
        Vec3d top = new Vec3d(block.getX() + 0.5, block.getY() + 1.0, block.getZ() + 0.5);
        lookAt(player, top);
        client.interactionManager.interactBlock(player, hand, new BlockHitResult(top, Direction.UP, block, false));
        player.swingHand(hand);
    }

    private void hitCrystal(MinecraftClient client, ClientPlayerEntity player, EndCrystalEntity crystal) {
        lookAt(player, crystal.getBoundingBox().getCenter());
        client.interactionManager.attackEntity(player, crystal);
        player.swingHand(Hand.MAIN_HAND);
    }

    // ---------------------------------------------------------------- pearl on hit

    /** Main thread, from the damage packet handler. */
    public static void onDamage(EntityDamageS2CPacket packet) {
        CrystalAuraModule m = instance;
        MinecraftClient client = MinecraftClient.getInstance();
        if (m == null || !m.settings().enabled || !m.settings().pearlOnHit) return;
        if (client.player == null || client.world == null || packet.entityId() != client.player.getId()) return;
        Entity attacker = packet.sourceCauseId() < 0 ? null : client.world.getEntityById(packet.sourceCauseId());
        if (attacker instanceof PlayerEntity && attacker != client.player) m.pearlPending = true;
    }

    /** Pearl straight down from a hotbar slot, then back to the held slot. Same throw path as Pearl Catch. */
    private void throwPearl(MinecraftClient client, ClientPlayerEntity player) {
        long now = System.currentTimeMillis();
        if (now - lastPearlMs < settings().pearlCooldownMs || player.isUsingItem()) return;
        PlayerInventory inv = player.getInventory();
        int slot = hotbarSlot(inv, Items.ENDER_PEARL);
        if (slot < 0 || player.getItemCooldownManager().isCoolingDown(inv.getStack(slot))) return;

        int returnSlot = inv.getSelectedSlot();
        float camPitch = player.getPitch();
        inv.setSelectedSlot(slot);
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(player.getYaw(), 90f,
                player.isOnGround(), player.horizontalCollision));
        lookedAway = true;
        lookedThisTick = true;
        player.setPitch(90f); // interactItem sends the use with the player's current rotation
        client.interactionManager.interactItem(player, Hand.MAIN_HAND);
        player.setPitch(camPitch);
        if (returnSlot != slot) {
            inv.setSelectedSlot(returnSlot);
            ((ClientPlayerInteractionManagerAccessor) client.interactionManager).bimbimbambam$syncSelectedSlot();
        }
        lastPearlMs = now;
    }

    // ---------------------------------------------------------------- AUTO mode

    private void autoTick(MinecraftClient client, ClientPlayerEntity player) {
        if (placeTimer > 0) placeTimer--;
        if (breakTimer > 0) breakTimer--;
        CrystalAuraSettings s = settings();
        ClientWorld world = client.world;
        if (player.isUsingItem()) return;

        PlayerEntity target = nearestTarget(world, player, s.targetRange);
        if (target == null) return;

        if (s.breakCrystals && breakTimer == 0) {
            EndCrystalEntity crystal = crystalToBreak(world, player, target, s);
            if (crystal != null) {
                hitCrystal(client, player, crystal);
                breakTimer = s.breakDelay;
            }
        }

        if (s.place && placeTimer == 0) {
            Hand hand = crystalHand(player, s.autoSwitch);
            if (hand == null) return;
            BlockPos base = bestPlacement(world, player, target, s);
            if (base == null) return;
            placeOn(client, player, hand, base);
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
        double reach = player.getEntityInteractionRange();
        Box search = player.getBoundingBox().expand(reach + 2);
        EndCrystalEntity best = null;
        double bestSq = Double.MAX_VALUE;
        for (EndCrystalEntity c : world.getEntitiesByClass(EndCrystalEntity.class, search, EndCrystalEntity::isAlive)) {
            double eyeSq = c.getBoundingBox().squaredMagnitude(eye);
            if (eyeSq > reach * reach) continue;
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
        double reach = player.getBlockInteractionRange();
        Vec3d feet = target.getEntityPos();
        int r = (int) Math.ceil(s.maxTargetDistance) + 1;
        BlockPos center = target.getBlockPos();
        BlockPos best = null;
        double bestTarget = Double.MAX_VALUE, bestSelf = 0;
        for (BlockPos pos : BlockPos.iterate(center.add(-r, -2, -r), center.add(r, 1, r))) {
            Vec3d top = new Vec3d(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
            if (top.squaredDistanceTo(eye) > reach * reach) continue;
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
        int slot = hotbarSlot(player.getInventory(), Items.END_CRYSTAL);
        if (slot < 0) return null;
        player.getInventory().setSelectedSlot(slot);
        return Hand.MAIN_HAND;
    }

    // ---------------------------------------------------------------- COMBO mode

    /**
     * One step per tick (plus {@code stepDelay}), each waiting for the server's result before the
     * next: knockback hit on the nearest player in reach → obsidian 2-3 ahead and 1 to the side
     * (feet level, on solid ground, facing direction snapped to the grid) → place a crystal on it and
     * break it, {@code crystals} times → start over. A step that can't complete within
     * {@link #WAIT_TIMEOUT} ticks shows the reason and pauses {@link #PAUSE_TICKS} before retrying.
     * After the last crystal breaks a sword is selected right away; the next combo starts as soon as a
     * player is in reach and the hit is charged.
     */
    private final class Combo {
        private static final int WAIT_TIMEOUT = 20;
        private static final int PAUSE_TICKS = 10;
        private static final float CHARGED = 0.9f;

        private enum Step { HIT, OBSIDIAN, WAIT_OBSIDIAN, PLACE_CRYSTAL, WAIT_CRYSTAL, WAIT_GONE }

        private Step step = Step.HIT;
        private int wait, timer, broken, retries, returnSlot = -1;
        private BlockPos base;
        private PlayerEntity target;
        private EndCrystalEntity crystal;

        /** @param restoreSlot select and sync the slot held before the combo started */
        void reset(MinecraftClient client, boolean restoreSlot) {
            if (restoreSlot) restoreSlot(client);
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
            if (wait > 0) {
                wait--;
                return;
            }
            timer++;
            switch (step) {
                case HIT -> {
                    PlayerEntity t = targetInReach(world, player);
                    if (t == null) {
                        restoreSlot(client); // idle: give the held item back until someone is in reach
                        return;
                    }
                    if (returnSlot < 0) returnSlot = inv.getSelectedSlot();
                    int slot = weaponSlot(inv, s.weapon);
                    if (slot >= 0 && slot != inv.getSelectedSlot()) inv.setSelectedSlot(slot); // resets the charge
                    if (player.getAttackCooldownProgress(0.5f) < CHARGED) return;
                    target = t;
                    client.interactionManager.attackEntity(player, t); // syncs the slot first; your own yaw sets the push
                    player.swingHand(Hand.MAIN_HAND);
                    next(Step.OBSIDIAN);
                }
                case OBSIDIAN -> {
                    base = pickBase(world, player, s);
                    if (base == null) {
                        fail(client, "no_spot");
                        return;
                    }
                    if (world.getBlockState(base).isOf(Blocks.OBSIDIAN)) {
                        next(Step.PLACE_CRYSTAL);
                        return;
                    }
                    int slot = hotbarSlot(inv, Items.OBSIDIAN);
                    if (slot < 0) {
                        fail(client, "no_obsidian");
                        return;
                    }
                    inv.setSelectedSlot(slot);
                    placeOn(client, player, Hand.MAIN_HAND, base.down());
                    next(Step.WAIT_OBSIDIAN);
                }
                case WAIT_OBSIDIAN -> {
                    if (world.getBlockState(base).isOf(Blocks.OBSIDIAN)) next(Step.PLACE_CRYSTAL);
                    else if (timer > WAIT_TIMEOUT) fail(client, "place_failed");
                }
                case PLACE_CRYSTAL -> {
                    crystal = crystalOn(world, base);
                    if (crystal != null) {
                        breakCrystal(client, player);
                        return;
                    }
                    if (!canPlace(world, base)) {
                        if (timer > WAIT_TIMEOUT) fail(client, "blocked");
                        return;
                    }
                    Hand hand = crystalHand(player, true);
                    if (hand == null) {
                        fail(client, "no_crystals");
                        return;
                    }
                    placeOn(client, player, hand, base);
                    next(Step.WAIT_CRYSTAL);
                }
                case WAIT_CRYSTAL -> {
                    crystal = crystalOn(world, base);
                    if (crystal != null) breakCrystal(client, player);
                    else if (timer > WAIT_TIMEOUT) fail(client, "crystal_failed");
                }
                case WAIT_GONE -> {
                    if (crystal.isRemoved() || !crystal.isAlive()) {
                        broken++;
                        retries = 0;
                        if (broken >= s.crystals) { // combo done: sword out now, next combo as soon as someone is in reach
                            holdSword(client);
                            reset(client, false);
                        }
                        else next(Step.PLACE_CRYSTAL);
                    } else if (timer > WAIT_TIMEOUT) {
                        if (++retries > 2) fail(client, "break_failed");
                        else breakCrystal(client, player); // hit didn't register: hit again
                    }
                }
            }
        }

        private void breakCrystal(MinecraftClient client, ClientPlayerEntity player) {
            double reach = player.getEntityInteractionRange();
            if (crystal.getBoundingBox().squaredMagnitude(player.getEyePos()) > reach * reach) {
                fail(client, "out_of_reach");
                return;
            }
            hitCrystal(client, player, crystal);
            next(Step.WAIT_GONE);
        }

        private void next(Step s) {
            step = s;
            timer = 0;
            wait = settings().stepDelay;
        }

        /** Show why, give the slot back, wait a moment, then start a fresh combo. */
        private void fail(MinecraftClient client, String reason) {
            if (client.player != null) {
                client.player.sendMessage(Text.translatable("bimbimbambam.msg.crystalaura." + reason), true);
            }
            reset(client, true);
            wait = PAUSE_TICKS;
        }

        /** Select and sync a hotbar sword (falls back to the pre-combo slot when there is none). */
        private void holdSword(MinecraftClient client) {
            ClientPlayerEntity player = client.player;
            int slot = weaponSlot(player.getInventory(), CrystalAuraSettings.Weapon.SWORD);
            if (slot < 0 && !player.getInventory().getSelectedStack().isIn(ItemTags.SWORDS)) {
                restoreSlot(client);
                return;
            }
            returnSlot = -1;
            if (slot >= 0) {
                player.getInventory().setSelectedSlot(slot);
                ((ClientPlayerInteractionManagerAccessor) client.interactionManager).bimbimbambam$syncSelectedSlot();
            }
        }

        private void restoreSlot(MinecraftClient client) {
            ClientPlayerEntity player = client.player;
            if (returnSlot >= 0 && player != null && client.interactionManager != null) {
                PlayerInventory inv = player.getInventory();
                if (inv.getSelectedSlot() != returnSlot) {
                    inv.setSelectedSlot(returnSlot);
                    ((ClientPlayerInteractionManagerAccessor) client.interactionManager).bimbimbambam$syncSelectedSlot();
                }
            }
            returnSlot = -1;
        }

        /**
         * Feet-level spot {@code forward} blocks ahead (other of 2/3 as fallback) and 1 to the side:
         * already obsidian, or replaceable on a solid top face with nothing standing in it, air above,
         * and within block reach. AUTO side tries the side nearer the hit target first.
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
            double reach = player.getBlockInteractionRange();
            for (int ahead : new int[] {s.forward, 5 - s.forward}) {
                for (Direction side : sides) {
                    BlockPos pos = feet.offset(facing, ahead).offset(side);
                    Vec3d top = new Vec3d(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5); // where we click
                    if (top.squaredDistanceTo(eye) > reach * reach) continue;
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
            double reach = player.getEntityInteractionRange();
            PlayerEntity best = null;
            double bestSq = reach * reach;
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
        List<EndCrystalEntity> found = world.getEntitiesByClass(EndCrystalEntity.class, new Box(base.up()), Entity::isAlive);
        return found.isEmpty() ? null : found.get(0);
    }

    /** Hotbar slot for the knockback hit; -1 keeps the current item (also the fallback). */
    private static int weaponSlot(PlayerInventory inv, CrystalAuraSettings.Weapon weapon) {
        return switch (weapon) {
            case SWORD -> {
                if (inv.getSelectedStack().isIn(ItemTags.SWORDS)) yield -1;
                for (int i = 0; i < PlayerInventory.HOTBAR_SIZE; i++) if (inv.getStack(i).isIn(ItemTags.SWORDS)) yield i;
                yield -1;
            }
            case TOTEM -> inv.getSelectedStack().isOf(Items.TOTEM_OF_UNDYING) ? -1 : hotbarSlot(inv, Items.TOTEM_OF_UNDYING);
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
