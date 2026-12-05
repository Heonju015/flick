package dev.bimbimbambam.client.module.combat;

import java.util.List;
import dev.bimbimbambam.client.module.option.Option;
import dev.bimbimbambam.client.module.ConfigModule;
import dev.bimbimbambam.client.module.Category;
import java.util.concurrent.ThreadLocalRandom;

import dev.bimbimbambam.client.AutoMaceSettings;
import dev.bimbimbambam.client.BodyRotation;
import dev.bimbimbambam.client.KeyEdge;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.MaceSelection;
import dev.bimbimbambam.client.MaceType;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.Rotations;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.StunSlamRule;
import dev.bimbimbambam.client.SwapGate;
import dev.bimbimbambam.client.mixin.ClientPlayerInteractionManagerAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.AttackRangeComponent;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.AxeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.MaceItem;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Util;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * AutoMace: while you are falling, aim at the nearest valid player, swap to an appropriate mace and
 * land a smash attack. The smash check and bonus come from vanilla {@link MaceItem}, so the heavy
 * hit is a real mace smash, not a client-side fake — but whether the server accepts the rotation,
 * the slot swap and the attack is up to that server's anticheat.
 *
 * <p>account-risk: on an anticheat server any of this can flag; use an alt.
 *
 * <p>Driven from START_CLIENT_TICK so a rotation set here goes out with the player's own
 * movement packet later in the same tick, the same order a manual hit produces.
 *
 * <p>The mace is never held while falling: each hit swaps to it and attacks ({@code attackEntity} sends
 * the slot change before the attack packet), keeps the mace in hand for a random
 * {@link #MIN_HOLD_MS}..{@link #MAX_HOLD_MS} ms so the swap is visible, then selects and syncs the slot
 * you had before.
 *
 * <p>Smooth aim: the camera never moves. Each tick the body/head rotation ({@link BodyRotation}) turns
 * toward the target at a capped, eased speed; the movement packets carry it, so the server and other
 * players see the body and head turn, and your third-person model follows it. A hit (axe or mace) waits
 * until the rotation already sent to the server points at the target's hitbox; afterwards it turns back
 * to the camera and hands over.
 */
public final class AutoMaceModule extends ConfigModule<AutoMaceSettings> {
    /** Chest armor slot index in the player screen handler (0 craft-out, 1-4 craft, 5-8 armor). */
    private static final int CHEST_SLOT = 6;
    public static final long MIN_HOLD_MS = 100;
    public static final long MAX_HOLD_MS = 200;

    /** Slot to return to after the hold, or -1 when no return is pending. */
    private int pendingReturn = -1;
    /** Slot being held (mace); a manual slot change cancels the return. */
    private int heldSlot = -1;
    private long returnAtMs;

    private final KeyEdge typeEdge = new KeyEdge();

    /** True once we have swung a smash this fall; reset on landing so we don't spam per tick. */
    private boolean attackedThisFall;
    /** Non-smash cooldown: ticks the attack has been fully charged. */
    private int fullTicks;

    // Stun Slam 2-tick sequence: tick 1 axe on the shield, tick 2 mace, then back to the original slot.
    private int stunStage;
    private PlayerEntity stunTarget;
    /** Slot held before the stun slam started; restored after the mace hit. */
    private int stunReturnSlot = -1;

    // Auto Unequip Elytra: the hotbar slot the Elytra was parked in after a swap, or -1.
    private int elytraParkedSlot = -1;

    /** Player the body/head turns toward this tick while smooth aim is on; null when idle. */
    private PlayerEntity smoothTarget;

    public AutoMaceModule(ModSettings root, SettingsStore store) {
        super("automace", Category.COMBAT, root, store, s -> s.automace, c -> List.of(
                Option.key(KeySlot.AUTOMACE_TOGGLE),
                Option.bool("bimbimbambam.gui.automace.aim", () -> c.aim, v -> c.aim = v),
                Option.bool("bimbimbambam.gui.automace.silent", () -> c.silentAim, v -> c.silentAim = v),
                Option.bool("bimbimbambam.gui.automace.smooth", () -> c.smoothAim, v -> c.smoothAim = v),
                Option.integer("bimbimbambam.gui.automace.speed", AutoMaceSettings.MIN_AIM_SPEED,
                        AutoMaceSettings.MAX_AIM_SPEED, AutoMaceSettings.AIM_SPEED_STEP,
                        "bimbimbambam.gui.automace.speed.value", () -> c.aimSpeed, v -> c.aimSpeed = v),
                Option.decimal("bimbimbambam.gui.automace.aimrange", AutoMaceSettings.MIN_AIM_RANGE,
                        AutoMaceSettings.MAX_AIM_RANGE, AutoMaceSettings.AIM_RANGE_STEP, "%.1f",
                        "bimbimbambam.gui.automace.aimrange.value", () -> c.aimRange, v -> c.aimRange = v),
                Option.bool("bimbimbambam.gui.automace.attack", () -> c.attack, v -> c.attack = v),
                Option.integer("bimbimbambam.gui.automace.delay", AutoMaceSettings.MIN_EXTRA_DELAY,
                        AutoMaceSettings.MAX_EXTRA_DELAY, 1, "bimbimbambam.gui.automace.delay.value",
                        () -> c.extraDelayTicks, v -> c.extraDelayTicks = v),
                Option.bool("bimbimbambam.gui.automace.smashonly", () -> c.smashOnly, v -> c.smashOnly = v),
                Option.choice("bimbimbambam.gui.automace.selection", MaceSelection.values(), () -> c.selection,
                        v -> c.selection = v, MaceSelection::translationKey),
                Option.choice("bimbimbambam.gui.automace.type", MaceType.values(), () -> c.maceType,
                        v -> c.maceType = v, MaceType::translationKey),
                Option.key(KeySlot.AUTOMACE_TYPE),
                Option.bool("bimbimbambam.gui.automace.stunslam", () -> c.stunSlam, v -> c.stunSlam = v),
                Option.bool("bimbimbambam.gui.stunslam.only", () -> c.stunSlamOnly, v -> c.stunSlamOnly = v),
                Option.integer("bimbimbambam.gui.automace.chance", 0, 100, 5, "bimbimbambam.gui.automace.chance.value",
                        () -> c.stunSlamChance, v -> c.stunSlamChance = v),
                Option.bool("bimbimbambam.gui.automace.elytra", () -> c.autoUnequipElytra,
                        v -> c.autoUnequipElytra = v),
                Option.bool("bimbimbambam.gui.automace.reequip", () -> c.reEquipElytra, v -> c.reEquipElytra = v),
                Option.bool("bimbimbambam.gui.automace.teammates", () -> c.ignoreTeammates,
                        v -> c.ignoreTeammates = v)));
    }

    private AutoMaceSettings settings() {
        return config();
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        smoothTarget = null; // re-chosen below while there is someone to look at
        // Hits below are checked against the rotation sent last tick; the step for this tick comes after.
        tickCombat(client, inGame);
        updateBody(client.player);
    }

    private void tickCombat(MinecraftClient client, boolean inGame) {
        // Edge is updated even when not in game so a key held across a screen close isn't a fresh press.
        boolean cycle = typeEdge.update(isDown(client, settings().maceTypeKey));

        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        ClientPlayerInteractionManager im = client.interactionManager;
        if (!inGame || !settings().enabled || player == null || world == null || im == null) {
            if (player != null && im != null) {
                restoreStunSlot(player.getInventory(), im);
                returnNow(player.getInventory(), im);
            }
            resetSequence();
            return;
        }

        if (cycle && settings().selection == MaceSelection.MANUAL) {
            settings().maceType = settings().maceType.next();
            store.save(root);
            player.sendMessage(Text.translatable(settings().maceType.translationKey()), true);
        }

        PlayerInventory inv = player.getInventory();
        if (pendingReturn >= 0 && Util.getMeasuringTimeMs() >= returnAtMs) returnNow(inv, im);

        // Continue an in-flight stun slam: swap back to a mace and land the follow-up hit.
        if (stunStage == 1) {
            if (stunTarget != null) track(player, stunTarget);
            if (swapAllowed()) finishStunSlam(player, im, inv); // else hold the axe until the gap passes
            return;
        }

        boolean onGround = player.isOnGround();
        if (onGround) {
            attackedThisFall = false;
            maybeReEquipElytra(player, im, inv); // landed with the chestplate still on: nothing to do here
            return;
        }

        boolean gliding = player.isGliding();
        double vy = player.getVelocity().y;

        // A Wind Burst bounce sends us back up without touching the ground: arm the next smash.
        if (vy > 0.0) attackedThisFall = false;

        // Re-equip the Elytra once a mace bounce sends us back up.
        if (settings().autoUnequipElytra && settings().reEquipElytra && vy > 0.0) {
            maybeReEquipElytra(player, im, inv);
        }

        boolean stunOnly = settings().stunSlam && settings().stunSlamOnly;
        PlayerEntity nearest = findTarget(client, player, false);
        // Only stun slam: players without a raised shield are not targets at all (no aim, no hit).
        PlayerEntity target = stunOnly ? findTarget(client, player, true) : nearest;

        // Auto Unequip Elytra: cancel the glide into a fall when a player sits below us.
        if (gliding) {
            if (settings().autoUnequipElytra && nearest != null && nearest.getY() < player.getY()) {
                tryUnequipElytra(player, im, inv);
            }
            return; // still gliding: no smash this tick
        }

        if (target == null) return;

        // fallDistance > 1.5 && !isGliding(), and only on the way down: on the ascent after a bounce the
        // client's fallDistance can still read high while the server already reset it.
        boolean smash = vy < 0.0 && MaceItem.shouldDealAdditionalDamage(player);
        if (settings().smashOnly && !smash) return;
        int maceSlot = pickMaceSlot(world, inv, target); // selected only for the hit itself
        if (maceSlot < 0) return; // no mace in the hotbar

        boolean reach = inReach(player, target);
        if (!reach) {
            // Out of reach but falling toward it: hold the aim when the user wants a visible lock.
            track(player, target);
            return;
        }

        if (!settings().attack) {
            track(player, target);
            return;
        }

        boolean shieldRaised = target.isBlocking();
        int axe = settings().stunSlam ? axeSlot(inv) : -1;
        // Checked before attackReady/swapAllowed: those advance the cooldown counter and record a swap.
        if (StunSlamRule.skipsHit(settings().stunSlam, settings().stunSlamOnly, shieldRaised, axe >= 0)) {
            track(player, target);
            return;
        }

        // Smooth aim: no hit until the crosshair has reached the target (checked before the cooldown and
        // swap gate, which count and record).
        if (smoothAim() && !crosshairOn(player, target)) {
            track(player, target);
            return;
        }

        if (!attackReady(player, smash) || !swapAllowed()) {
            track(player, target);
            return;
        }

        // Stun Slam: axe first on a shielded player, mace next tick.
        if (StunSlamRule.stunSlams(settings().stunSlam, settings().stunSlamOnly, shieldRaised, axe >= 0, this::rollStunSlam)) {
            startStunSlam(player, im, inv, target, axe);
            return;
        }

        smashAttack(player, im, inv, target, maceSlot, smash);
    }

    @Override
    public void cancel(MinecraftClient client) {
        if (client.player != null && client.interactionManager != null) {
            restoreStunSlot(client.player.getInventory(), client.interactionManager);
            returnNow(client.player.getInventory(), client.interactionManager);
        }
        resetSequence();
    }

    /** Advances the body/head rotation one tick: toward {@link #smoothTarget}, or back to the camera. */
    private void updateBody(ClientPlayerEntity player) {
        BodyRotation body = BodyRotation.SHARED;
        if (player == null || player.isRemoved()) {
            body.reset();
            return;
        }
        PlayerEntity target = smoothTarget;
        if (target != null && (target.isRemoved() || !target.isAlive())) target = null;
        float goalYaw = 0f, goalPitch = 0f;
        if (target != null) {
            Vec3d eye = player.getEyePos();
            Vec3d c = target.getBoundingBox().getCenter();
            double dx = c.x - eye.x;
            double dz = c.z - eye.z;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            // Directly above/below: yaw is undefined, keep the current one and only fix pitch.
            goalYaw = horiz < 1.0e-4 ? (body.active() ? body.yaw() : player.getYaw())
                    : Rotations.yawToward(eye.x, eye.z, c.x, c.z);
            goalPitch = (float) -Math.toDegrees(Math.atan2(c.y - eye.y, horiz));
        }
        body.tick(player.getYaw(), player.getPitch(), target != null, goalYaw, goalPitch, settings().aimSpeed);
    }

    private boolean smoothAim() {
        return settings().aim && settings().smoothAim;
    }

    /** Keep looking at {@code target}: smooth aim turns the body/head toward it; otherwise a visible camera snap. */
    private void track(ClientPlayerEntity player, PlayerEntity target) {
        if (smoothAim()) smoothTarget = target;
        else if (settings().aim && !settings().silentAim) aimAt(player, target);
    }

    /** True when the rotation the server has (body/head, else camera), within reach, hits the target's hitbox. */
    private boolean crosshairOn(ClientPlayerEntity player, PlayerEntity target) {
        Vec3d eye = player.getEyePos();
        Box box = target.getBoundingBox().expand(target.getTargetingMargin() + hitboxMargin(player));
        if (box.contains(eye)) return true;
        BodyRotation body = BodyRotation.SHARED;
        Vec3d look = body.active() ? Vec3d.fromPolar(body.pitch(), body.yaw()) : player.getRotationVec(1.0f);
        Vec3d end = eye.add(look.multiply(reach(player)));
        return box.raycast(eye, end).isPresent();
    }

    /** True when no Spear swap happened within the last 100-200 ms; records this module's swap. */
    private static boolean swapAllowed() {
        long now = Util.getMeasuringTimeMs();
        if (!SwapGate.SHARED.canSwap(SwapGate.Source.AUTOMACE, now)) return false;
        SwapGate.SHARED.record(SwapGate.Source.AUTOMACE, now);
        return true;
    }

    private void resetSequence() {
        stunStage = 0;
        stunTarget = null;
        fullTicks = 0;
    }

    // ---------------------------------------------------------------- targeting

    /** Nearest valid player within the horizontal aim range; with {@code shieldRaised}, only blocking ones. */
    private PlayerEntity findTarget(MinecraftClient client, ClientPlayerEntity self, boolean shieldRaised) {
        double range = settings().aimRange;
        double bestSq = range * range;
        PlayerEntity best = null;
        for (PlayerEntity p : client.world.getPlayers()) {
            if (p == self || p.isRemoved() || !p.isAlive() || p.isSpectator()) continue;
            if (settings().ignoreTeammates && self.isTeammate(p)) continue;
            if (shieldRaised && !p.isBlocking()) continue;
            double dx = p.getX() - self.getX();
            double dz = p.getZ() - self.getZ();
            double horizSq = dx * dx + dz * dz;
            if (horizSq <= bestSq) {
                bestSq = horizSq;
                best = p;
            }
        }
        return best;
    }

    private boolean inReach(ClientPlayerEntity player, PlayerEntity target) {
        double range = reach(player);
        Vec3d eye = player.getEyePos();
        return target.getBoundingBox().expand(hitboxMargin(player)).squaredMagnitude(eye) <= range * range;
    }

    /**
     * Reach for the smash: your entity interaction range, or the attack range of the item you hold
     * when not mid-swap if that is longer (a spear's attack_range component, 4.5 in survival).
     * The mace itself has no attack_range, so without this the swap only fired within 3 blocks.
     * Vanilla servers check the attack against the held mace's range plus a 3.0 margin
     * ({@code canAttackEntityIn(box, 3.0)}), so a 4.5 hit is inside what they accept;
     * an anticheat may still treat >3 as reach.
     */
    private double reach(ClientPlayerEntity player) {
        AttackRangeComponent r = baseRange(player);
        double range = player.getEntityInteractionRange();
        return r == null ? range : Math.max(range, r.getEffectiveMaxRange(player));
    }

    private double hitboxMargin(ClientPlayerEntity player) {
        AttackRangeComponent r = baseRange(player);
        return r == null ? 0.0 : r.hitboxMargin();
    }

    /** attack_range of the item in hand, or of the slot we will return to while the mace is held. */
    private AttackRangeComponent baseRange(ClientPlayerEntity player) {
        PlayerInventory inv = player.getInventory();
        int slot = pendingReturn >= 0 ? pendingReturn : stunReturnSlot >= 0 ? stunReturnSlot : inv.getSelectedSlot();
        return inv.getStack(slot).get(DataComponentTypes.ATTACK_RANGE);
    }

    // ---------------------------------------------------------------- aim / attack

    /** Swap to {@code maceSlot} and hit; the slot held before comes back after the hold. */
    private void smashAttack(ClientPlayerEntity player, ClientPlayerInteractionManager im, PlayerInventory inv,
                             PlayerEntity target, int maceSlot, boolean smash) {
        boolean snap = settings().aim && !smoothAim();
        float yaw = player.getYaw();
        float pitch = player.getPitch();
        if (snap) aimAt(player, target);
        else track(player, target);

        int original = beginSwap(inv);
        inv.setSelectedSlot(maceSlot);
        im.attackEntity(player, target); // syncs the mace slot before the attack packet
        player.swingHand(Hand.MAIN_HAND);
        scheduleReturn(original, maceSlot);
        if (smash) attackedThisFall = true;

        // Silent: snap the view back the same tick (brief server-side flick). Otherwise keep the lock.
        if (snap && settings().silentAim) {
            player.setYaw(yaw);
            player.setPitch(pitch);
        }
    }

    /** Point yaw/pitch at the target's centre. */
    private static void aimAt(ClientPlayerEntity player, PlayerEntity target) {
        Vec3d eye = player.getEyePos();
        Vec3d c = target.getBoundingBox().getCenter();
        double dx = c.x - eye.x;
        double dz = c.z - eye.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        if (horiz < 1.0e-4) return; // directly above/below: leave yaw alone
        float yaw = Rotations.yawToward(eye.x, eye.z, c.x, c.z);
        float pitch = (float) -Math.toDegrees(Math.atan2(c.y - eye.y, horiz));
        player.setYaw(Rotations.nearestEquivalent(player.getYaw(), yaw));
        player.setPitch(Math.max(-89f, Math.min(89f, pitch)));
    }

    /** A real smash bypasses the cooldown and extra delay (vanilla). Non-smash honours both. */
    private boolean attackReady(ClientPlayerEntity player, boolean smash) {
        if (smash) return !attackedThisFall;
        float progress = player.getAttackCooldownProgress(0.0f);
        int extra = settings().extraDelayTicks;
        if (extra <= 0) {
            float perTick = Math.max(1.0e-4f, player.getAttackCooldownProgressPerTick());
            fullTicks = 0;
            return progress >= 1.0f + extra * perTick; // extra < 0 lowers the threshold: hit early
        }
        if (progress < 1.0f) {
            fullTicks = 0;
            return false;
        }
        return ++fullTicks > extra;
    }

    // ---------------------------------------------------------------- mace selection

    private int pickMaceSlot(ClientWorld world, PlayerInventory inv, PlayerEntity target) {
        int best = -1;
        int bestScore = Integer.MIN_VALUE;
        for (int h = 0; h < PlayerInventory.getHotbarSize(); h++) {
            ItemStack stack = inv.getStack(h);
            if (stack.getItem() != Items.MACE) continue;
            int score = scoreMace(world, stack, target);
            if (score > bestScore) {
                bestScore = score;
                best = h;
            }
        }
        return best;
    }

    /** Higher is better. MANUAL ranks by the chosen enchant; AUTO weights by the target's armor. */
    private int scoreMace(ClientWorld world, ItemStack stack, PlayerEntity target) {
        if (settings().selection == MaceSelection.MANUAL) {
            RegistryKey<Enchantment> key = settings().maceType == MaceType.BREACH ? Enchantments.BREACH : Enchantments.DENSITY;
            return enchantLevel(world, stack, key);
        }
        int density = enchantLevel(world, stack, Enchantments.DENSITY);
        int breach = enchantLevel(world, stack, Enchantments.BREACH);
        boolean armored = target != null && target.getArmor() >= AutoMaceSettings.BREACH_ARMOR_THRESHOLD;
        return armored ? breach * 2 + density : density * 2 + breach;
    }

    private static int enchantLevel(ClientWorld world, ItemStack stack, RegistryKey<Enchantment> key) {
        Registry<Enchantment> registry = world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT);
        return registry.getOptionalValue(key)
                .map(enchantment -> EnchantmentHelper.getLevel(registry.getEntry(enchantment), stack))
                .orElse(0);
    }

    private static int axeSlot(PlayerInventory inv) {
        for (int h = 0; h < PlayerInventory.getHotbarSize(); h++) {
            if (inv.getStack(h).getItem() instanceof AxeItem) return h;
        }
        return -1;
    }

    // ---------------------------------------------------------------- stun slam

    private boolean rollStunSlam() {
        int chance = settings().stunSlamChance;
        if (chance >= 100) return true;
        if (chance <= 0) return false;
        return ThreadLocalRandom.current().nextInt(100) < chance;
    }

    /** Tick 1: remember the held slot, swap to the axe and hit the shield (disables it). */
    private void startStunSlam(ClientPlayerEntity player, ClientPlayerInteractionManager im, PlayerInventory inv,
                               PlayerEntity target, int axe) {
        boolean snap = settings().aim && !smoothAim();
        float yaw = player.getYaw();
        float pitch = player.getPitch();
        stunReturnSlot = beginSwap(inv);
        inv.setSelectedSlot(axe);
        if (snap) aimAt(player, target);
        else track(player, target);
        im.attackEntity(player, target); // syncs the axe slot before the attack packet
        player.swingHand(Hand.MAIN_HAND);
        if (snap && settings().silentAim) {
            player.setYaw(yaw);
            player.setPitch(pitch);
        }
        stunTarget = target;
        stunStage = 1;
    }

    /** Tick 2: swap to the mace, hit, then return to the slot held before the axe. */
    private void finishStunSlam(ClientPlayerEntity player, ClientPlayerInteractionManager im, PlayerInventory inv) {
        PlayerEntity target = stunTarget;
        int mace = player.getEntityWorld() instanceof ClientWorld w ? pickMaceSlot(w, inv, target) : -1;
        boolean snap = settings().aim && !smoothAim();
        if (mace >= 0 && target != null && !target.isRemoved() && target.isAlive() && inReach(player, target)
                && (!smoothAim() || crosshairOn(player, target))) {
            float yaw = player.getYaw();
            float pitch = player.getPitch();
            inv.setSelectedSlot(mace);
            if (snap) aimAt(player, target);
            im.attackEntity(player, target); // syncs the mace slot before the attack packet
            player.swingHand(Hand.MAIN_HAND);
            if (snap && settings().silentAim) {
                player.setYaw(yaw);
                player.setPitch(pitch);
            }
            attackedThisFall = true;
        }
        // Hold whatever is in hand now (the mace, or the axe if the follow-up didn't fire), then return.
        if (stunReturnSlot >= 0) scheduleReturn(stunReturnSlot, inv.getSelectedSlot());
        stunReturnSlot = -1;
        stunStage = 0;
        stunTarget = null;
    }

    /**
     * Slot to return to after this swap. A swap made during a pending hold keeps the original slot
     * from before the first swap, and the pending return is superseded.
     */
    private int beginSwap(PlayerInventory inv) {
        int original = pendingReturn >= 0 ? pendingReturn : inv.getSelectedSlot();
        pendingReturn = -1;
        return original;
    }

    private void scheduleReturn(int original, int held) {
        if (original == held) return; // was already holding it: nothing to undo
        pendingReturn = original;
        heldSlot = held;
        returnAtMs = Util.getMeasuringTimeMs() + ThreadLocalRandom.current().nextLong(MIN_HOLD_MS, MAX_HOLD_MS + 1);
    }

    /** Ends a pending hold now: selects the original slot unless the player picked another one. */
    private void returnNow(PlayerInventory inv, ClientPlayerInteractionManager im) {
        if (pendingReturn < 0) return;
        int slot = pendingReturn;
        pendingReturn = -1;
        if (inv.getSelectedSlot() != heldSlot) return; // player switched slots themselves
        swapBack(inv, im, slot);
        SwapGate.SHARED.record(SwapGate.Source.AUTOMACE, Util.getMeasuringTimeMs());
    }

    /** Puts back the slot held before a stun slam, if one is in flight. */
    private void restoreStunSlot(PlayerInventory inv, ClientPlayerInteractionManager im) {
        if (stunReturnSlot < 0) return;
        swapBack(inv, im, stunReturnSlot);
        stunReturnSlot = -1;
    }

    /** Selects {@code slot} again and sends the change now, so it follows the attack in the same tick. */
    private static void swapBack(PlayerInventory inv, ClientPlayerInteractionManager im, int slot) {
        if (inv.getSelectedSlot() == slot) return;
        inv.setSelectedSlot(slot);
        ((ClientPlayerInteractionManagerAccessor) im).bimbimbambam$syncSelectedSlot();
    }

    // ---------------------------------------------------------------- elytra swap (experimental)

    /**
     * Swaps a hotbar chestplate onto the chest slot, which cancels the Elytra glide so the fall can
     * become a smash. The displaced Elytra lands in the chestplate's old hotbar slot.
     */
    // unverified: swap timing and the "target below" trigger need tuning in game; off by default.
    private void tryUnequipElytra(ClientPlayerEntity player, ClientPlayerInteractionManager im, PlayerInventory inv) {
        if (elytraParkedSlot >= 0) return; // a swap is already in effect
        int chestHotbar = chestplateSlot(inv);
        if (chestHotbar < 0) return;
        im.clickSlot(player.playerScreenHandler.syncId, CHEST_SLOT, chestHotbar, SlotActionType.SWAP, player);
        elytraParkedSlot = chestHotbar; // the Elytra now sits here
    }

    private void maybeReEquipElytra(ClientPlayerEntity player, ClientPlayerInteractionManager im, PlayerInventory inv) {
        if (elytraParkedSlot < 0) return;
        ItemStack parked = inv.getStack(elytraParkedSlot);
        if (parked.getItem() == Items.ELYTRA) {
            im.clickSlot(player.playerScreenHandler.syncId, CHEST_SLOT, elytraParkedSlot, SlotActionType.SWAP, player);
        }
        elytraParkedSlot = -1;
    }

    private static int chestplateSlot(PlayerInventory inv) {
        for (int h = 0; h < PlayerInventory.getHotbarSize(); h++) {
            if (isChestplate(inv.getStack(h))) return h;
        }
        return -1;
    }

    private static boolean isChestplate(ItemStack stack) {
        return stack.getItem() == Items.NETHERITE_CHESTPLATE || stack.getItem() == Items.DIAMOND_CHESTPLATE
                || stack.getItem() == Items.IRON_CHESTPLATE || stack.getItem() == Items.GOLDEN_CHESTPLATE
                || stack.getItem() == Items.CHAINMAIL_CHESTPLATE || stack.getItem() == Items.LEATHER_CHESTPLATE;
    }

    private static boolean isDown(MinecraftClient client, int key) {
        return key != ModSettings.UNBOUND && InputUtil.isKeyPressed(client.getWindow(), key);
    }

    @Override
    public KeySlot toggleKey() {
        return KeySlot.AUTOMACE_TOGGLE;
    }

    @Override
    protected void onToggled(boolean enabled) {
        if (!enabled) cancel(MinecraftClient.getInstance());
    }
}
