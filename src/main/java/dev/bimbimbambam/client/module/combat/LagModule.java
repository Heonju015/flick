package dev.bimbimbambam.client.module.combat;

import dev.bimbimbambam.client.module.Category;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import dev.bimbimbambam.client.FakeLagMode;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.LagSettings;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.PacketDelayQueue;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.Opt;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.TeleportConfirmC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * FakeLag. Holds outgoing play packets and sends them later, in order, so the server sees you late.
 *
 * <p>Threads: packets are sent from the main thread and from netty, so the queue and the connection
 * that owns it are guarded by {@link #lock}. The hold decision ({@link #holding}) is computed on the
 * main thread at the end of each tick and only read by the send path.
 *
 * <p>Always sent immediately: keep-alive replies in BLINK (a held reply times you out in ~15 s), and,
 * when enabled, attacks (everything held goes first). A teleport confirm flushes the queue first, so
 * moves from before a server teleport never land after it. Held packets go out before any protocol
 * transition and are dropped when their connection closes or is replaced.
 *
 * <p>Classification: outgoing timing only; the server applies everything, just late. Movement
 * anticheats flag bursts of delayed moves. online: any detection = account ban, use an alt.
 */
public final class LagModule extends SimpleModule<LagSettings> {
    /** ~13 minutes of movement packets; past this the oldest held packet is sent. */
    private static final int MAX_QUEUED = 16384;
    /** BLINK's "forever"; small enough that nanoTime + this cannot overflow. */
    private static final long FOREVER_NANOS = Long.MAX_VALUE / 4;
    private static final double REPEL_EPSILON = 1.0E-4;
    /** Set while a held packet is re-sent so the send hook lets it through. */
    private static final ThreadLocal<Boolean> RELEASING = ThreadLocal.withInitial(() -> false);

    private static LagModule instance;

    private record Queued(Packet<?> packet, ChannelFutureListener listener, boolean flush) {}

    private final Object lock = new Object();
    private final PacketDelayQueue<Queued> queue = new PacketDelayQueue<>(MAX_QUEUED);
    private ClientConnection owner;
    private volatile boolean holding;
    /** Position in the last movement packet that actually left the client, or null. */
    private volatile Vec3d serverPos;
    private volatile int selfId = -1;

    public LagModule(ModSettings root, SettingsStore store) {
        super(root, store, "lag", Category.MOVEMENT, s -> s.lag, KeySlot.LAG_TOGGLE);
        instance = this;
    }

    @Override
    protected List<Opt> rows() {
        return List.of(
                new Opt.Choice<>(key("mode"), key("mode.desc"), FakeLagMode.values(),
                        () -> settings().mode, v -> settings().mode = v),
                new Opt.Slider(key("delay"), key("delay.desc"), 50, 1000, 25, "%.0fms",
                        () -> settings().delayMs, v -> settings().delayMs = (int) v),
                new Opt.Slider(key("jitter"), key("jitter.desc"), 0, 200, 10, "%.0fms",
                        () -> settings().jitterMs, v -> settings().jitterMs = (int) v),
                new Opt.Slider(key("range"), key("range.desc"), 3, 10, 0.5, "%.1f",
                        () -> settings().combatRange, v -> settings().combatRange = v),
                new Opt.Toggle(key("flush_attack"), key("flush_attack.desc"),
                        () -> settings().flushOnAttack, v -> settings().flushOnAttack = v),
                new Opt.Toggle(key("flush_hurt"), key("flush_hurt.desc"),
                        () -> settings().flushOnHurt, v -> settings().flushOnHurt = v),
                new Opt.Slider(key("max_held"), key("max_held.desc"), 0, 500, 10, "%.0f",
                        () -> settings().maxHeld, v -> settings().maxHeld = (int) v),
                new Opt.Toggle(key("server_pos"), key("server_pos.desc"),
                        () -> settings().showServerPos, v -> settings().showServerPos = v));
    }

    @Override
    protected void onDisable(MinecraftClient client) {
        holding = false;
        synchronized (lock) {
            releaseAll();
        }
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        synchronized (lock) {
            if (owner == null) return;
            ClientPlayNetworkHandler handler = client.getNetworkHandler();
            if (!owner.isOpen() || handler == null || handler.getConnection() != owner) {
                dropQueue();
                return;
            }
            if (!settings().enabled) releaseAll();
            else releaseDue(System.nanoTime());
        }
    }

    @Override
    public void onEndTick(MinecraftClient client) {
        ClientPlayerEntity self = client.player;
        if (self == null) serverPos = null;
        selfId = self == null ? -1 : self.getId();
        boolean hold = settings().enabled && computeHolding(client);
        holding = hold;
        if (!hold) {
            synchronized (lock) {
                releaseAll();
            }
        }
    }

    private boolean computeHolding(MinecraftClient client) {
        FakeLagMode mode = settings().mode;
        if (mode == FakeLagMode.LATENCY || mode == FakeLagMode.BLINK) return true;
        ClientPlayerEntity self = client.player;
        if (self == null || client.world == null) return false;
        PlayerEntity enemy = nearestEnemy(client, self, settings().combatRange);
        if (enemy == null) return false;
        if (mode == FakeLagMode.DYNAMIC) return true;

        // REPEL: hold while this tick's movement brought us nearer, and keep holding while the server
        // still has us farther from the enemy than we really are.
        Vec3d enemyPos = enemy.getEntityPos();
        double nowSq = self.getEntityPos().squaredDistanceTo(enemyPos);
        double prevSq = new Vec3d(self.lastX, self.lastY, self.lastZ).squaredDistanceTo(enemyPos);
        if (nowSq < prevSq - REPEL_EPSILON) return true;
        Vec3d sent = serverPos;
        return sent != null && nowSq < sent.squaredDistanceTo(enemyPos) - REPEL_EPSILON;
    }

    private static PlayerEntity nearestEnemy(MinecraftClient client, ClientPlayerEntity self, double range) {
        PlayerEntity best = null;
        double bestSq = range * range;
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

    /** True while FakeLag is on and currently holding packets (read by PlayerFreeze). */
    public static boolean isHolding() {
        LagModule m = instance;
        return m != null && m.settings().enabled && m.holding;
    }

    public static int queuedCount() {
        LagModule m = instance;
        if (m == null) return 0;
        synchronized (m.lock) {
            return m.queue.size();
        }
    }

    /** Your hitbox where the server last saw you, while packets are held; else null. */
    public Box serverPosBox() {
        if (!settings().enabled || !settings().showServerPos) return null;
        ClientPlayerEntity self = MinecraftClient.getInstance().player;
        Vec3d pos = serverPos;
        if (self == null || pos == null || queuedCount() == 0) return null;
        return self.getDimensions(self.getPose()).getBoxAt(pos);
    }

    /** Called on the main thread when the server reports damage on an entity. */
    public static void onDamage(int entityId) {
        LagModule m = instance;
        if (m == null || !m.settings().enabled || !m.settings().flushOnHurt || entityId != m.selfId) return;
        synchronized (m.lock) {
            m.releaseAll();
        }
    }

    // ---------------------------------------------------------------- send path

    /**
     * Called from {@code ClientConnection.send} HEAD.
     * @return true when the packet was queued and the original send must be cancelled
     */
    public static boolean intercept(ClientConnection connection, Packet<?> packet, ChannelFutureListener listener, boolean flush) {
        LagModule m = instance;
        if (m == null || connection.getSide() != NetworkSide.CLIENTBOUND) return false;
        if (RELEASING.get()) {
            m.noteSent(packet);
            return false;
        }
        // Only play-phase traffic is held; anything else (login, configuration) flushes the queue first.
        if (!(connection.getPacketListener() instanceof ClientPlayNetworkHandler)) {
            m.releaseFor(connection);
            return false;
        }
        boolean queued = m.enqueue(connection, packet, listener, flush);
        if (!queued) m.noteSent(packet);
        return queued;
    }

    /** Called from {@code ClientConnection.transitionOutbound} HEAD: held packets belong to the old state. */
    public static void beforeOutboundTransition(ClientConnection connection) {
        LagModule m = instance;
        if (m != null) m.releaseFor(connection);
    }

    private void noteSent(Packet<?> packet) {
        if (packet instanceof PlayerMoveC2SPacket move && move.changesPosition()) {
            serverPos = new Vec3d(move.getX(0), move.getY(0), move.getZ(0));
        }
    }

    private void releaseFor(ClientConnection connection) {
        synchronized (lock) {
            if (owner == connection) releaseAll();
        }
    }

    private boolean enqueue(ClientConnection connection, Packet<?> packet, ChannelFutureListener listener, boolean flush) {
        LagSettings s = settings();
        synchronized (lock) {
            if (owner != null && owner != connection) dropQueue();
            if (!s.enabled || !holding || (s.flushOnAttack && isAttack(packet))) {
                releaseAll();
                return false;
            }
            if (packet instanceof TeleportConfirmC2SPacket) {
                releaseAll();
                return false;
            }
            boolean blink = s.mode == FakeLagMode.BLINK;
            if (blink && packet instanceof KeepAliveC2SPacket) return false;

            long now = System.nanoTime();
            owner = connection;
            releaseDue(now);
            int jitter = s.jitterMs > 0 ? ThreadLocalRandom.current().nextInt(s.jitterMs + 1) : 0;
            long delayNanos = blink ? FOREVER_NANOS : (s.delayMs + jitter) * 1_000_000L;
            Queued evicted = queue.offer(new Queued(packet, listener, flush), now, delayNanos);
            if (evicted != null) {
                sendNow(connection, evicted);
                connection.flush();
            }
            if (s.maxHeld > 0 && queue.size() >= s.maxHeld) releaseAll();
            return true;
        }
    }

    static boolean isAttack(Packet<?> packet) {
        if (!(packet instanceof PlayerInteractEntityC2SPacket interact)) return false;
        boolean[] attack = {false};
        interact.handle(new PlayerInteractEntityC2SPacket.Handler() {
            @Override
            public void interact(Hand hand) {
            }

            @Override
            public void interactAt(Hand hand, Vec3d pos) {
            }

            @Override
            public void attack() {
                attack[0] = true;
            }
        });
        return attack[0];
    }

    private void releaseDue(long nowNanos) {
        if (owner == null) return;
        ClientConnection connection = owner;
        if (queue.releaseDue(nowNanos, q -> sendNow(connection, q)) > 0) connection.flush();
        if (queue.isEmpty()) owner = null;
    }

    private void releaseAll() {
        if (owner == null) return;
        ClientConnection connection = owner;
        if (connection.isOpen() && queue.releaseAll(q -> sendNow(connection, q)) > 0) connection.flush();
        queue.clear();
        owner = null;
    }

    private void dropQueue() {
        queue.clear();
        owner = null;
    }

    private static void sendNow(ClientConnection connection, Queued q) {
        RELEASING.set(true);
        try {
            connection.send(q.packet(), q.listener(), q.flush());
        } finally {
            RELEASING.set(false);
        }
    }
}
