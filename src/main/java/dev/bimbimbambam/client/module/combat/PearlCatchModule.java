package dev.bimbimbambam.client.module.combat;

import dev.bimbimbambam.client.module.option.Option;
import dev.bimbimbambam.client.module.ConfigModule;
import dev.bimbimbambam.client.module.Category;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import dev.bimbimbambam.client.KeyEdge;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.PearlCatchMode;
import dev.bimbimbambam.client.PearlCatchSettings;
import dev.bimbimbambam.client.PearlCatchSolver;
import dev.bimbimbambam.client.PearlCatchTuner;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.SwapGate;
import dev.bimbimbambam.client.mixin.ClientPlayerInteractionManagerAccessor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.WindChargeEntity;
import net.minecraft.entity.projectile.thrown.EnderPearlEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.Util;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

/**
 * Pearl Catch: on the catch key, throws an ender pearl at the set angle in the facing direction and a wind
 * charge into its path; the pearl lands on the wind charge and teleports you to that point in mid-air.
 * INSTANT sends both throws in the same tick (the server gets them in the same tick, so their timing cannot
 * drift) with the wind charge 4 degrees below the pearl; both items inherit your movement alike, so it works
 * while walking, falling or rising ({@link PearlCatchMode}). FAR sends the wind charge a few ticks later.
 *
 * <p>Each throw first sends a look packet with the throw rotation, then the item use (which also carries the
 * rotation, applied by vanilla 1.21.2+ servers in {@code ServerPlayNetworkHandler.onPlayerInteractItem}).
 * The look packet is what makes it work on servers that ignore the item-use rotation: servers older than
 * 1.21.2 behind ViaVersion (the field does not exist there) and server software or anticheats that use the
 * player's last known rotation instead. Without it both items flew along the camera and missed. A final look
 * packet puts the server back on your camera rotation; your view never moves. The slot you held comes back
 * after the wind charge.
 *
 * <p>Server-authoritative: the projectiles fly and collide on the server. Throw spread (about 1 degree,
 * random on the server) and latency jitter between the two packets can make a catch miss.
 * unverified: whether the wind charge's own hit check can burst on the pearl before the pearl lands on
 * it depends on the two entities' tick order on the server.
 *
 * <p>account-risk: scripted throws with silent aim can flag on an anticheat server; use an alt.
 */
public final class PearlCatchModule extends ConfigModule<PearlCatchSettings> {
    private final KeyEdge catchEdge = new KeyEdge();

    /** Ticks since the pearl went out, or -1 when idle. */
    private int ticksSincePearl = -1;
    private PearlCatchSolver.Plan plan;
    private int returnSlot = -1;

    // Watching a same-tick catch to learn the aim for this server.
    private static final int WATCH_TICKS = 60;
    /** The wind charge box (0.3125 tall) sits on its position; compare the pearl with its centre. */
    private static final double WIND_HALF_HEIGHT = 0.3125 / 2;
    private int watchTicks = -1;
    private final Set<Integer> knownIds = new HashSet<>();
    private Entity pearlSeen, windSeen;
    private Vec3d lastPlayerPos;
    private double closest;
    /** Sum / count of the charge's vertical offset across the pearl's path, pearl age 2-9 (where catches happen). */
    private double offsetSum;
    private int offsetSamples;
    private boolean pearlGone;
    /** Pearl to charge-centre distance on the last tick both were alive. */
    private double lastGap = Double.MAX_VALUE;
    private int goneTicks;
    private String watchServer;
    private float watchDrop;

    public PearlCatchModule(ModSettings root, SettingsStore store) {
        super("pearlcatch", Category.MOVEMENT, root, store, s -> s.pearlcatch, c -> List.of(
                Option.key(KeySlot.PEARLCATCH_TOGGLE),
                Option.key(KeySlot.PEARLCATCH_CATCH),
                Option.choice("bimbimbambam.gui.pearlcatch.mode", PearlCatchMode.values(), () -> c.mode,
                        v -> c.mode = v, PearlCatchMode::translationKey),
                Option.integer("bimbimbambam.gui.pearlcatch.angle", PearlCatchSettings.MIN_ANGLE,
                        PearlCatchSettings.MAX_ANGLE, PearlCatchSettings.ANGLE_STEP,
                        "bimbimbambam.gui.pearlcatch.angle.value", () -> c.angle, v -> c.angle = v),
                Option.integer("bimbimbambam.gui.pearlcatch.distance", PearlCatchSettings.MIN_DISTANCE,
                        PearlCatchSettings.MAX_DISTANCE, 1, "bimbimbambam.gui.pearlcatch.distance.value",
                        () -> c.distance, v -> c.distance = v),
                Option.bool("bimbimbambam.gui.pearlcatch.autotune", () -> c.autoTune, v -> c.autoTune = v),
                Option.note("bimbimbambam.gui.pearlcatch.note", "bimbimbambam.gui.pearlcatch.note.desc")));
    }

    private PearlCatchSettings settings() {
        return config();
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        boolean pressed = catchEdge.update(isDown(client, settings().catchKey));
        ClientPlayerEntity player = client.player;
        ClientPlayerInteractionManager im = client.interactionManager;
        if (!inGame || !settings().enabled || player == null || im == null || client.world == null) {
            cancel(client);
            return;
        }

        if (watchTicks >= 0) watch(player);

        if (ticksSincePearl >= 0) {
            ticksSincePearl++;
            if (ticksSincePearl >= plan.delay()) throwWindCharge(player, im);
            return;
        }
        if (pressed) start(client, player, im);
    }

    @Override
    public void cancel(MinecraftClient client) {
        if (ticksSincePearl >= 0 && client.player != null && client.interactionManager != null) {
            restoreSlot(client.player.getInventory(), client.interactionManager);
        }
        ticksSincePearl = -1;
        plan = null;
        watchTicks = -1;
    }

    // ---------------------------------------------------------------- sequence

    private void start(MinecraftClient client, ClientPlayerEntity player, ClientPlayerInteractionManager im) {
        PlayerInventory inv = player.getInventory();
        int pearl = hotbarSlot(inv, Items.ENDER_PEARL);
        int wind = hotbarSlot(inv, Items.WIND_CHARGE);
        if (pearl < 0 || wind < 0) {
            notice(player, "bimbimbambam.msg.pearlcatch.missing");
            return;
        }
        if (player.getItemCooldownManager().isCoolingDown(inv.getStack(pearl))
                || player.getItemCooldownManager().isCoolingDown(inv.getStack(wind))) {
            notice(player, "bimbimbambam.msg.pearlcatch.cooldown");
            return;
        }
        if (!SwapGate.SHARED.canSwap(SwapGate.Source.PEARLCATCH, Util.getMeasuringTimeMs())) return;

        float yaw = player.getYaw();
        float pitch = -settings().angle;
        double[] eye = vec(player.getEyePos());
        double[] move = movement(player);
        World world = client.world;

        PearlCatchMode mode = settings().mode;
        if (mode != PearlCatchMode.FAR) {
            if (!openAhead(world, player, eye, move, yaw, pitch, 12)) {
                notice(player, "bimbimbambam.msg.pearlcatch.noroute");
                return;
            }
            String server = serverKey(client);
            float drop = settings().autoTune ? settings().dropFor(server, mode.windDrop) : mode.windDrop;
            beginWatch(client, player, server, drop);
            returnSlot = inv.getSelectedSlot();
            useAt(player, im, inv, pearl, yaw, pitch);
            useAt(player, im, inv, wind, yaw, pitch + drop);
            sendLook(player, player.getYaw(), player.getPitch());
            restoreSlot(inv, im);
            SwapGate.SHARED.record(SwapGate.Source.PEARLCATCH, Util.getMeasuringTimeMs());
            return;
        }

        PearlCatchSolver.Plan p = PearlCatchSolver.plan(eye, move, yaw, pitch, settings().distance,
                (a, b) -> clear(world, player, a, b));
        if (p == null) {
            notice(player, "bimbimbambam.msg.pearlcatch.noroute");
            return;
        }

        plan = p;
        returnSlot = inv.getSelectedSlot();
        useAt(player, im, inv, pearl, yaw, pitch);
        sendLook(player, player.getYaw(), player.getPitch());
        SwapGate.SHARED.record(SwapGate.Source.PEARLCATCH, Util.getMeasuringTimeMs());
        ticksSincePearl = 0;
    }

    /** Re-aims at the planned point from where you really are now, then throws. */
    private void throwWindCharge(ClientPlayerEntity player, ClientPlayerInteractionManager im) {
        PlayerInventory inv = player.getInventory();
        int wind = hotbarSlot(inv, Items.WIND_CHARGE);
        if (wind >= 0) {
            int steps = plan.catchTick() - plan.delay();
            PearlCatchSolver.Aim aim = PearlCatchSolver.aim(vec(player.getEyePos()), movement(player), plan.target(), steps);
            useAt(player, im, inv, wind, aim.yaw(), aim.pitch());
        }
        sendLook(player, player.getYaw(), player.getPitch());
        restoreSlot(inv, im);
        SwapGate.SHARED.record(SwapGate.Source.PEARLCATCH, Util.getMeasuringTimeMs());
        ticksSincePearl = -1;
        plan = null;
    }

    /**
     * Selects {@code slot}, turns the server-side rotation to yaw/pitch with a look packet, uses the item
     * (the use packet carries the same rotation), and puts the camera back locally.
     */
    private static void useAt(ClientPlayerEntity player, ClientPlayerInteractionManager im, PlayerInventory inv,
                              int slot, float yaw, float pitch) {
        float camYaw = player.getYaw();
        float camPitch = player.getPitch();
        float p = Math.max(-90f, Math.min(90f, pitch));
        inv.setSelectedSlot(slot);
        sendLook(player, yaw, p);
        player.setYaw(yaw);
        player.setPitch(p);
        im.interactItem(player, Hand.MAIN_HAND); // syncs the slot, then sends the use with this yaw/pitch
        player.setYaw(camYaw);
        player.setPitch(camPitch);
    }

    /** Rotation-only movement packet: sets the server's view of where you look. */
    private static void sendLook(ClientPlayerEntity player, float yaw, float pitch) {
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(yaw, pitch, player.isOnGround(),
                player.horizontalCollision));
    }

    private void restoreSlot(PlayerInventory inv, ClientPlayerInteractionManager im) {
        if (returnSlot >= 0 && inv.getSelectedSlot() != returnSlot) {
            inv.setSelectedSlot(returnSlot);
            ((ClientPlayerInteractionManagerAccessor) im).bimbimbambam$syncSelectedSlot();
        }
        returnSlot = -1;
    }

    // ---------------------------------------------------------------- self-calibration

    private void beginWatch(MinecraftClient client, ClientPlayerEntity player, String server, float drop) {
        knownIds.clear();
        for (Entity e : client.world.getEntities()) {
            if (e instanceof EnderPearlEntity || e instanceof WindChargeEntity) knownIds.add(e.getId());
        }
        pearlSeen = null;
        windSeen = null;
        lastPlayerPos = player.getEntityPos();
        closest = Double.MAX_VALUE;
        offsetSum = 0;
        offsetSamples = 0;
        lastGap = Double.MAX_VALUE;
        pearlGone = false;
        goneTicks = 0;
        watchServer = server;
        watchDrop = drop;
        watchTicks = 0;
    }

    /**
     * Follows the thrown pearl and wind charge as the client sees them (the server's spawn packets carry their
     * real velocities, spread included). A catch shows up as you being teleported while the pearl is out; a
     * miss as the pearl vanishing (or flying on) with no teleport. On a miss the aim is nudged by which side of
     * the pearl's path the charge ran on while catches are possible ({@link PearlCatchTuner}), and stored for
     * this server. The closest approach is not used: the two are always closest right at the throw.
     */
    private void watch(ClientPlayerEntity player) {
        watchTicks++;
        if (pearlSeen == null) pearlSeen = newProjectile(player, EnderPearlEntity.class);
        if (windSeen == null) windSeen = newProjectile(player, WindChargeEntity.class);

        if (pearlSeen != null && !pearlSeen.isRemoved() && windSeen != null && !windSeen.isRemoved()) {
            Vec3d rel = windSeen.getEntityPos().add(0, WIND_HALF_HEIGHT, 0).subtract(pearlSeen.getEntityPos());
            lastGap = rel.length();
            Vec3d dir = pearlSeen.getVelocity().lengthSquared() > 1e-6 ? pearlSeen.getVelocity().normalize() : Vec3d.ZERO;
            Vec3d across = rel.subtract(dir.multiply(rel.dotProduct(dir))); // offset from the pearl's line of flight
            int age = pearlSeen.age;
            if (age >= 2 && age <= 9) {
                offsetSum += across.y;
                offsetSamples++;
                closest = Math.min(closest, across.length());
            }
        }

        Vec3d pos = player.getEntityPos();
        double jump = pos.distanceTo(lastPlayerPos);
        double expected = player.getVelocity().length() + 1.5;
        lastPlayerPos = pos;
        if (pearlSeen != null && jump > expected) { // teleported while the pearl was out: caught
            finishWatch(player, true);
            return;
        }
        if (pearlSeen != null && pearlSeen.isRemoved()) {
            pearlGone = true;
            if (lastGap < 1.5) { // vanished right at the charge: it landed on it (teleport may be small)
                finishWatch(player, true);
                return;
            }
        }
        if (pearlGone && ++goneTicks > 4) {
            finishWatch(player, false);
            return;
        }
        if (watchTicks > WATCH_TICKS) finishWatch(player, false);
    }

    private void finishWatch(ClientPlayerEntity player, boolean caught) {
        watchTicks = -1;
        if (caught) {
            settings().drops.put(watchServer, watchDrop);
            store.save(root);
            return;
        }
        if (pearlSeen == null || windSeen == null) {
            notice(player, windSeen == null ? "bimbimbambam.msg.pearlcatch.nowind" : "bimbimbambam.msg.pearlcatch.nopearl");
            return;
        }
        if (!settings().autoTune || offsetSamples == 0) return;
        double offset = offsetSum / offsetSamples;
        float next = PearlCatchTuner.adjust(watchDrop, offset);
        settings().drops.put(watchServer, next);
        store.save(root);
        player.sendMessage(Text.translatable(offset > 0 ? "bimbimbambam.msg.pearlcatch.tuned.above" : "bimbimbambam.msg.pearlcatch.tuned.below",
                String.format("%.2f", Math.abs(offset)), String.format("%.0f", next)), true);
    }

    /** A pearl / wind charge that appeared since the throw, near you and (when known) owned by you. */
    private Entity newProjectile(ClientPlayerEntity player, Class<? extends Entity> type) {
        Entity best = null;
        double bestD = 64;
        for (Entity e : player.getEntityWorld() instanceof ClientWorld w ? w.getEntities() : List.<Entity>of()) {
            if (!type.isInstance(e) || knownIds.contains(e.getId())) continue;
            if (e instanceof ProjectileEntity pe && pe.getOwner() != null && pe.getOwner() != player) continue;
            double d = e.squaredDistanceTo(player);
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        return best;
    }

    /** Key the learned aim is stored under: the server address, or "local" in singleplayer. */
    public static String serverKey(MinecraftClient client) {
        ServerInfo info = client.getCurrentServerEntry();
        return info == null ? "local" : info.address.toLowerCase(Locale.ROOT);
    }

    // ---------------------------------------------------------------- helpers

    /** Make sure the pearl has open air up to the catch tick. */
    private static boolean openAhead(World world, ClientPlayerEntity player, double[] eye, double[] move, float yaw, float pitch, int ticks) {
        double[][] path = PearlCatchSolver.pearlPath(PearlCatchSolver.pearlStart(eye),
                PearlCatchSolver.throwVelocity(yaw, pitch, move), ticks);
        for (int i = 0; i + 1 < path.length; i++) if (!clear(world, player, path[i], path[i + 1])) return false;
        return true;
    }

    /**
     * Movement a thrown projectile inherits ({@code ProjectileEntity.setVelocity(Entity, ...)}): the vertical
     * part only while airborne. unverified: the server uses its own record of your movement, which can lag
     * the client's by a tick.
     */
    private static double[] movement(ClientPlayerEntity player) {
        Vec3d v = player.getVelocity();
        return new double[] {v.x, player.isOnGround() ? 0 : v.y, v.z};
    }

    private static boolean clear(World world, ClientPlayerEntity player, double[] a, double[] b) {
        HitResult hit = world.raycast(new RaycastContext(new Vec3d(a[0], a[1], a[2]), new Vec3d(b[0], b[1], b[2]),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.ANY, player));
        return hit.getType() == HitResult.Type.MISS;
    }

    private static int hotbarSlot(PlayerInventory inv, Item item) {
        for (int h = 0; h < PlayerInventory.getHotbarSize(); h++) {
            if (inv.getStack(h).getItem() == item) return h;
        }
        return -1;
    }

    private static double[] vec(Vec3d v) {
        return new double[] {v.x, v.y, v.z};
    }

    private static void notice(ClientPlayerEntity player, String key) {
        player.sendMessage(Text.translatable(key), true);
    }

    private static boolean isDown(MinecraftClient client, int key) {
        return key != ModSettings.UNBOUND && InputUtil.isKeyPressed(client.getWindow(), key);
    }

    @Override
    public KeySlot toggleKey() {
        return KeySlot.PEARLCATCH_TOGGLE;
    }

    @Override
    protected void onToggled(boolean enabled) {
        if (!enabled) cancel(MinecraftClient.getInstance());
    }
}
