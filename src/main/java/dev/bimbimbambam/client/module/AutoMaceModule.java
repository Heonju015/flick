package dev.bimbimbambam.client.module;

import java.util.concurrent.ThreadLocalRandom;

import dev.bimbimbambam.client.AutoMaceSettings;
import dev.bimbimbambam.client.KeyEdge;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.MaceSelection;
import dev.bimbimbambam.client.MaceType;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.Rotations;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.AutoMaceSettingsScreen;
import net.minecraft.client.MinecraftClient;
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
 */
public final class AutoMaceModule implements Module {
    /** Chest armor slot index in the player screen handler (0 craft-out, 1-4 craft, 5-8 armor). */
    private static final int CHEST_SLOT = 6;

    private final ModSettings root;
    private final SettingsStore store;
    private final KeyEdge typeEdge = new KeyEdge();

    /** True once we have swung a smash this fall; reset on landing so we don't spam per tick. */
    private boolean attackedThisFall;
    /** Non-smash cooldown: ticks the attack has been fully charged. */
    private int fullTicks;

    // Stun Slam 2-tick sequence.
    private int stunStage;
    private PlayerEntity stunTarget;
    private int stunReturnSlot;

    // Auto Unequip Elytra: the hotbar slot the Elytra was parked in after a swap, or -1.
    private int elytraParkedSlot = -1;

    public AutoMaceModule(ModSettings root, SettingsStore store) {
        this.root = root;
        this.store = store;
    }

    private AutoMaceSettings settings() {
        return root.automace;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.automace");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.automace.desc");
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
        return KeySlot.AUTOMACE_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new AutoMaceSettingsScreen(parent, root, store);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        // Edge is updated even when not in game so a key held across a screen close isn't a fresh press.
        boolean cycle = typeEdge.update(isDown(client, settings().maceTypeKey));

        ClientPlayerEntity player = client.player;
        ClientWorld world = client.world;
        ClientPlayerInteractionManager im = client.interactionManager;
        if (!inGame || !settings().enabled || player == null || world == null || im == null) {
            resetSequence();
            return;
        }

        if (cycle && settings().selection == MaceSelection.MANUAL) {
            settings().maceType = settings().maceType.next();
            store.save(root);
            player.sendMessage(Text.translatable(settings().maceType.translationKey()), true);
        }

        PlayerInventory inv = player.getInventory();

        // Continue an in-flight stun slam: swap back to a mace and land the follow-up hit.
        if (stunStage == 1) {
            finishStunSlam(player, im, inv);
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

        PlayerEntity target = findTarget(client, player);

        // Auto Unequip Elytra: cancel the glide into a fall when a mace target sits below us.
        if (gliding) {
            if (settings().autoUnequipElytra && target != null && target.getY() < player.getY()) {
                tryUnequipElytra(player, im, inv);
            }
            return; // still gliding: no smash this tick
        }

        if (target == null) return;

        // fallDistance > 1.5 && !isGliding(), and only on the way down: on the ascent after a bounce the
        // client's fallDistance can still read high while the server already reset it.
        boolean smash = vy < 0.0 && MaceItem.shouldDealAdditionalDamage(player);
        boolean allowSwap = smash || !settings().smashOnly;
        int maceSlot = ensureMace(world, inv, target, allowSwap);
        boolean holdingMace = inv.getStack(inv.getSelectedSlot()).getItem() == Items.MACE;
        if (settings().smashOnly && !smash) return;
        if (!holdingMace && maceSlot < 0) return; // no mace available

        boolean reach = inReach(player, target);
        if (!reach) {
            // Out of reach but falling toward it: hold the aim when the user wants a visible lock.
            if (settings().aim && !settings().silentAim) aimAt(player, target);
            return;
        }

        if (!settings().attack) {
            if (settings().aim && !settings().silentAim) aimAt(player, target);
            return;
        }

        if (!attackReady(player, smash)) {
            if (settings().aim && !settings().silentAim) aimAt(player, target);
            return;
        }

        // Stun Slam: axe first on a shielded player, mace next tick.
        if (settings().stunSlam && target.isBlocking() && rollStunSlam()) {
            int axe = axeSlot(inv);
            if (axe >= 0) {
                startStunSlam(player, im, inv, target, axe);
                return;
            }
        }

        smashAttack(player, im, target, smash);
    }

    @Override
    public void cancel(MinecraftClient client) {
        resetSequence();
    }

    private void resetSequence() {
        stunStage = 0;
        stunTarget = null;
        fullTicks = 0;
    }

    // ---------------------------------------------------------------- targeting

    /** Nearest valid player within the horizontal aim range. */
    private PlayerEntity findTarget(MinecraftClient client, ClientPlayerEntity self) {
        double range = settings().aimRange;
        double bestSq = range * range;
        PlayerEntity best = null;
        for (PlayerEntity p : client.world.getPlayers()) {
            if (p == self || p.isRemoved() || !p.isAlive() || p.isSpectator()) continue;
            if (settings().ignoreTeammates && self.isTeammate(p)) continue;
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

    private static boolean inReach(ClientPlayerEntity player, PlayerEntity target) {
        double range = player.getEntityInteractionRange();
        Vec3d eye = player.getEyePos();
        return target.getBoundingBox().squaredMagnitude(eye) <= range * range;
    }

    // ---------------------------------------------------------------- aim / attack

    private void smashAttack(ClientPlayerEntity player, ClientPlayerInteractionManager im, PlayerEntity target,
                             boolean smash) {
        float yaw = player.getYaw();
        float pitch = player.getPitch();
        if (settings().aim) aimAt(player, target);

        im.attackEntity(player, target);
        player.swingHand(Hand.MAIN_HAND);
        if (smash) attackedThisFall = true;

        // Silent: snap the view back the same tick (brief server-side flick). Otherwise keep the lock.
        if (settings().aim && settings().silentAim) {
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

    /**
     * Ensures a mace is selected, picking the best hotbar mace for the current {@link MaceSelection}.
     * @return the chosen hotbar slot, or -1 when no mace is available
     */
    private int ensureMace(ClientWorld world, PlayerInventory inv, PlayerEntity target, boolean allowSwap) {
        int selected = inv.getSelectedSlot();
        int best = pickMaceSlot(world, inv, target);
        if (best < 0) {
            return inv.getStack(selected).getItem() == Items.MACE ? selected : -1;
        }
        if (best != selected && allowSwap) {
            inv.setSelectedSlot(best); // the client's own tick syncs the hotbar packet to the server
        }
        return best;
    }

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

    private void startStunSlam(ClientPlayerEntity player, ClientPlayerInteractionManager im, PlayerInventory inv,
                               PlayerEntity target, int axe) {
        stunReturnSlot = inv.getSelectedSlot();
        inv.setSelectedSlot(axe);
        if (settings().aim) aimAt(player, target);
        im.attackEntity(player, target);
        player.swingHand(Hand.MAIN_HAND);
        stunTarget = target;
        stunStage = 1;
    }

    private void finishStunSlam(ClientPlayerEntity player, ClientPlayerInteractionManager im, PlayerInventory inv) {
        int mace = pickMaceSlot(player.getEntityWorld() instanceof ClientWorld w ? w : null, inv, stunTarget);
        inv.setSelectedSlot(mace >= 0 ? mace : stunReturnSlot);
        if (stunTarget != null && !stunTarget.isRemoved() && stunTarget.isAlive() && inReach(player, stunTarget)) {
            if (settings().aim) aimAt(player, stunTarget);
            im.attackEntity(player, stunTarget);
            player.swingHand(Hand.MAIN_HAND);
            attackedThisFall = true;
        }
        stunStage = 0;
        stunTarget = null;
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
}
