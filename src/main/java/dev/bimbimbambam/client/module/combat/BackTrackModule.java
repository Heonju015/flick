package dev.bimbimbambam.client.module.combat;

import dev.bimbimbambam.client.module.Category;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.bimbimbambam.client.BackTrackSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.ServerPosRenderer;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.mixin.ClientConnectionAccessor;
import dev.bimbimbambam.client.mixin.EntityS2CPacketAccessor;
import dev.bimbimbambam.client.ui.Opt;
import io.netty.channel.EventLoop;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.TrackedPosition;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.listener.PacketListener;
import net.minecraft.network.packet.BundlePacket;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.common.DisconnectS2CPacket;
import net.minecraft.network.packet.s2c.play.EnterReconfigurationS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityDamageS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityPositionS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityPositionSyncS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityS2CPacket;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.network.packet.s2c.play.ExplosionS2CPacket;
import net.minecraft.network.packet.s2c.play.GameJoinS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerPositionLookS2CPacket;
import net.minecraft.network.packet.s2c.play.PlayerRespawnS2CPacket;
import net.minecraft.util.Util;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * BackTrack. While your target backs off, every incoming play packet is held for
 * {@link BackTrackSettings#delayMs} and then dispatched in arrival order. You see the target (and the
 * rest of the world) that much in the past; your hits still go out at once, and the server checks
 * them against the target's real position with its usual reach tolerance (range + 3.0 in vanilla).
 *
 * <p>Holding stops and everything held is released at once when: the target's real position comes
 * closer than the one you see (with "only retreating"), it leaves range, the target is lost or
 * changes, or (with "flush on hurt") the server reports damage, knockback or an explosion push on you.
 * Teleports, respawn, join, reconfiguration and disconnect also release first.
 *
 * <p>Threads: packets arrive on the connection's netty event loop. Holding, dispatch and the
 * target-position replay all run there, so order is preserved exactly as channelRead0 would;
 * dispatch uses vanilla's own {@code handlePacket}, which hands play packets to the main-thread
 * batcher as usual. The main thread only decides {@link #holding} and requests flushes.
 *
 * <p>Classification: incoming timing, client-side. Held keep-alives make your ping look higher by up
 * to the delay; transaction-based anticheats can see the gap. online: any detection = account ban, use an alt.
 */
public final class BackTrackModule extends SimpleModule<BackTrackSettings> {
    private static final Logger LOG = LoggerFactory.getLogger("bimbimbambam");
    /** Hard cap on held packets; past it the oldest is dispatched. */
    private static final int MAX_HELD = 8192;
    private static final double RETREAT_EPSILON = 0.05;

    private static BackTrackModule instance;

    private record Held(Packet<?> packet, PacketListener listener, long dueNanos) {}

    // Guarded by lock. Mutated only on the event loop; the lock covers reads from the main thread.
    private final Object lock = new Object();
    private final ArrayDeque<Held> queue = new ArrayDeque<>();
    private ClientConnection owner;
    private boolean drainScheduled;
    private final TrackedPosition replay = new TrackedPosition();

    // Main thread → event loop.
    private volatile boolean holding;
    private volatile int delayMs;
    private volatile int selfId = -1;
    private volatile int targetId = -1;
    /** Target's tracked position when no packets are held; base for {@link #realPos}. */
    private volatile Vec3d targetBase;
    // Event loop → main thread.
    /** Target's real position replayed from held packets; null when nothing is held. */
    private volatile Vec3d realPos;

    // Main thread only.
    private Entity lastHit;
    private long lastHitMs;

    public BackTrackModule(ModSettings root, SettingsStore store) {
        super(root, store, "backtrack", Category.COMBAT, s -> s.backtrack, KeySlot.BACKTRACK_TOGGLE);
        instance = this;
    }

    @Override
    protected List<Opt> rows() {
        return List.of(
                new Opt.Slider(key("delay"), key("delay.desc"), 50, 1000, 25, "%.0fms",
                        () -> settings().delayMs, v -> settings().delayMs = (int) v),
                new Opt.Slider(key("range"), key("range.desc"), 3, 8, 0.5, "%.1f",
                        () -> settings().range, v -> settings().range = v),
                new Opt.Choice<>(key("target"), key("target.desc"), BackTrackSettings.Target.values(),
                        () -> settings().target, v -> settings().target = v),
                new Opt.Slider(key("combat"), key("combat.desc"), 500, 5000, 250, "%.0fms",
                        () -> settings().combatMs, v -> settings().combatMs = (int) v),
                new Opt.Toggle(key("retreating"), key("retreating.desc"),
                        () -> settings().onlyRetreating, v -> settings().onlyRetreating = v),
                new Opt.Toggle(key("flush_hurt"), key("flush_hurt.desc"),
                        () -> settings().flushOnHurt, v -> settings().flushOnHurt = v),
                new Opt.Toggle(key("render"), key("render.desc"),
                        () -> settings().renderRealPos, v -> settings().renderRealPos = v),
                new Opt.Choice<>(key("color"), key("color.desc"), BackTrackSettings.Color.values(),
                        () -> settings().color, v -> settings().color = v));
    }

    @Override
    protected void onDisable(MinecraftClient client) {
        stopHolding();
        lastHit = null;
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    // ---------------------------------------------------------------- main thread

    /** Called from {@code ClientPlayerInteractionManager.attackEntity} HEAD. */
    public static void onAttack(Entity target) {
        BackTrackModule m = instance;
        if (m == null || !m.settings().enabled || !(target instanceof PlayerEntity)) return;
        m.lastHit = target;
        m.lastHitMs = Util.getMeasuringTimeMs();
    }

    @Override
    public void onEndTick(MinecraftClient client) {
        BackTrackSettings s = settings();
        ClientPlayerEntity self = client.player;
        selfId = self == null ? -1 : self.getId();
        delayMs = s.delayMs;
        if (!s.enabled || self == null || client.world == null) {
            stopHolding();
            return;
        }

        PlayerEntity target = pickTarget(client, self, s);
        if (target == null) {
            stopHolding();
            return;
        }
        if (target.getId() != targetId) {
            // Replay state belongs to the previous target: release, then start fresh next packet.
            stopHolding();
            targetId = target.getId();
        }
        Vec3d real = realPos;
        if (real == null) targetBase = target.getTrackedPosition().getPos();
        Vec3d selfPos = self.getEntityPos();
        Vec3d actual = real != null ? real : target.getTrackedPosition().getPos();

        boolean hold = actual.distanceTo(selfPos) <= s.range;
        if (hold && s.onlyRetreating && real != null) {
            // Shown position = what the client has applied; release once the real one is nearer.
            hold = real.distanceTo(selfPos) + RETREAT_EPSILON >= target.getEntityPos().distanceTo(selfPos);
        }
        holding = hold;
        if (!hold) requestFlush();
    }

    private PlayerEntity pickTarget(MinecraftClient client, ClientPlayerEntity self, BackTrackSettings s) {
        if (s.target == BackTrackSettings.Target.LAST_HIT) {
            Entity e = lastHit;
            if (!(e instanceof PlayerEntity p) || e.isRemoved() || !p.isAlive() || e.getEntityWorld() != client.world
                    || Util.getMeasuringTimeMs() - lastHitMs > s.combatMs) {
                lastHit = null;
                return null;
            }
            return p;
        }
        PlayerEntity best = null;
        double bestSq = s.range * s.range;
        for (PlayerEntity p : client.world.getPlayers()) {
            if (p == self || p.isRemoved() || !p.isAlive() || p.isSpectator() || self.isTeammate(p)) continue;
            double d = p.squaredDistanceTo(self);
            if (d <= bestSq) {
                bestSq = d;
                best = p;
            }
        }
        return best;
    }

    private void stopHolding() {
        holding = false;
        targetId = -1;
        targetBase = null;
        requestFlush();
    }

    /** Asks the event loop to dispatch everything held. Safe from any thread. */
    private void requestFlush() {
        ClientConnection conn;
        synchronized (lock) {
            if (queue.isEmpty()) return;
            conn = owner;
        }
        EventLoop loop = conn == null ? null : eventLoop(conn);
        if (loop == null) {
            synchronized (lock) {
                dropLocked();
            }
            return;
        }
        loop.execute(() -> dispatch(conn, takeAll(conn)));
    }

    /** Hitbox at the target's real position while packets are held; else null. */
    public Box realPosBox() {
        if (!settings().enabled || !settings().renderRealPos) return null;
        Vec3d pos = realPos;
        MinecraftClient client = MinecraftClient.getInstance();
        if (pos == null || client.world == null) return null;
        Entity target = client.world.getEntityById(targetId);
        if (!(target instanceof PlayerEntity p)) return null;
        return p.getDimensions(p.getPose()).getBoxAt(pos);
    }

    public ServerPosRenderer realPosRenderer() {
        return new ServerPosRenderer(this::realPosBox, () -> settings().color.rgb());
    }

    public static int heldCount() {
        BackTrackModule m = instance;
        if (m == null) return 0;
        synchronized (m.lock) {
            return m.queue.size();
        }
    }

    // ---------------------------------------------------------------- event loop

    /**
     * Called from {@code ClientConnection.channelRead0} right before {@code handlePacket}.
     * @return true when the packet is held and must not be dispatched now
     */
    public static boolean onReceive(ClientConnection conn, Packet<?> packet, PacketListener listener) {
        BackTrackModule m = instance;
        if (m == null || conn.getSide() != NetworkSide.CLIENTBOUND) return false;
        return m.receive(conn, packet, listener);
    }

    private boolean receive(ClientConnection conn, Packet<?> packet, PacketListener listener) {
        List<Held> release;
        boolean held = false;
        synchronized (lock) {
            if (owner != null && owner != conn) dropLocked();
            boolean play = listener instanceof ClientPlayNetworkHandler;
            if (!play || mustRelease(packet)) {
                release = owner == conn ? takeAllLocked() : List.of();
            } else if (queue.isEmpty() && !holding) {
                return false;
            } else {
                if (queue.isEmpty()) startReplay(conn);
                track(packet);
                long now = System.nanoTime();
                long due = holding ? now + delayMs * 1_000_000L : now;
                Held last = queue.peekLast();
                if (last != null) due = Math.max(due, last.dueNanos()); // keep FIFO deadlines monotonic
                queue.addLast(new Held(packet, listener, due));
                held = true;
                // Over the cap the oldest goes now; it is never this packet since the queue holds >1.
                release = queue.size() > MAX_HELD ? List.of(queue.pollFirst()) : List.of();
                scheduleDrainLocked(conn);
            }
        }
        // Same thread as channelRead0, so dispatching here keeps arrival order.
        dispatch(conn, release);
        return held;
    }

    private void startReplay(ClientConnection conn) {
        owner = conn;
        Vec3d base = targetBase;
        if (base != null && targetId >= 0) {
            replay.setPos(base);
            realPos = base;
        } else {
            realPos = null;
        }
    }

    /** Advances {@link #realPos} by every position update for the target inside {@code packet}. */
    private void track(Packet<?> packet) {
        if (realPos == null) return;
        int id = targetId;
        if (packet instanceof BundlePacket<?> bundle) {
            for (Packet<?> inner : bundle.getPackets()) track(inner);
        } else if (packet instanceof EntityS2CPacket move) {
            if (move.isPositionChanged() && ((EntityS2CPacketAccessor) move).bimbimbambam$id() == id) {
                Vec3d next = replay.withDelta(move.getDeltaX(), move.getDeltaY(), move.getDeltaZ());
                replay.setPos(next);
                realPos = next;
            }
        } else if (packet instanceof EntityPositionSyncS2CPacket sync) {
            if (sync.id() == id) setReplay(sync.values().position());
        } else if (packet instanceof EntityPositionS2CPacket tp) {
            // Relative teleports are rare (commands); without the base flags the replay can't follow them.
            if (tp.entityId() == id && tp.relatives().isEmpty()) setReplay(tp.change().position());
        }
    }

    private void setReplay(Vec3d pos) {
        replay.setPos(pos);
        realPos = pos;
    }

    /** Packets that must never wait behind held ones: they release the queue and then run normally. */
    private boolean mustRelease(Packet<?> packet) {
        if (packet instanceof BundlePacket<?> bundle) {
            for (Packet<?> inner : bundle.getPackets()) if (mustRelease(inner)) return true;
            return false;
        }
        if (packet instanceof PlayerPositionLookS2CPacket || packet instanceof PlayerRespawnS2CPacket
                || packet instanceof GameJoinS2CPacket || packet instanceof EnterReconfigurationS2CPacket
                || packet instanceof DisconnectS2CPacket) return true;
        if (!settings().flushOnHurt) return false;
        int self = selfId;
        return (packet instanceof EntityDamageS2CPacket dmg && dmg.entityId() == self)
                || (packet instanceof EntityVelocityUpdateS2CPacket vel && vel.getEntityId() == self)
                || (packet instanceof ExplosionS2CPacket boom && boom.playerKnockback().isPresent());
    }

    private void scheduleDrainLocked(ClientConnection conn) {
        if (drainScheduled || queue.isEmpty()) return;
        EventLoop loop = eventLoop(conn);
        if (loop == null) return;
        long wait = Math.max(0L, queue.peekFirst().dueNanos() - System.nanoTime());
        drainScheduled = true;
        loop.schedule(() -> drain(conn), wait, TimeUnit.NANOSECONDS);
    }

    private void drain(ClientConnection conn) {
        List<Held> due = new ArrayList<>();
        synchronized (lock) {
            drainScheduled = false;
            if (owner != conn) return;
            long now = System.nanoTime();
            while (!queue.isEmpty() && queue.peekFirst().dueNanos() - now <= 0) due.add(queue.pollFirst());
            if (queue.isEmpty()) endReplayLocked();
            else scheduleDrainLocked(conn);
        }
        dispatch(conn, due);
    }

    private List<Held> takeAll(ClientConnection conn) {
        synchronized (lock) {
            return owner == conn ? takeAllLocked() : List.of();
        }
    }

    private List<Held> takeAllLocked() {
        List<Held> all = new ArrayList<>(queue);
        queue.clear();
        endReplayLocked();
        return all;
    }

    private void endReplayLocked() {
        owner = null;
        realPos = null;
    }

    private void dropLocked() {
        queue.clear();
        endReplayLocked();
    }

    /** Runs each packet through vanilla's dispatch, skipping any whose listener has since changed. */
    private static void dispatch(ClientConnection conn, List<Held> packets) {
        if (packets.isEmpty()) return;
        PacketListener current = conn.getPacketListener();
        for (Held h : packets) {
            if (h.listener() != current) continue; // left play / reconnected: these packets are stale
            try {
                ClientConnectionAccessor.bimbimbambam$handlePacket(h.packet(), h.listener());
            } catch (RuntimeException e) {
                LOG.warn("BackTrack: held packet {} failed: {}", h.packet().getPacketType(), e.toString());
            }
        }
    }

    private static EventLoop eventLoop(ClientConnection conn) {
        var channel = ((ClientConnectionAccessor) conn).bimbimbambam$channel();
        return channel == null || !channel.isOpen() ? null : channel.eventLoop();
    }
}
