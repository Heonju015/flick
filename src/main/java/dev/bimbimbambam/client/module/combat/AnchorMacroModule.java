package dev.bimbimbambam.client.module.combat;

import dev.bimbimbambam.client.module.Category;
import java.util.List;

import dev.bimbimbambam.client.AnchorMacroSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.mixin.ClientPlayerInteractionManagerAccessor;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * Anchor Macro. When you place a respawn anchor: select hotbar glowstone and charge it once →
 * (Safe Anchor on: glowstone block on the anchor's side facing you) → select a hotbar totem and use the
 * anchor, which blows it up outside the Nether. Each click turns your body and head to it
 * ({@link SilentLook}); the camera stays.
 *
 * <p>No step waits for the server: it handles the packets in the order they were sent, so the charge
 * lands before the totem click. INSTANT sends everything right after your placement packet, in the
 * same tick (the client has already predicted the anchor); TICK sends one step per tick.
 *
 * <p>Vanilla limits: sneaking with an item in hand skips the anchor's use, so nothing runs while you
 * sneak. In the Nether the totem click sets your spawn instead. The shield is one block at anchor
 * level: it stops only the explosion rays that pass through it. Charge 1 = power 5 explosion.
 * online: any detection = account ban, use an alt.
 */
public final class AnchorMacroModule extends SimpleModule<AnchorMacroSettings> {
    private static final int FIND_WINDOW = 10;

    private static AnchorMacroModule instance;

    private enum Step { IDLE, FIND, CHARGE, SHIELD, EXPLODE }

    private final SafeAnchorModule safe;
    private Step step = Step.IDLE;
    private BlockPos placedA, placedB, anchor;
    private boolean placing, running;
    private int timer, wait, returnSlot = -1;

    public AnchorMacroModule(ModSettings root, SettingsStore store, SafeAnchorModule safe) {
        super(root, store, "anchormacro", Category.COMBAT, s -> s.anchormacro, KeySlot.ANCHORMACRO_TOGGLE);
        this.safe = safe;
        instance = this;
    }

    @Override
    protected List<Opt> rows() {
        return List.of(
                new Opt.Choice<>(key("speed"), key("speed.desc"), AnchorMacroSettings.Speed.values(),
                        () -> settings().speed, v -> settings().speed = v),
                new Opt.Slider(key("step_delay"), key("step_delay.desc"), 0, 10, 1, "%.0ft",
                        () -> settings().stepDelay, v -> settings().stepDelay = (int) v),
                new Opt.Toggle(key("switch_back"), key("switch_back.desc"),
                        () -> settings().switchBack, v -> settings().switchBack = v));
    }

    @Override
    protected void onDisable(MinecraftClient client) {
        reset();
    }

    @Override
    public void cancel(MinecraftClient client) {
        reset();
    }

    // ---------------------------------------------------------------- placement hooks

    /** interactBlock HEAD: remember where a held anchor may land (clicked block or the one beside it). */
    public static void onInteractBlock(ClientPlayerEntity player, Hand hand, BlockHitResult hit) {
        AnchorMacroModule m = instance;
        if (m == null || m.running || !m.settings().enabled || m.step != Step.IDLE) return;
        if (!player.getStackInHand(hand).isOf(Items.RESPAWN_ANCHOR)) return;
        m.placedA = hit.getBlockPos().toImmutable();
        m.placedB = hit.getBlockPos().offset(hit.getSide()).toImmutable();
        m.placing = true;
    }

    /** interactBlock RETURN: the placement packet is out and the client has predicted the anchor. */
    public static void afterInteractBlock(ActionResult result) {
        AnchorMacroModule m = instance;
        if (m == null || !m.placing) return;
        m.placing = false;
        MinecraftClient client = MinecraftClient.getInstance();
        if (!result.isAccepted() || client.player == null || client.world == null) {
            m.reset();
            return;
        }
        m.returnSlot = client.player.getInventory().getSelectedSlot();
        m.timer = 0;
        m.step = Step.FIND;
        if (m.settings().speed == AnchorMacroSettings.Speed.INSTANT) m.runAll(client);
    }

    // ---------------------------------------------------------------- steps

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        ClientPlayerEntity player = client.player;
        if (!inGame || !settings().enabled || player == null || client.world == null || client.interactionManager == null
                || player.isSpectator()) {
            reset();
            return;
        }
        if (step == Step.IDLE) return;
        if (wait > 0) {
            wait--;
            return;
        }
        if (settings().speed == AnchorMacroSettings.Speed.INSTANT) runAll(client); // INSTANT that couldn't start yet
        else runStep(client);
    }

    /** Every remaining step now. */
    private void runAll(MinecraftClient client) {
        running = true;
        try {
            for (int guard = 0; guard < 5 && step != Step.IDLE; guard++) {
                Step before = step;
                runStep(client);
                if (step == before) break; // waiting (anchor not there yet, sneaking)
                wait = 0;
            }
        } finally {
            running = false;
        }
    }

    private void runStep(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        PlayerInventory inv = player.getInventory();
        timer++;
        if (step == Step.FIND) {
            BlockPos found = isAnchor(world, placedB) ? placedB : isAnchor(world, placedA) ? placedA : null;
            if (found != null) {
                anchor = found;
                next(Step.CHARGE);
            } else if (timer > FIND_WINDOW) {
                reset();
            }
            return;
        }
        if (!isAnchor(world, anchor)) {
            reset(); // gone (blown, broken)
            return;
        }
        if (step != Step.SHIELD && player.isSneaking()) {
            if (timer > FIND_WINDOW * 2) fail(client, "sneaking");
            return; // sneaking + item skips the anchor's use
        }
        switch (step) {
            case CHARGE -> {
                if (world.getBlockState(anchor).get(RespawnAnchorBlock.CHARGES) == 0) {
                    if (!select(inv, Items.GLOWSTONE)) {
                        fail(client, "no_glowstone");
                        return;
                    }
                    if (!useAnchor(client, player)) return;
                }
                next(safe.isEnabled() ? Step.SHIELD : Step.EXPLODE);
            }
            case SHIELD -> {
                if (placeShield(client, world, player, inv)) next(Step.EXPLODE);
            }
            case EXPLODE -> {
                if (!select(inv, Items.TOTEM_OF_UNDYING)) {
                    fail(client, "no_totem");
                    return;
                }
                if (!useAnchor(client, player)) return;
                if (settings().switchBack) restoreSlot(client);
                reset();
            }
            default -> { }
        }
    }

    /**
     * Glowstone block on the anchor's side facing you, clicked onto a solid neighbour (never the anchor,
     * where glowstone would charge it). True when the spot is covered (already solid or just placed).
     */
    private boolean placeShield(MinecraftClient client, ClientWorld world, ClientPlayerEntity player, PlayerInventory inv) {
        Vec3d c = Vec3d.ofCenter(anchor);
        Direction toward = Direction.getFacing(player.getX() - c.x, 0, player.getZ() - c.z);
        BlockPos pos = anchor.offset(toward);
        if (!world.getBlockState(pos).isReplaceable()) return true; // already covered
        if (!world.getOtherEntities(null, new Box(pos)).isEmpty()) {
            fail(client, "no_shield_spot"); // you (or something) are standing there
            return false;
        }
        Vec3d eye = player.getEyePos();
        double reach = player.getBlockInteractionRange();
        for (Direction d : Direction.values()) {
            BlockPos support = pos.offset(d);
            if (support.equals(anchor)) continue;
            BlockState s = world.getBlockState(support);
            Direction face = d.getOpposite();
            if (s.isReplaceable() || world.getBlockEntity(support) != null
                    || !s.isSideSolidFullSquare(world, support, face)) continue;
            Vec3d hit = Vec3d.ofCenter(support).add(face.getOffsetX() * 0.5, face.getOffsetY() * 0.5, face.getOffsetZ() * 0.5);
            if (hit.squaredDistanceTo(eye) > reach * reach) continue;
            if (!select(inv, Items.GLOWSTONE)) {
                fail(client, "no_glowstone");
                return false;
            }
            SilentLook.at(player, hit);
            client.interactionManager.interactBlock(player, Hand.MAIN_HAND, new BlockHitResult(hit, face, support, false));
            player.swingHand(Hand.MAIN_HAND);
            return true;
        }
        fail(client, "no_shield_spot");
        return false;
    }

    /** Right-click the anchor on the face toward you with the main hand. False if out of reach. */
    private boolean useAnchor(MinecraftClient client, ClientPlayerEntity player) {
        Vec3d eye = player.getEyePos();
        Vec3d c = Vec3d.ofCenter(anchor);
        Direction face = Direction.getFacing(eye.x - c.x, eye.y - c.y, eye.z - c.z);
        Vec3d hit = c.add(face.getOffsetX() * 0.5, face.getOffsetY() * 0.5, face.getOffsetZ() * 0.5);
        double reach = player.getBlockInteractionRange();
        if (hit.squaredDistanceTo(eye) > reach * reach) {
            fail(client, "out_of_reach");
            return false;
        }
        SilentLook.at(player, hit);
        client.interactionManager.interactBlock(player, Hand.MAIN_HAND, new BlockHitResult(hit, face, anchor, false));
        player.swingHand(Hand.MAIN_HAND);
        return true;
    }

    /** Select a hotbar stack of {@code item} (interactBlock syncs the slot). */
    private static boolean select(PlayerInventory inv, Item item) {
        if (inv.getSelectedStack().isOf(item)) return true;
        for (int i = 0; i < PlayerInventory.HOTBAR_SIZE; i++) {
            if (inv.getStack(i).isOf(item)) {
                inv.setSelectedSlot(i);
                return true;
            }
        }
        return false;
    }

    private static boolean isAnchor(ClientWorld world, BlockPos pos) {
        return pos != null && world.getBlockState(pos).isOf(Blocks.RESPAWN_ANCHOR);
    }

    private void next(Step s) {
        step = s;
        timer = 0;
        wait = settings().speed == AnchorMacroSettings.Speed.TICK ? settings().stepDelay : 0;
    }

    private void fail(MinecraftClient client, String reason) {
        if (client.player != null) {
            client.player.sendMessage(Text.translatable("bimbimbambam.msg.anchormacro." + reason), true);
        }
        restoreSlot(client);
        reset();
    }

    private void restoreSlot(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (returnSlot >= 0 && player != null && client.interactionManager != null
                && player.getInventory().getSelectedSlot() != returnSlot) {
            player.getInventory().setSelectedSlot(returnSlot);
            ((ClientPlayerInteractionManagerAccessor) client.interactionManager).bimbimbambam$syncSelectedSlot();
        }
        returnSlot = -1;
    }

    private void reset() {
        step = Step.IDLE;
        anchor = placedA = placedB = null;
        placing = false;
        timer = wait = 0;
        returnSlot = -1;
    }
}
