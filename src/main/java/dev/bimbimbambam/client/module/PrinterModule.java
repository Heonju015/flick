package dev.bimbimbambam.client.module;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import dev.bimbimbambam.client.BodyRotation;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.LitematicaBridge;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.PrinterSettings;
import dev.bimbimbambam.client.Rotations;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.SwapGate;
import dev.bimbimbambam.client.mixin.BlockItemInvoker;
import dev.bimbimbambam.client.mixin.ClientPlayerInteractionManagerAccessor;
import dev.bimbimbambam.client.ui.PrinterSettingsScreen;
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
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.world.ClientWorld;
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
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

/**
 * Printer: places the blocks of the loaded Litematica schematic (the hologram) around you from your
 * inventory. Water and lava sources are poured from buckets; a missing bucket is taken from the nearest
 * chest, barrel or shulker box in reach (opened, shift-clicked, closed).
 *
 * <p>How a block gets its orientation: for each solid neighbour face (and, for rotation-dependent blocks,
 * a small grid of yaw/pitch), the item's own placement logic is run client-side against the real world
 * ({@link BlockItemInvoker}); the first click whose predicted state matches the schematic's facing, axis,
 * half, slab type, rotation, hinge, face or attachment is sent, with a look packet carrying that rotation
 * before it and one restoring yours after. Neighbour-dependent shape (stairs corners, fence links,
 * redstone connections) and waterlogging are not compared.
 *
 * <p>Order: lowest layer first, then nearest, so supports exist before what rests on them. Blocks with
 * no solid neighbour, the upper half of doors/plants, bed heads and piston heads are not placed directly.
 *
 * <p>account-risk: on an anticheat server automatic placement, swaps and look packets can flag; use an alt.
 */
public final class PrinterModule implements Module {
    private static final int MAX_TRIES_PER_TICK = 24;
    private static final long CONTAINER_TIMEOUT_MS = 1500;
    /** A container that was opened is not tried again for this long. */
    private static final long CONTAINER_RECHECK_MS = 15_000;
    private static final long STATUS_INTERVAL_MS = 2000;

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

    private final ModSettings root;
    private final SettingsStore store;

    private int cooldown;
    private long lastStatusMs;

    // Bucket fetch: container being opened, the bucket wanted, and when to give up.
    private BlockPos fetchPos;
    private Item fetchItem;
    private long fetchDeadlineMs;
    private int fetchScreenTicks;
    private final Map<BlockPos, Long> containerRetryAt = new HashMap<>();
    private World lastWorld;

    public PrinterModule(ModSettings root, SettingsStore store) {
        this.root = root;
        this.store = store;
    }

    private PrinterSettings settings() {
        return root.printer;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.printer");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.printer.desc");
    }

    @Override
    public Category category() {
        return Category.MISC;
    }

    @Override
    public boolean isEnabled() {
        return settings().enabled;
    }

    @Override
    public void setEnabled(boolean enabled) {
        settings().enabled = enabled;
        store.save(root);
    }

    @Override
    public KeySlot toggleKey() {
        return KeySlot.PRINTER_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new PrinterSettingsScreen(parent, root, store);
    }

    @Override
    public void cancel(MinecraftClient client) {
        fetchPos = null;
        fetchItem = null;
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        ClientPlayerInteractionManager im = client.interactionManager;
        if (world != lastWorld) {
            containerRetryAt.clear();
            fetchPos = null;
            lastWorld = world;
        }
        if (player == null || world == null || im == null) return;

        // A container we opened shows up as a screen, so this runs while inGame is false.
        if (fetchPos != null) {
            tickFetch(client, player, im);
            return;
        }
        if (!inGame || !settings().enabled || player.isSpectator()) return;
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

        int placed = 0;
        int tries = 0;
        Item missing = null;
        Item missingBucket = null;
        for (BlockPos pos : targets(player, world, schematic)) {
            if (placed >= settings().blocksPerTick || tries >= MAX_TRIES_PER_TICK) break;
            tries++;
            BlockState want = schematic.getBlockState(pos);

            if (isFluidSource(want)) {
                Fluid fluid = want.getFluidState().getFluid();
                Item bucket = fluid.getBucketItem();
                int slot = findItem(player, bucket);
                if (slot < 0) {
                    if (missingBucket == null) missingBucket = bucket;
                    continue;
                }
                Plan plan = planFluid(world, player, pos, fluid);
                if (plan == null) continue;
                use(player, im, slot, plan, false);
                placed++;
                continue;
            }

            Item item = want.getBlock().asItem();
            int slot = findItem(player, item);
            if (slot < 0) {
                if (missing == null) missing = item;
                continue;
            }
            Plan plan = planBlock(world, player, pos, want, world.getBlockState(pos), player.getInventory().getStack(slot));
            if (plan == null) continue;
            use(player, im, slot, plan, true);
            placed++;
        }

        if (placed > 0) {
            cooldown = settings().delayTicks;
        } else if (missingBucket != null && settings().fetchBuckets) {
            if (!startFetch(world, player, im, missingBucket)) {
                status(player, "bimbimbambam.msg.printer.no_bucket", missingBucket.getName());
            }
        } else if (missingBucket != null) {
            status(player, "bimbimbambam.msg.printer.missing", missingBucket.getName());
        } else if (missing != null) {
            status(player, "bimbimbambam.msg.printer.missing", missing.getName());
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

    /**
     * Selects the item (pulling it into the printer hotbar slot when it is in the main inventory), sends
     * the plan's rotation, places ({@code block}) or pours, then puts back your rotation and slot.
     */
    private void use(ClientPlayerEntity player, ClientPlayerInteractionManager im, int invSlot, Plan plan, boolean block) {
        var inv = player.getInventory();
        int original = inv.getSelectedSlot();
        int hotbar = invSlot;
        if (invSlot >= 9) {
            hotbar = settings().hotbarSlot - 1;
            // Player screen handler: main inventory slots 9-35 keep their index; SWAP's button is the hotbar slot.
            im.clickSlot(player.playerScreenHandler.syncId, invSlot, hotbar, SlotActionType.SWAP, player);
        }
        inv.setSelectedSlot(hotbar);

        float camYaw = player.getYaw();
        float camPitch = player.getPitch();
        boolean turn = settings().rotate && (plan.yaw() != camYaw || plan.pitch() != camPitch);
        if (turn) sendLook(player, plan.yaw(), plan.pitch());
        player.setYaw(plan.yaw());
        player.setPitch(plan.pitch());
        try {
            // Both sync the selected slot first; the use-item packet also carries this rotation.
            if (block) im.interactBlock(player, Hand.MAIN_HAND, plan.hit());
            else im.interactItem(player, Hand.MAIN_HAND);
            player.swingHand(Hand.MAIN_HAND);
        } finally {
            player.setYaw(camYaw);
            player.setPitch(camPitch);
        }
        if (turn) restoreLook(player);

        if (inv.getSelectedSlot() != original) {
            inv.setSelectedSlot(original);
            ((ClientPlayerInteractionManagerAccessor) im).bimbimbambam$syncSelectedSlot();
        }
        if (hotbar != original) SwapGate.SHARED.record(SwapGate.Source.PRINTER, Util.getMeasuringTimeMs());
    }

    /** Hotbar first, then the main inventory; -1 when absent. */
    private static int findItem(ClientPlayerEntity player, Item item) {
        if (item == Items.AIR) return -1;
        var inv = player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getStack(i);
            if (!s.isEmpty() && s.isOf(item)) return i;
        }
        return -1;
    }

    private static void sendLook(ClientPlayerEntity player, float yaw, float pitch) {
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(yaw, pitch, player.isOnGround(),
                player.horizontalCollision));
    }

    /** The movement packets only resend a rotation when it changes, so put the server back explicitly. */
    private static void restoreLook(ClientPlayerEntity player) {
        BodyRotation body = BodyRotation.SHARED;
        if (body.active()) sendLook(player, body.yaw(), body.pitch());
        else sendLook(player, player.getYaw(), player.getPitch());
    }

    // ---------------------------------------------------------------- bucket fetch

    /** Opens the nearest untried chest, barrel or shulker box in reach. False when there is none. */
    private boolean startFetch(World world, ClientPlayerEntity player, ClientPlayerInteractionManager im, Item bucket) {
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

        Vec3d center = Vec3d.ofCenter(best);
        Direction side = Direction.getFacing(eye.subtract(center));
        Vec3d hitVec = center.add(side.getOffsetX() * 0.5, side.getOffsetY() * 0.5, side.getOffsetZ() * 0.5);
        float camYaw = player.getYaw();
        float camPitch = player.getPitch();
        float[] look = lookAt(eye, hitVec, camYaw);
        if (settings().rotate) sendLook(player, look[0], look[1]);
        player.setYaw(look[0]);
        player.setPitch(look[1]);
        try {
            im.interactBlock(player, Hand.MAIN_HAND, new BlockHitResult(hitVec, side, best, false));
            player.swingHand(Hand.MAIN_HAND);
        } finally {
            player.setYaw(camYaw);
            player.setPitch(camPitch);
        }
        if (settings().rotate) restoreLook(player);

        fetchPos = best;
        fetchItem = bucket;
        fetchDeadlineMs = now + CONTAINER_TIMEOUT_MS;
        fetchScreenTicks = 0;
        containerRetryAt.put(best, now + CONTAINER_RECHECK_MS);
        return true;
    }

    /** Waits for the container screen, shift-clicks the bucket out, closes it; gives up after a timeout. */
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
                        break;
                    }
                }
                player.closeHandledScreen();
                fetchPos = null;
                fetchItem = null;
                cooldown = 2;
                return;
            }
        }
        if (Util.getMeasuringTimeMs() > fetchDeadlineMs) {
            fetchPos = null; // didn't open (blocked lid, protected, out of reach): try another next time
            fetchItem = null;
        }
    }

    // ---------------------------------------------------------------- status

    private void status(ClientPlayerEntity player, String key, Object... args) {
        long now = Util.getMeasuringTimeMs();
        if (now - lastStatusMs < STATUS_INTERVAL_MS) return;
        lastStatusMs = now;
        player.sendMessage(Text.translatable(key, args), true);
    }
}
