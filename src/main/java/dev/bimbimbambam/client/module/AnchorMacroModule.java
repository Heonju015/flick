package dev.bimbimbambam.client.module;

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
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * Anchor Macro. When a respawn anchor you placed shows up, one step per tick (plus the step delay):
 * select hotbar glowstone and charge it once → wait for the server's charge → (Safe Anchor on: place
 * a glowstone block on the anchor's side facing you) → select a hotbar totem and use the anchor, which
 * blows it up outside the Nether. Each click turns your body and head to it ({@link SilentLook}); the
 * camera stays.
 *
 * <p>Vanilla limits: sneaking with an item in hand skips the anchor's use, so the macro waits while you
 * sneak. In the Nether the totem click sets your spawn instead of exploding. The shield is one block at
 * anchor level: it stops only the explosion rays that pass through it. Charge 1 = power 5 explosion.
 * online: any detection = account ban, use an alt.
 */
public final class AnchorMacroModule extends SimpleModule<AnchorMacroSettings> {
    private static final int PLACE_WINDOW = 10;
    private static final int WAIT_TIMEOUT = 20;

    private static AnchorMacroModule instance;

    private enum Step { IDLE, CHARGE, WAIT_CHARGE, SHIELD, EXPLODE }

    private final SafeAnchorModule safe;
    private Step step = Step.IDLE;
    private BlockPos placedA, placedB, anchor, shield;
    private int placedAge = Integer.MAX_VALUE, timer, wait, returnSlot = -1;

    public AnchorMacroModule(ModSettings root, SettingsStore store, SafeAnchorModule safe) {
        super(root, store, "anchormacro", Category.COMBAT, s -> s.anchormacro, KeySlot.ANCHORMACRO_TOGGLE);
        this.safe = safe;
        instance = this;
    }

    @Override
    protected List<Opt> options() {
        return List.of(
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

    /** From interactBlock HEAD: remember where a held anchor may land (clicked block or the one beside it). */
    public static void onInteractBlock(ClientPlayerEntity player, Hand hand, BlockHitResult hit) {
        AnchorMacroModule m = instance;
        if (m == null || !m.settings().enabled || m.step != Step.IDLE) return;
        if (!player.getStackInHand(hand).isOf(Items.RESPAWN_ANCHOR)) return;
        m.placedA = hit.getBlockPos().toImmutable();
        m.placedB = hit.getBlockPos().offset(hit.getSide()).toImmutable();
        m.placedAge = 0;
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        if (!inGame || !settings().enabled || player == null || world == null || client.interactionManager == null
                || player.isSpectator()) {
            reset();
            return;
        }
        if (step == Step.IDLE) {
            if (placedAge > PLACE_WINDOW) return;
            placedAge++;
            BlockPos found = uncharged(world, placedB) ? placedB : uncharged(world, placedA) ? placedA : null;
            if (found == null) return;
            anchor = found;
            placedAge = Integer.MAX_VALUE;
            returnSlot = player.getInventory().getSelectedSlot();
            go(Step.CHARGE);
            return;
        }
        if (wait > 0) {
            wait--;
            return;
        }
        timer++;
        BlockState state = world.getBlockState(anchor);
        if (!state.isOf(Blocks.RESPAWN_ANCHOR)) {
            reset(); // gone (blown, broken): done
            return;
        }
        if (step != Step.WAIT_CHARGE && step != Step.SHIELD && player.isSneaking()) {
            if (timer > WAIT_TIMEOUT) fail(client, "sneaking");
            return; // sneaking + item skips the anchor's use
        }
        PlayerInventory inv = player.getInventory();
        switch (step) {
            case CHARGE -> {
                if (state.get(RespawnAnchorBlock.CHARGES) > 0) {
                    afterCharge();
                    return;
                }
                if (!select(client, inv, Items.GLOWSTONE)) {
                    fail(client, "no_glowstone");
                    return;
                }
                if (!useAnchor(client, player)) return;
                go(Step.WAIT_CHARGE);
            }
            case WAIT_CHARGE -> {
                if (state.get(RespawnAnchorBlock.CHARGES) > 0) afterCharge();
                else if (timer > WAIT_TIMEOUT) fail(client, "charge_failed");
            }
            case SHIELD -> {
                if (shield != null && !world.getBlockState(shield).isReplaceable()) {
                    go(Step.EXPLODE); // shield (or something solid) is there
                    return;
                }
                if (timer > WAIT_TIMEOUT) {
                    fail(client, "shield_failed");
                    return;
                }
                if (shield == null) placeShield(client, world, player, inv); // else: waiting for it to appear
            }
            case EXPLODE -> {
                if (!select(client, inv, Items.TOTEM_OF_UNDYING)) {
                    fail(client, "no_totem");
                    return;
                }
                if (!useAnchor(client, player)) return;
                if (settings().switchBack) restoreSlot(client);
                returnSlot = -1;
                reset();
            }
            default -> { }
        }
    }

    private void afterCharge() {
        go(safe.isEnabled() ? Step.SHIELD : Step.EXPLODE);
        shield = null;
    }

    /** Glowstone block on the anchor's side facing you, clicked onto a solid neighbour (never the anchor). */
    private void placeShield(MinecraftClient client, ClientWorld world, ClientPlayerEntity player, PlayerInventory inv) {
        Vec3d c = Vec3d.ofCenter(anchor);
        Direction toward = Direction.getFacing(player.getX() - c.x, 0, player.getZ() - c.z);
        BlockPos pos = anchor.offset(toward);
        if (!world.getBlockState(pos).isReplaceable() || !world.getOtherEntities(null, new Box(pos)).isEmpty()) {
            fail(client, "no_shield_spot"); // you (or something) are standing there
            return;
        }
        Vec3d eye = player.getEyePos();
        double reach = player.getBlockInteractionRange();
        for (Direction d : Direction.values()) {
            BlockPos support = pos.offset(d);
            if (support.equals(anchor)) continue; // glowstone on the anchor would charge it
            BlockState s = world.getBlockState(support);
            Direction face = d.getOpposite();
            if (s.isReplaceable() || world.getBlockEntity(support) != null
                    || !s.isSideSolidFullSquare(world, support, face)) continue;
            Vec3d hit = Vec3d.ofCenter(support).add(face.getOffsetX() * 0.5, face.getOffsetY() * 0.5, face.getOffsetZ() * 0.5);
            if (hit.squaredDistanceTo(eye) > reach * reach) continue;
            if (!select(client, inv, Items.GLOWSTONE)) {
                fail(client, "no_glowstone");
                return;
            }
            SilentLook.at(player, hit);
            client.interactionManager.interactBlock(player, Hand.MAIN_HAND, new BlockHitResult(hit, face, support, false));
            player.swingHand(Hand.MAIN_HAND);
            shield = pos;
            return;
        }
        fail(client, "no_shield_spot");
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
    private static boolean select(MinecraftClient client, PlayerInventory inv, Item item) {
        if (inv.getSelectedStack().isOf(item)) return true;
        for (int i = 0; i < PlayerInventory.HOTBAR_SIZE; i++) {
            if (inv.getStack(i).isOf(item)) {
                inv.setSelectedSlot(i);
                return true;
            }
        }
        return false;
    }

    private static boolean uncharged(ClientWorld world, BlockPos pos) {
        if (pos == null) return false;
        BlockState s = world.getBlockState(pos);
        return s.isOf(Blocks.RESPAWN_ANCHOR) && s.get(RespawnAnchorBlock.CHARGES) == 0;
    }

    private void go(Step next) {
        step = next;
        timer = 0;
        wait = settings().stepDelay;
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
        anchor = shield = placedA = placedB = null;
        placedAge = Integer.MAX_VALUE;
        timer = wait = 0;
        returnSlot = -1;
    }
}
