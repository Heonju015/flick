package dev.bimbimbambam.client.module.combat;

import dev.bimbimbambam.client.module.option.Option;
import dev.bimbimbambam.client.module.ConfigModule;
import dev.bimbimbambam.client.module.Category;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.LitematicaBridge;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.PrinterSettings;
import dev.bimbimbambam.client.Rotations;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.SmoothAim;
import dev.bimbimbambam.client.SwapGate;
import dev.bimbimbambam.client.mixin.BlockItemInvoker;
import dev.bimbimbambam.client.mixin.ClientPlayerInteractionManagerAccessor;
import net.minecraft.block.AbstractCauldronBlock;
import net.minecraft.block.AbstractRedstoneGateBlock;
import net.minecraft.block.AnvilBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ButtonBlock;
import net.minecraft.block.CakeBlock;
import net.minecraft.block.CartographyTableBlock;
import net.minecraft.block.ComposterBlock;
import net.minecraft.block.CraftingTableBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.DragonEggBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.FlowerPotBlock;
import net.minecraft.block.FluidBlock;
import net.minecraft.block.GrindstoneBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.LoomBlock;
import net.minecraft.block.NoteBlock;
import net.minecraft.block.PistonExtensionBlock;
import net.minecraft.block.PistonHeadBlock;
import net.minecraft.block.RedstoneWireBlock;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.SmithingTableBlock;
import net.minecraft.block.StonecutterBlock;
import net.minecraft.block.TrapdoorBlock;
import net.minecraft.block.Waterloggable;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.SlabType;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.Fluids;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ShulkerBoxScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Util;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

/**
 * Printer: places the blocks of the loaded Litematica schematic (the hologram) around you from your
 * inventory, turning the camera to look at each one before it clicks. Water and lava sources are poured
 * from buckets. A missing bucket comes, in order, from a shulker box in your inventory (placed, opened,
 * emptied of that bucket, mined back) or from the nearest chest, barrel or shulker box in reach.
 *
 * <p>Every action is "aim, then act": a tick picks the next click (face + rotation), the camera turns
 * toward it each rendered frame ({@link #onFrame}, eased by {@link SmoothAim}), and the click is sent on
 * the first tick the view has arrived. The rotation in the look packet sent with the click is the one on
 * screen.
 *
 * <p>How a block gets its orientation: for each solid neighbour face (and, for rotation-dependent blocks,
 * a small grid of yaw/pitch), the item's own placement logic is run client-side against the real world
 * ({@link BlockItemInvoker}); the first click whose predicted state matches the schematic's facing, axis,
 * half, slab type, rotation, hinge, face or attachment is used. Neighbour-dependent shape (stairs corners,
 * fence links, redstone connections) and waterlogging are not compared.
 *
 * <p>Order: lowest layer first, then nearest, so supports exist before what rests on them. Blocks with
 * no solid neighbour, the upper half of doors/plants, bed heads and piston heads are not placed directly.
 *
 * <p>account-risk: on an anticheat server automatic placement, swaps and fast turns can flag; use an alt.
 */
public final class PrinterModule extends ConfigModule<PrinterSettings> {
    private static final long TASK_TIMEOUT_MS = 2000;
    private static final long CONTAINER_TIMEOUT_MS = 1500;
    /** A container that was opened is not tried again for this long. */
    private static final long CONTAINER_RECHECK_MS = 15_000;
    private static final long SHULKER_PLACE_TIMEOUT_MS = 1500;
    private static final long SHULKER_BREAK_TIMEOUT_MS = 8000;
    private static final long SHULKER_PICKUP_TIMEOUT_MS = 6000;
    /** How far from the box a dropped box is looked for, and the most it will walk to it. */
    private static final double DROP_SEARCH = 4.0;
    /** Walk only while facing within this many degrees of the drop. */
    private static final float WALK_FACING_DEG = 20f;
    private static final long STATUS_INTERVAL_MS = 2000;
    /** The view counts as arrived within this many degrees on both axes. */
    private static final float ARRIVED_DEG = 0.15f;

    /** Properties set by how the block was placed; the rest come from neighbours or state changes. */
    private static final List<Property<?>> ORIENTATION = List.of(
            Properties.FACING, Properties.HORIZONTAL_FACING, Properties.HOPPER_FACING, Properties.VERTICAL_DIRECTION,
            Properties.AXIS, Properties.HORIZONTAL_AXIS, Properties.BLOCK_HALF, Properties.SLAB_TYPE,
            Properties.ROTATION, Properties.DOOR_HINGE, Properties.BLOCK_FACE, Properties.ORIENTATION,
            Properties.ATTACHMENT);
    private static final float[] GRID_YAWS = {0f, 90f, 180f, -90f};
    private static final float[] GRID_PITCHES = {0f, 75f, -75f};
    /** Hit heights on a side face (relative to its centre) so top/bottom-half blocks can be chosen. */
    private static final double[] SIDE_HIT_Y = {0.0, 0.25, -0.25};
    private static final double[] NO_OFFSET = {0.0};

    private record Plan(BlockHitResult hit, float yaw, float pitch) {}

    private enum Kind { PLACE, POUR, OPEN_CONTAINER, PLACE_SHULKER, OPEN_SHULKER }

    /** One aimed action: the camera turns to {@code plan}'s rotation, then it runs. */
    private record Task(Kind kind, BlockPos pos, Plan plan, int invSlot, Item item, long deadlineMs) {}

    private enum ShulkerStage { NONE, WAIT_PLACED, WAIT_SCREEN, BREAK, PICKUP }

    private int cooldown;
    private long lastStatusMs;
    private Task task;

    // Camera aim, advanced per frame.
    private boolean aiming;
    private float aimYaw, aimPitch;
    private long lastFrameNanos;

    // Container being opened (nearby chest, or our placed shulker box), the bucket wanted, and when to give up.
    private BlockPos fetchPos;
    private Item fetchItem;
    private long fetchDeadlineMs;
    private int fetchScreenTicks;
    private final Map<BlockPos, Long> containerRetryAt = new HashMap<>();
    private World lastWorld;

    // Shulker box taken from the inventory: where it stands, its item, how many we had before placing it.
    private ShulkerStage shulkerStage = ShulkerStage.NONE;
    private BlockPos shulkerPos;
    private Item shulkerItem;
    private int shulkerCountBefore;
    /** Bucket the box is opened for. */
    private Item shulkerBucket;
    private long shulkerDeadlineMs;
    /** Slot selected before the pickaxe was picked for mining the box, or -1. */
    private int breakReturnSlot = -1;
    /** True while this module holds the forward key to walk to the dropped box. */
    private boolean walking;

    public PrinterModule(ModSettings root, SettingsStore store) {
        super("printer", Category.UTILITY, root, store, s -> s.printer, c -> List.of(
                Option.key(KeySlot.PRINTER_TOGGLE),
                Option.decimal("bimbimbambam.gui.printer.range", PrinterSettings.MIN_RANGE, PrinterSettings.MAX_RANGE,
                        PrinterSettings.RANGE_STEP, "%.1f", "bimbimbambam.gui.printer.range.value",
                        () -> c.range, v -> c.range = v),
                Option.integer("bimbimbambam.gui.printer.pertick", PrinterSettings.MIN_PER_TICK,
                        PrinterSettings.MAX_PER_TICK, 1, "bimbimbambam.opt.value.ticks",
                        () -> c.blocksPerTick, v -> c.blocksPerTick = v),
                Option.integer("bimbimbambam.gui.printer.delay", PrinterSettings.MIN_DELAY, PrinterSettings.MAX_DELAY, 1,
                        "bimbimbambam.gui.printer.delay.value", () -> c.delayTicks, v -> c.delayTicks = v),
                Option.bool("bimbimbambam.gui.printer.rotate", () -> c.rotate, v -> c.rotate = v),
                Option.integer("bimbimbambam.gui.printer.speed", PrinterSettings.MIN_AIM_SPEED,
                        PrinterSettings.MAX_AIM_SPEED, PrinterSettings.AIM_SPEED_STEP,
                        "bimbimbambam.gui.printer.speed.value", () -> c.aimSpeed, v -> c.aimSpeed = v),
                Option.bool("bimbimbambam.gui.printer.fluids", () -> c.fluids, v -> c.fluids = v),
                Option.bool("bimbimbambam.gui.printer.fetch", () -> c.fetchBuckets, v -> c.fetchBuckets = v),
                Option.bool("bimbimbambam.gui.printer.shulker", () -> c.shulkerBuckets, v -> c.shulkerBuckets = v),
                Option.integer("bimbimbambam.gui.printer.slot", 1, 9, 1, "bimbimbambam.opt.value.ticks",
                        () -> c.hotbarSlot, v -> c.hotbarSlot = v)));
    }

    private PrinterSettings settings() {
        return config();
    }

    /** GUI opened: drop the current aim; a shulker box run carries on afterwards. */
    @Override
    public void cancel(MinecraftClient client) {
        stopWalking(client);
        task = null;
        aiming = false;
        if (client.interactionManager != null && shulkerStage == ShulkerStage.BREAK) {
            client.interactionManager.cancelBlockBreaking();
        }
    }

    // ---------------------------------------------------------------- per frame: turn the camera

    /** Turns the camera toward the current aim at {@link PrinterSettings#aimSpeed}; registered on a render event. */
    public void onFrame(MinecraftClient client) {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0f : (now - lastFrameNanos) / 1.0e9f;
        lastFrameNanos = now;
        ClientPlayerEntity player = client.player;
        if (!aiming || player == null || !settings().enabled || !settings().rotate) return;
        if (client.currentScreen != null || !client.isWindowFocused()) return;
        float yaw = player.getYaw();
        float pitch = player.getPitch();
        float[] d = SmoothAim.step(yaw, pitch, aimYaw, aimPitch, settings().aimSpeed, dt);
        if (d[0] == 0f && d[1] == 0f) return;
        setView(player, yaw + d[0], MathHelper.clamp(pitch + d[1], -90f, 90f));
    }

    /** Moves the camera, shifting the previous-tick values too (as mouse input does) so it doesn't jitter. */
    private static void setView(ClientPlayerEntity player, float yaw, float pitch) {
        player.lastYaw += yaw - player.getYaw();
        player.lastPitch += pitch - player.getPitch();
        player.setYaw(yaw);
        player.setPitch(pitch);
    }

    private void aimAt(float yaw, float pitch) {
        aiming = true;
        aimYaw = yaw;
        aimPitch = pitch;
    }

    private boolean arrived(ClientPlayerEntity player, float yaw, float pitch) {
        if (!settings().rotate) return true;
        return Math.abs(Rotations.wrapDegrees(player.getYaw() - yaw)) < ARRIVED_DEG
                && Math.abs(player.getPitch() - pitch) < ARRIVED_DEG;
    }

    // ---------------------------------------------------------------- per tick

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        aiming = false; // re-set below while something is being aimed at
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        ClientPlayerInteractionManager im = client.interactionManager;
        if (world != lastWorld) {
            containerRetryAt.clear();
            resetAll();
            lastWorld = world;
        }
        if (player == null || world == null || im == null) return;

        // A container we opened shows up as a screen, so this runs while inGame is false.
        if (fetchPos != null) {
            tickFetch(client, player, im);
            return;
        }
        if (!settings().enabled) {
            if (task != null || shulkerStage != ShulkerStage.NONE) abort(player, im);
            return;
        }
        if (!inGame || player.isSpectator()) { // paused; resumes when the screen closes
            stopWalking(client);
            return;
        }

        if (task != null) {
            tickTask(world, player, im);
            return;
        }
        if (shulkerStage != ShulkerStage.NONE) {
            tickShulker(world, player, im);
            return;
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }

        World schematic = LitematicaBridge.schematicWorld();
        if (schematic == null) {
            status(player, LitematicaBridge.available() ? "bimbimbambam.msg.printer.no_schematic"
                    : "bimbimbambam.msg.printer.no_litematica");
            return;
        }
        if (!SwapGate.SHARED.canSwap(SwapGate.Source.PRINTER, Util.getMeasuringTimeMs())) return;
        pickNext(world, schematic, player, im);
    }

    /** Chooses the next click; runs it now when the view is already there, otherwise starts aiming. */
    private void pickNext(World world, World schematic, ClientPlayerEntity player, ClientPlayerInteractionManager im) {
        int done = 0;
        Item missing = null;
        Item missingBucket = null;
        for (BlockPos pos : targets(player, world, schematic)) {
            if (done >= settings().blocksPerTick) break;
            BlockState want = schematic.getBlockState(pos);
            Task next;
            if (isFluidSource(want)) {
                Item bucket = want.getFluidState().getFluid().getBucketItem();
                int slot = findItem(player, bucket);
                if (slot < 0) {
                    if (missingBucket == null) missingBucket = bucket;
                    continue;
                }
                Plan plan = planFluid(world, player, pos, want.getFluidState().getFluid());
                if (plan == null) continue;
                next = new Task(Kind.POUR, pos, plan, slot, bucket, deadline());
            } else {
                Item item = want.getBlock().asItem();
                int slot = findItem(player, item);
                if (slot < 0) {
                    if (missing == null) missing = item;
                    continue;
                }
                Plan plan = planBlock(world, player, pos, want, world.getBlockState(pos), player.getInventory().getStack(slot));
                if (plan == null) continue;
                next = new Task(Kind.PLACE, pos, plan, slot, item, deadline());
            }
            if (arrived(player, next.plan().yaw(), next.plan().pitch())) {
                execute(world, schematic, player, im, next);
                done++;
                continue;
            }
            task = next;
            aimAt(next.plan().yaw(), next.plan().pitch());
            return;
        }

        if (done > 0) {
            cooldown = settings().delayTicks;
        } else if (missingBucket != null) {
            if (settings().shulkerBuckets && startShulker(world, schematic, player, missingBucket)) return;
            if (settings().fetchBuckets && startContainerFetch(world, player, missingBucket)) return;
            status(player, "bimbimbambam.msg.printer.no_bucket", missingBucket.getName());
        } else if (missing != null) {
            status(player, "bimbimbambam.msg.printer.missing", missing.getName());
        }
    }

    private static long deadline() {
        return Util.getMeasuringTimeMs() + TASK_TIMEOUT_MS;
    }

    private void tickTask(World world, ClientPlayerEntity player, ClientPlayerInteractionManager im) {
        Task t = task;
        if (Util.getMeasuringTimeMs() > t.deadlineMs()) {
            task = null; // couldn't get there (you kept turning away); the next tick plans again
            if (t.kind() == Kind.PLACE_SHULKER) shulkerStage = ShulkerStage.NONE;
            if (t.kind() == Kind.OPEN_SHULKER) beginBreak();
            return;
        }
        aimAt(t.plan().yaw(), t.plan().pitch());
        if (!arrived(player, t.plan().yaw(), t.plan().pitch())) return;
        task = null;
        aiming = false;
        execute(world, LitematicaBridge.schematicWorld(), player, im, t);
    }

    /** Runs an aimed action, re-checking that it still applies now that the view is there. */
    private void execute(World world, World schematic, ClientPlayerEntity player, ClientPlayerInteractionManager im, Task t) {
        PlayerInventory inv = player.getInventory();
        switch (t.kind()) {
            case PLACE -> {
                if (schematic == null || !inv.getStack(t.invSlot()).isOf(t.item())) return;
                BlockState want = schematic.getBlockState(t.pos());
                if (!needsWork(want, world.getBlockState(t.pos()))) return;
                if (!(inv.getStack(t.invSlot()).getItem() instanceof BlockItem item)) return;
                boolean anySlab = !isSlabCompletion(want, world.getBlockState(t.pos())) && want.contains(Properties.SLAB_TYPE)
                        && want.get(Properties.SLAB_TYPE) == SlabType.DOUBLE;
                float yaw = player.getYaw();
                float pitch = player.getPitch();
                boolean ok;
                try {
                    ok = predicts(item, player, inv.getStack(t.invSlot()), t.plan().hit(), t.plan().yaw(), t.plan().pitch(),
                            t.pos(), want, anySlab);
                } finally {
                    player.setYaw(yaw);
                    player.setPitch(pitch);
                }
                if (!ok) return;
                act(player, im, t.invSlot(), t.plan(), true);
                cooldown = settings().delayTicks;
            }
            case POUR -> {
                if (!inv.getStack(t.invSlot()).isOf(t.item())) return;
                act(player, im, t.invSlot(), t.plan(), false);
                cooldown = settings().delayTicks;
            }
            case OPEN_CONTAINER, OPEN_SHULKER -> {
                faceExactly(player, t.plan());
                im.interactBlock(player, Hand.MAIN_HAND, t.plan().hit());
                player.swingHand(Hand.MAIN_HAND);
                fetchPos = t.pos();
                fetchItem = t.item();
                fetchDeadlineMs = Util.getMeasuringTimeMs() + CONTAINER_TIMEOUT_MS;
                fetchScreenTicks = 0;
                if (t.kind() == Kind.OPEN_CONTAINER) {
                    containerRetryAt.put(t.pos(), Util.getMeasuringTimeMs() + CONTAINER_RECHECK_MS);
                } else {
                    shulkerStage = ShulkerStage.WAIT_SCREEN;
                }
            }
            case PLACE_SHULKER -> {
                if (!inv.getStack(t.invSlot()).isOf(t.item())) {
                    shulkerStage = ShulkerStage.NONE;
                    return;
                }
                act(player, im, t.invSlot(), t.plan(), true);
                shulkerStage = ShulkerStage.WAIT_PLACED;
                shulkerDeadlineMs = Util.getMeasuringTimeMs() + SHULKER_PLACE_TIMEOUT_MS;
            }
        }
    }

    // ---------------------------------------------------------------- targets

    /** Schematic positions in range that still need something, lowest layer first, then nearest. */
    private List<BlockPos> targets(ClientPlayerEntity player, World world, World schematic) {
        Vec3d eye = player.getEyePos();
        double r = Math.min(settings().range, player.getBlockInteractionRange());
        double rSq = r * r;
        List<BlockPos> out = new ArrayList<>();
        BlockPos min = BlockPos.ofFloored(eye.x - r, eye.y - r, eye.z - r);
        BlockPos max = BlockPos.ofFloored(eye.x + r, eye.y + r, eye.z + r);
        for (BlockPos pos : BlockPos.iterate(min, max)) {
            if (Vec3d.ofCenter(pos).squaredDistanceTo(eye) > rSq) continue;
            BlockState want = schematic.getBlockState(pos);
            if (want.isAir()) continue;
            BlockState have = world.getBlockState(pos);
            if (!needsWork(want, have)) continue;
            if (!LitematicaBridge.inLayerRange(pos.getX(), pos.getY(), pos.getZ())) continue;
            out.add(pos.toImmutable());
        }
        out.sort(Comparator.<BlockPos>comparingInt(BlockPos::getY)
                .thenComparingDouble(p -> Vec3d.ofCenter(p).squaredDistanceTo(eye)));
        return out;
    }

    private boolean needsWork(BlockState want, BlockState have) {
        if (isFluidSource(want)) {
            if (!settings().fluids) return false;
            if (have.getFluidState().isStill() && have.getFluidState().getFluid() == want.getFluidState().getFluid()) {
                return false;
            }
            return have.isAir() || (have.isReplaceable() && !have.getFluidState().isStill());
        }
        if (have == want || skipped(want)) return false;
        if (isSlabCompletion(want, have)) return true;
        return have.isAir() || have.isReplaceable();
    }

    private static boolean isFluidSource(BlockState state) {
        return state.getBlock() instanceof FluidBlock && state.getFluidState().isStill()
                && (state.getFluidState().getFluid() == Fluids.WATER || state.getFluidState().getFluid() == Fluids.LAVA);
    }

    /** Parts that appear on their own, or have no item to place them with. */
    private static boolean skipped(BlockState want) {
        if (want.getBlock() instanceof FluidBlock) return true; // flowing fluid
        if (want.getBlock() instanceof PistonHeadBlock || want.getBlock() instanceof PistonExtensionBlock) return true;
        if (want.contains(Properties.DOUBLE_BLOCK_HALF) && want.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            return true;
        }
        if (want.contains(Properties.BED_PART) && want.get(Properties.BED_PART) == BedPart.HEAD) return true;
        return want.getBlock().asItem() == Items.AIR;
    }

    /** A single slab already sits where the schematic has the double slab of the same block. */
    private static boolean isSlabCompletion(BlockState want, BlockState have) {
        return want.contains(Properties.SLAB_TYPE) && want.get(Properties.SLAB_TYPE) == SlabType.DOUBLE
                && have.getBlock() == want.getBlock() && have.get(Properties.SLAB_TYPE) != SlabType.DOUBLE;
    }

    // ---------------------------------------------------------------- planning

    /** A click (face + rotation) that places {@code want} at {@code pos}, or null when none works. */
    private Plan planBlock(World world, ClientPlayerEntity player, BlockPos pos, BlockState want, BlockState have,
                           ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item)) return null;
        boolean intoSlab = isSlabCompletion(want, have);
        // First step of a double slab: any single slab of that block is right.
        boolean anySlab = !intoSlab && want.contains(Properties.SLAB_TYPE) && want.get(Properties.SLAB_TYPE) == SlabType.DOUBLE;
        boolean oriented = false;
        for (Property<?> p : ORIENTATION) oriented |= want.contains(p);

        Vec3d eye = player.getEyePos();
        double reach = player.getBlockInteractionRange();
        float camYaw = player.getYaw();
        float camPitch = player.getPitch();
        try {
            for (Direction dir : Direction.values()) {
                BlockPos clicked;
                Direction side;
                Vec3d face;
                if (intoSlab) {
                    clicked = pos; // click the slab itself: its top face for a bottom slab, and so on
                    side = dir;
                    face = Vec3d.ofCenter(pos).add(dir.getOffsetX() * 0.5, dir.getOffsetY() * 0.5, dir.getOffsetZ() * 0.5);
                } else {
                    clicked = pos.offset(dir);
                    BlockState ns = world.getBlockState(clicked);
                    if (ns.isAir() || ns.isReplaceable() || ns.getOutlineShape(world, clicked).isEmpty()) continue;
                    if (!player.isSneaking() && opensOnClick(ns)) continue; // the click would use it instead
                    side = dir.getOpposite();
                    face = Vec3d.ofCenter(pos).add(dir.getOffsetX() * 0.5, dir.getOffsetY() * 0.5, dir.getOffsetZ() * 0.5);
                }
                for (double dy : dir.getAxis().isHorizontal() ? SIDE_HIT_Y : NO_OFFSET) {
                    Vec3d hitVec = face.add(0, dy, 0);
                    if (eye.squaredDistanceTo(hitVec) > reach * reach) continue;
                    BlockHitResult hit = new BlockHitResult(hitVec, side, clicked, false);
                    if (!settings().rotate) {
                        if (predicts(item, player, stack, hit, camYaw, camPitch, pos, want, anySlab)) {
                            return new Plan(hit, camYaw, camPitch);
                        }
                        continue;
                    }
                    float[] look = lookAt(eye, hitVec, camYaw);
                    if (predicts(item, player, stack, hit, look[0], look[1], pos, want, anySlab)) {
                        return new Plan(hit, look[0], look[1]);
                    }
                    if (!oriented) continue;
                    for (float yaw : GRID_YAWS) {
                        for (float pitch : GRID_PITCHES) {
                            float y = Rotations.nearestEquivalent(camYaw, yaw);
                            if (predicts(item, player, stack, hit, y, pitch, pos, want, anySlab)) {
                                return new Plan(hit, y, pitch);
                            }
                        }
                    }
                }
            }
            return null;
        } finally {
            player.setYaw(camYaw);
            player.setPitch(camPitch);
        }
    }

    /** Runs the item's placement for this click and rotation; true when it lands {@code want} at {@code pos}. */
    private static boolean predicts(BlockItem item, ClientPlayerEntity player, ItemStack stack, BlockHitResult hit,
                                    float yaw, float pitch, BlockPos pos, BlockState want, boolean anySlab) {
        player.setYaw(yaw);
        player.setPitch(pitch);
        ItemPlacementContext ctx = item.getPlacementContext(new ItemPlacementContext(player, Hand.MAIN_HAND, stack, hit));
        if (ctx == null || !ctx.canPlace() || !ctx.getBlockPos().equals(pos)) return false;
        BlockItemInvoker invoker = (BlockItemInvoker) item;
        BlockState state = invoker.bimbimbambam$getPlacementState(ctx);
        if (state == null || !invoker.bimbimbambam$canPlace(ctx, state)) return false;
        return matches(state, want, anySlab);
    }

    static boolean matches(BlockState placed, BlockState want, boolean anySlab) {
        if (placed.getBlock() != want.getBlock()) return false;
        for (Property<?> p : ORIENTATION) {
            if (!want.contains(p)) continue;
            if (anySlab && p == Properties.SLAB_TYPE) continue;
            if (!Objects.equals(placed.get(p), want.get(p))) return false;
        }
        return true;
    }

    /**
     * A look at a solid neighbour face whose ray, as the bucket will cast it, hits that exact face, so the
     * fluid goes into {@code pos}. Waterloggable neighbours are skipped for water (the bucket would fill them).
     */
    private Plan planFluid(World world, ClientPlayerEntity player, BlockPos pos, Fluid fluid) {
        Vec3d eye = player.getEyePos();
        double reach = player.getBlockInteractionRange();
        float camYaw = player.getYaw();
        for (Direction dir : Direction.values()) {
            BlockPos clicked = pos.offset(dir);
            BlockState ns = world.getBlockState(clicked);
            if (ns.isAir() || ns.isReplaceable() || ns.getOutlineShape(world, clicked).isEmpty()) continue;
            if (fluid == Fluids.WATER && ns.getBlock() instanceof Waterloggable) continue;
            if (!player.isSneaking() && opensOnClick(ns)) continue;
            Direction side = dir.getOpposite();
            Vec3d face = Vec3d.ofCenter(pos).add(dir.getOffsetX() * 0.5, dir.getOffsetY() * 0.5, dir.getOffsetZ() * 0.5);
            for (double[] o : new double[][] {{0, 0}, {0.3, 0}, {-0.3, 0}, {0, 0.3}, {0, -0.3}}) {
                Vec3d point = face.add(lateral(side, o[0], o[1]));
                float[] look = lookAt(eye, point, camYaw);
                Vec3d end = eye.add(Vec3d.fromPolar(look[1], look[0]).multiply(reach));
                BlockHitResult ray = world.raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.OUTLINE,
                        RaycastContext.FluidHandling.NONE, player));
                if (ray.getType() == HitResult.Type.BLOCK && ray.getBlockPos().equals(clicked) && ray.getSide() == side) {
                    return new Plan(ray, look[0], look[1]);
                }
            }
        }
        return null;
    }

    /** An offset within the plane of a face, along its two in-plane axes. */
    private static Vec3d lateral(Direction side, double a, double b) {
        return switch (side.getAxis()) {
            case X -> new Vec3d(0, a, b);
            case Y -> new Vec3d(a, 0, b);
            case Z -> new Vec3d(a, b, 0);
        };
    }

    /** Blocks a plain right-click uses instead of placing against (only sneaking would place). */
    private static boolean opensOnClick(BlockState state) {
        if (state.hasBlockEntity()) return true; // chests, furnaces, signs, beds, hoppers, ...
        Block b = state.getBlock();
        return b instanceof DoorBlock || b instanceof TrapdoorBlock || b instanceof FenceGateBlock
                || b instanceof ButtonBlock || b instanceof LeverBlock || b instanceof AbstractRedstoneGateBlock
                || b instanceof NoteBlock || b instanceof CraftingTableBlock || b instanceof AnvilBlock
                || b instanceof GrindstoneBlock || b instanceof StonecutterBlock || b instanceof LoomBlock
                || b instanceof CartographyTableBlock || b instanceof SmithingTableBlock || b instanceof CakeBlock
                || b instanceof RespawnAnchorBlock || b instanceof DragonEggBlock || b instanceof ComposterBlock
                || b instanceof RedstoneWireBlock || b instanceof AbstractCauldronBlock || b instanceof FlowerPotBlock;
    }

    /** {yaw, pitch} from {@code eye} to {@code target}; yaw is kept on the camera's turn count. */
    private static float[] lookAt(Vec3d eye, Vec3d target, float camYaw) {
        double dx = target.x - eye.x;
        double dz = target.z - eye.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = horiz < 1.0e-4 ? camYaw : Rotations.nearestEquivalent(camYaw, Rotations.yawToward(eye.x, eye.z, target.x, target.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(target.y - eye.y, horiz));
        return new float[] {yaw, Math.max(-90f, Math.min(90f, pitch))};
    }

    // ---------------------------------------------------------------- acting

    /** Snaps the last fraction of a degree so the click uses exactly the planned rotation, and tells the server. */
    private void faceExactly(ClientPlayerEntity player, Plan plan) {
        if (!settings().rotate) return;
        setView(player, plan.yaw(), plan.pitch());
        // The movement packet for this tick goes out after the click, so send the rotation first.
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(plan.yaw(), plan.pitch(),
                player.isOnGround(), player.horizontalCollision));
    }

    /**
     * Selects the item (pulling it into the printer hotbar slot when it is in the main inventory), places
     * ({@code block}) or pours with the view on the plan, then selects the slot you had before.
     */
    private void act(ClientPlayerEntity player, ClientPlayerInteractionManager im, int invSlot, Plan plan, boolean block) {
        PlayerInventory inv = player.getInventory();
        int original = inv.getSelectedSlot();
        int hotbar = invSlot;
        if (invSlot >= 9) {
            hotbar = settings().hotbarSlot - 1;
            // Player screen handler: main inventory slots 9-35 keep their index; SWAP's button is the hotbar slot.
            im.clickSlot(player.playerScreenHandler.syncId, invSlot, hotbar, SlotActionType.SWAP, player);
        }
        inv.setSelectedSlot(hotbar);
        faceExactly(player, plan);
        // Both sync the selected slot first; the use-item packet also carries the rotation.
        if (block) im.interactBlock(player, Hand.MAIN_HAND, plan.hit());
        else im.interactItem(player, Hand.MAIN_HAND);
        player.swingHand(Hand.MAIN_HAND);
        if (inv.getSelectedSlot() != original) {
            inv.setSelectedSlot(original);
            ((ClientPlayerInteractionManagerAccessor) im).bimbimbambam$syncSelectedSlot();
        }
        if (hotbar != original) SwapGate.SHARED.record(SwapGate.Source.PRINTER, Util.getMeasuringTimeMs());
    }

    /** Hotbar first, then the main inventory; -1 when absent. */
    private static int findItem(ClientPlayerEntity player, Item item) {
        if (item == Items.AIR) return -1;
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getStack(i);
            if (!s.isEmpty() && s.isOf(item)) return i;
        }
        return -1;
    }

    private static int countItem(ClientPlayerEntity player, Item item) {
        PlayerInventory inv = player.getInventory();
        int n = 0;
        for (int i = 0; i < inv.size(); i++) {
            if (inv.getStack(i).isOf(item)) n += inv.getStack(i).getCount();
        }
        return n;
    }

    /** A click on {@code pos}'s face toward the eyes, with the rotation looking at that face's centre. */
    private static Plan faceToward(ClientPlayerEntity player, BlockPos pos) {
        Vec3d eye = player.getEyePos();
        Vec3d center = Vec3d.ofCenter(pos);
        Direction side = Direction.getFacing(eye.subtract(center));
        Vec3d hitVec = center.add(side.getOffsetX() * 0.5, side.getOffsetY() * 0.5, side.getOffsetZ() * 0.5);
        float[] look = lookAt(eye, hitVec, player.getYaw());
        return new Plan(new BlockHitResult(hitVec, side, pos, false), look[0], look[1]);
    }

    // ---------------------------------------------------------------- bucket from a nearby container

    /** Aims at the nearest untried chest, barrel or shulker box in reach to open it. False when there is none. */
    private boolean startContainerFetch(World world, ClientPlayerEntity player, Item bucket) {
        if (player.isSneaking()) return false; // a sneaking click places the held item instead of opening
        long now = Util.getMeasuringTimeMs();
        Vec3d eye = player.getEyePos();
        double reach = player.getBlockInteractionRange();
        BlockPos best = null;
        double bestSq = reach * reach;
        BlockPos min = BlockPos.ofFloored(eye.x - reach, eye.y - reach, eye.z - reach);
        BlockPos max = BlockPos.ofFloored(eye.x + reach, eye.y + reach, eye.z + reach);
        for (BlockPos pos : BlockPos.iterate(min, max)) {
            BlockEntity be = world.getBlockEntity(pos);
            if (!(be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity || be instanceof ShulkerBoxBlockEntity)) {
                continue;
            }
            Long retry = containerRetryAt.get(pos);
            if (retry != null && retry > now) continue;
            double d = Vec3d.ofCenter(pos).squaredDistanceTo(eye);
            if (d <= bestSq) {
                bestSq = d;
                best = pos.toImmutable();
            }
        }
        if (best == null) return false;
        Plan plan = faceToward(player, best);
        task = new Task(Kind.OPEN_CONTAINER, best, plan, -1, bucket, deadline());
        aimAt(plan.yaw(), plan.pitch());
        return true;
    }

    /** Waits for the container screen, shift-clicks every wanted bucket out, closes it; gives up after a timeout. */
    private void tickFetch(MinecraftClient client, ClientPlayerEntity player, ClientPlayerInteractionManager im) {
        if (client.currentScreen instanceof HandledScreen<?> screen) {
            ScreenHandler handler = screen.getScreenHandler();
            int size = handler instanceof GenericContainerScreenHandler g ? g.getRows() * 9
                    : handler instanceof ShulkerBoxScreenHandler ? 27 : -1;
            if (size > 0) {
                // The contents packet follows the open-screen packet; give it one tick to land.
                if (++fetchScreenTicks < 2) return;
                for (int i = 0; i < size && i < handler.slots.size(); i++) {
                    if (handler.getSlot(i).getStack().isOf(fetchItem)) {
                        im.clickSlot(handler.syncId, i, 0, SlotActionType.QUICK_MOVE, player);
                    }
                }
                player.closeHandledScreen();
                endFetch();
                return;
            }
        }
        if (Util.getMeasuringTimeMs() > fetchDeadlineMs) endFetch(); // didn't open: blocked lid, protected, ...
    }

    private void endFetch() {
        fetchPos = null;
        fetchItem = null;
        cooldown = 2;
        if (shulkerStage == ShulkerStage.WAIT_SCREEN) beginBreak(); // take our box back either way
    }

    // ---------------------------------------------------------------- bucket from a shulker box in the inventory

    /**
     * Finds an inventory shulker box holding {@code bucket} and a free spot for it (solid floor, air above
     * for the lid, not part of the schematic), and aims to place it there. False when either is missing.
     */
    private boolean startShulker(World world, World schematic, ClientPlayerEntity player, Item bucket) {
        PlayerInventory inv = player.getInventory();
        int slot = -1;
        for (int i = 0; i < 36 && slot < 0; i++) {
            ItemStack s = inv.getStack(i);
            if (!(s.getItem() instanceof BlockItem bi) || !(bi.getBlock() instanceof ShulkerBoxBlock)) continue;
            ContainerComponent contents = s.get(DataComponentTypes.CONTAINER);
            if (contents == null) continue;
            for (ItemStack inside : contents.iterateNonEmpty()) {
                if (inside.isOf(bucket)) {
                    slot = i;
                    break;
                }
            }
        }
        if (slot < 0) return false;
        ItemStack box = inv.getStack(slot);
        BlockItem boxItem = (BlockItem) box.getItem();
        // Placed on a floor it faces up, so the lid needs the block above free.
        BlockState want = boxItem.getBlock().getDefaultState().with(ShulkerBoxBlock.FACING, Direction.UP);

        Vec3d eye = player.getEyePos();
        double reach = Math.min(settings().range, player.getBlockInteractionRange());
        BlockPos min = BlockPos.ofFloored(eye.x - reach, eye.y - reach, eye.z - reach);
        BlockPos max = BlockPos.ofFloored(eye.x + reach, eye.y + reach, eye.z + reach);
        List<BlockPos> spots = new ArrayList<>();
        for (BlockPos pos : BlockPos.iterate(min, max)) {
            if (!world.getBlockState(pos).isAir() || !world.getBlockState(pos.up()).isAir()) continue;
            if (!schematic.getBlockState(pos).isAir() || !schematic.getBlockState(pos.up()).isAir()) continue;
            BlockPos floor = pos.down();
            BlockState fs = world.getBlockState(floor);
            if (fs.isAir() || fs.isReplaceable() || fs.getOutlineShape(world, floor).isEmpty()) continue;
            if (!player.isSneaking() && opensOnClick(fs)) continue;
            spots.add(pos.toImmutable());
        }
        spots.sort(Comparator.comparingDouble(p -> Vec3d.ofCenter(p).squaredDistanceTo(eye)));
        float camYaw = player.getYaw();
        float camPitch = player.getPitch();
        try {
            for (BlockPos pos : spots) {
                Vec3d hitVec = new Vec3d(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                if (eye.squaredDistanceTo(hitVec) > reach * reach) continue;
                BlockHitResult hit = new BlockHitResult(hitVec, Direction.UP, pos.down(), false);
                float[] look = settings().rotate ? lookAt(eye, hitVec, camYaw) : new float[] {camYaw, camPitch};
                if (!predicts(boxItem, player, box, hit, look[0], look[1], pos, want, false)) continue;
                shulkerItem = box.getItem();
                shulkerBucket = bucket;
                shulkerCountBefore = countItem(player, shulkerItem);
                shulkerPos = pos;
                shulkerStage = ShulkerStage.WAIT_PLACED; // becomes real once the place task runs
                task = new Task(Kind.PLACE_SHULKER, pos, new Plan(hit, look[0], look[1]), slot, shulkerItem, deadline());
                aimAt(look[0], look[1]);
                return true;
            }
        } finally {
            player.setYaw(camYaw);
            player.setPitch(camPitch);
        }
        status(player, "bimbimbambam.msg.printer.no_room");
        return false;
    }

    private void tickShulker(World world, ClientPlayerEntity player, ClientPlayerInteractionManager im) {
        long now = Util.getMeasuringTimeMs();
        BlockState at = world.getBlockState(shulkerPos);
        switch (shulkerStage) {
            case WAIT_PLACED -> {
                if (at.getBlock() instanceof ShulkerBoxBlock) {
                    Plan plan = faceToward(player, shulkerPos);
                    task = new Task(Kind.OPEN_SHULKER, shulkerPos, plan, -1, shulkerBucket, deadline());
                    aimAt(plan.yaw(), plan.pitch());
                } else if (now > shulkerDeadlineMs) {
                    shulkerStage = ShulkerStage.NONE; // never appeared: still in the inventory
                }
            }
            case BREAK -> {
                if (!(at.getBlock() instanceof ShulkerBoxBlock)) {
                    restoreBreakSlot(player, im);
                    shulkerStage = ShulkerStage.PICKUP;
                    shulkerDeadlineMs = now + SHULKER_PICKUP_TIMEOUT_MS;
                    return;
                }
                if (now > shulkerDeadlineMs) {
                    im.cancelBlockBreaking();
                    restoreBreakSlot(player, im);
                    status(player, "bimbimbambam.msg.printer.shulker_left", shulkerPos.toShortString());
                    shulkerStage = ShulkerStage.NONE;
                    return;
                }
                Plan plan = faceToward(player, shulkerPos);
                aimAt(plan.yaw(), plan.pitch());
                if (!arrived(player, plan.yaw(), plan.pitch())) return;
                selectBestTool(player, im, at);
                faceExactly(player, plan);
                // Starts the dig on the first call and advances it every tick after (vanilla's held-attack path).
                im.updateBlockBreakingProgress(shulkerPos, plan.hit().getSide());
                player.swingHand(Hand.MAIN_HAND);
            }
            case PICKUP -> {
                MinecraftClient client = MinecraftClient.getInstance();
                if (countItem(player, shulkerItem) >= shulkerCountBefore) {
                    stopWalking(client);
                    shulkerStage = ShulkerStage.NONE;
                    cooldown = 2;
                } else if (now > shulkerDeadlineMs) {
                    stopWalking(client);
                    status(player, "bimbimbambam.msg.printer.shulker_dropped", shulkerPos.toShortString());
                    shulkerStage = ShulkerStage.NONE;
                } else {
                    walkToDrop(client, world, player);
                }
            }
            default -> shulkerStage = ShulkerStage.NONE;
        }
    }

    /**
     * Turns toward the dropped box and holds forward until it is picked up. Never walks off a drop of more
     * than one block; stops (and lets the timeout report it) when the next step would.
     */
    private void walkToDrop(MinecraftClient client, World world, ClientPlayerEntity player) {
        ItemEntity drop = null;
        double best = Double.MAX_VALUE;
        for (ItemEntity e : world.getEntitiesByClass(ItemEntity.class, new Box(shulkerPos).expand(DROP_SEARCH),
                e -> e.isAlive() && e.getStack().isOf(shulkerItem))) {
            double d = e.squaredDistanceTo(player);
            if (d < best) {
                best = d;
                drop = e;
            }
        }
        if (drop == null) { // not spawned yet, or already being picked up
            stopWalking(client);
            return;
        }
        double dx = drop.getX() - player.getX();
        double dz = drop.getZ() - player.getZ();
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz < 0.5) { // on top of it: pickup happens on its own
            stopWalking(client);
            return;
        }
        float yaw = Rotations.nearestEquivalent(player.getYaw(), Rotations.yawToward(player.getX(), player.getZ(), drop.getX(), drop.getZ()));
        float pitch = (float) -Math.toDegrees(Math.atan2(drop.getY() - player.getEyeY(), horiz));
        aimAt(yaw, MathHelper.clamp(pitch, -90f, 90f));
        boolean facing = Math.abs(Rotations.wrapDegrees(player.getYaw() - yaw)) < WALK_FACING_DEG;
        if (facing && safeStep(world, player, dx / horiz, dz / horiz)) {
            client.options.forwardKey.setPressed(true);
            walking = true;
        } else {
            stopWalking(client);
        }
    }

    /** False when the ground a step ahead is missing for more than one block down. */
    private static boolean safeStep(World world, ClientPlayerEntity player, double dirX, double dirZ) {
        double x = player.getX() + dirX * 0.7;
        double z = player.getZ() + dirZ * 0.7;
        BlockPos feet = BlockPos.ofFloored(x, player.getY() - 0.01, z);
        return !world.getBlockState(feet).getCollisionShape(world, feet).isEmpty()
                || !world.getBlockState(feet.down()).getCollisionShape(world, feet.down()).isEmpty();
    }

    /** Lets go of the forward key, unless you are physically holding it yourself. */
    private void stopWalking(MinecraftClient client) {
        if (!walking) return;
        walking = false;
        KeyBinding forward = client.options.forwardKey;
        InputUtil.Key key = KeyBindingHelper.getBoundKeyOf(forward);
        boolean held = key.getCategory() == InputUtil.Type.KEYSYM && InputUtil.isKeyPressed(client.getWindow(), key.getCode());
        forward.setPressed(held);
    }

    private void beginBreak() {
        shulkerStage = ShulkerStage.BREAK;
        shulkerDeadlineMs = Util.getMeasuringTimeMs() + SHULKER_BREAK_TIMEOUT_MS;
    }

    /** Holds the fastest hotbar tool for {@code state} while mining; the slot comes back afterwards. */
    private void selectBestTool(ClientPlayerEntity player, ClientPlayerInteractionManager im, BlockState state) {
        PlayerInventory inv = player.getInventory();
        int best = inv.getSelectedSlot();
        float bestSpeed = inv.getStack(best).getMiningSpeedMultiplier(state);
        for (int h = 0; h < 9; h++) {
            float speed = inv.getStack(h).getMiningSpeedMultiplier(state);
            if (speed > bestSpeed) {
                bestSpeed = speed;
                best = h;
            }
        }
        if (best == inv.getSelectedSlot()) return;
        if (breakReturnSlot < 0) breakReturnSlot = inv.getSelectedSlot();
        inv.setSelectedSlot(best);
        ((ClientPlayerInteractionManagerAccessor) im).bimbimbambam$syncSelectedSlot();
    }

    private void restoreBreakSlot(ClientPlayerEntity player, ClientPlayerInteractionManager im) {
        if (breakReturnSlot < 0) return;
        player.getInventory().setSelectedSlot(breakReturnSlot);
        ((ClientPlayerInteractionManagerAccessor) im).bimbimbambam$syncSelectedSlot();
        breakReturnSlot = -1;
    }

    /** Module turned off mid-run: stop digging, put the slot back, and say where a placed box was left. */
    private void abort(ClientPlayerEntity player, ClientPlayerInteractionManager im) {
        if (shulkerStage == ShulkerStage.BREAK) im.cancelBlockBreaking();
        restoreBreakSlot(player, im);
        if (shulkerStage == ShulkerStage.BREAK || shulkerStage == ShulkerStage.WAIT_SCREEN) {
            player.sendMessage(Text.translatable("bimbimbambam.msg.printer.shulker_left", shulkerPos.toShortString()), true);
        }
        resetAll();
    }

    private void resetAll() {
        stopWalking(MinecraftClient.getInstance());
        task = null;
        aiming = false;
        fetchPos = null;
        fetchItem = null;
        shulkerStage = ShulkerStage.NONE;
        breakReturnSlot = -1;
    }

    // ---------------------------------------------------------------- status

    private void status(ClientPlayerEntity player, String key, Object... args) {
        long now = Util.getMeasuringTimeMs();
        if (now - lastStatusMs < STATUS_INTERVAL_MS) return;
        lastStatusMs = now;
        player.sendMessage(Text.translatable(key, args), true);
    }

    @Override
    public KeySlot toggleKey() {
        return KeySlot.PRINTER_TOGGLE;
    }

    @Override
    protected void onToggled(boolean enabled) {
        if (!enabled) cancel(MinecraftClient.getInstance());
    }
}
