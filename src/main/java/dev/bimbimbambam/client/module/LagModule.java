package dev.bimbimbambam.client.module;

import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

import dev.bimbimbambam.client.FakeLagMode;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.LagSettings;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.PacketDelayQueue;
import dev.bimbimbambam.client.PlayerFreezer;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.LagSettingsScreen;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.TeleportConfirmC2SPacket;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * FakeLag. Holds outgoing play packets for {@link LagSettings#delayMs} plus a random
 * {@link LagSettings#transmissionOffsetMs}, then sends them in order; {@link FakeLagMode} decides when
 * holding is on. Can also freeze other players on screen. Packets arrive from the main and netty threads, so the queue and its
 * owning connection are guarded by {@link #lock}. The queue is flushed before a protocol transition and
 * dropped when its connection closes or is replaced.
 */
public final class LagModule implements Module {
    /** ~13 minutes of movement packets; past this the oldest held packet is sent. */
    private static final int MAX_QUEUED = 16384;
    /** "Forever" for the infinite delay; small enough that nanoTime + this cannot overflow. */
    private static final long INFINITE_NANOS = Long.MAX_VALUE / 4;
    /** Dynamic / Repel only engage against a player this close (blocks). */
    private static final double COMBAT_RANGE = 6.0;
    private static final double REPEL_EPSILON = 1.0E-4;
    private static LagModule instance;
    /** Set while re-sending a held packet so the send mixin lets it through. */
    private static final ThreadLocal<Boolean> RELEASING = ThreadLocal.withInitial(() -> false);

    private record Queued(Packet<?> packet, ChannelFutureListener listener, boolean flush) {}

    private final ModSettings root;
    private final SettingsStore store;
    private final PlayerFreezer freezer = new PlayerFreezer();
    private final Object lock = new Object();
    private final PacketDelayQueue<Queued> queue = new PacketDelayQueue<>(MAX_QUEUED);
    private ClientConnection owner;
    private final Supplier<Entity> freezeExclusion;
    /** Mode decision, recomputed every end tick on the main thread and read by the send path. */
    private volatile boolean holding = true;
    /** Position in the last movement packet that actually left the client, or null. */
    private volatile Vec3d serverPos;

    /** @param freezeExclusion player the freezer must leave alone (BackTrack's held target), may return null */
    public LagModule(ModSettings root, SettingsStore store, Supplier<Entity> freezeExclusion) {
        this.root = root;
        this.store = store;
        this.freezeExclusion = freezeExclusion;
        instance = this;
    }

    private boolean delaying() {
        return settings().enabled && settings().delayOutgoing;
    }

    private LagSettings settings() {
        return root.lag;
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module.lag");
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module.lag.desc");
    }

    @Override
    public Category category() {
        return Category.MOVEMENT;
    }

    @Override
    public boolean isEnabled() {
        return settings().enabled;
    }

    @Override
    public void setEnabled(boolean enabled) {
        synchronized (lock) {
            settings().enabled = enabled;
            if (!delaying()) releaseAll();
        }
        store.save(root);
    }

    @Override
    public KeySlot toggleKey() {
        return KeySlot.LAG_TOGGLE;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new LagSettingsScreen(parent, root, store);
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
            if (!delaying()) releaseAll();
            else releaseDue(System.nanoTime());
        }
    }

    @Override
    public void onEndTick(MinecraftClient client) {
        if (client.player == null) serverPos = null;
        boolean hold = computeHolding(client);
        holding = hold;
        if (!hold) {
            synchronized (lock) {
                releaseAll();
            }
        }
        freezer.update(client, playersFrozen(), targetFrozen() ? null : freezeExclusion.get(), settings().freezeRefreshMs);
    }

    private boolean computeHolding(MinecraftClient client) {
        FakeLagMode mode = settings().mode;
        if (mode == FakeLagMode.LATENCY) return true;
        ClientPlayerEntity self = client.player;
        if (self == null || client.world == null) return false;
        PlayerEntity enemy = nearestEnemy(client, self);
        if (enemy == null) return false;
        if (mode == FakeLagMode.DYNAMIC) return true;

        // REPEL: hold while we are closing in (this tick's movement brought us nearer), and keep holding
        // while the server still has us farther from the enemy than we really are.
        Vec3d enemyPos = enemy.getEntityPos();
        double nowSq = self.getEntityPos().squaredDistanceTo(enemyPos);
        double prevSq = new Vec3d(self.lastX, self.lastY, self.lastZ).squaredDistanceTo(enemyPos);
        if (nowSq < prevSq - REPEL_EPSILON) return true;
        Vec3d sent = serverPos;
        return sent != null && nowSq < sent.squaredDistanceTo(enemyPos) - REPEL_EPSILON;
    }

    /** Nearest other living, non-spectator player within {@link #COMBAT_RANGE}. No team filter. */
    private static PlayerEntity nearestEnemy(MinecraftClient client, ClientPlayerEntity self) {
        PlayerEntity best = null;
        double bestSq = COMBAT_RANGE * COMBAT_RANGE;
        for (PlayerEntity p : client.world.getPlayers()) {
            if (p == self || p.isRemoved() || !p.isAlive() || p.isSpectator()) continue;
            double d = p.squaredDistanceTo(self);
            if (d <= bestSq) {
                bestSq = d;
                best = p;
            }
        }
        return best;
    }

    public static boolean isHolding() {
        LagModule module = instance;
        return module != null && module.delaying() && module.holding;
    }

    public boolean playersFrozen() {
        return settings().enabled && settings().freezePlayers;
    }

    /** Freeze is on and also covers the player you are hitting. */
    public boolean targetFrozen() {
        return playersFrozen() && settings().freezeTarget;
    }

    public static int frozenCount() {
        LagModule module = instance;
        return module == null ? 0 : module.freezer.frozenCount();
    }

    @Override
    public void cancel(MinecraftClient client) {
    }

    /** Your hitbox at the last position the server received, while packets are held; else null. */
    public Box serverPosBox() {
        if (!settings().enabled || !settings().showServerPos) return null;
        ClientPlayerEntity self = MinecraftClient.getInstance().player;
        Vec3d pos = serverPos;
        if (self == null || pos == null || queuedCount() == 0) return null;
        return self.getDimensions(self.getPose()).getBoxAt(pos);
    }

    public static int queuedCount() {
        LagModule module = instance;
        if (module == null) return 0;
        synchronized (module.lock) {
            return module.queue.size();
        }
    }

    /**
     * Called from {@code ClientConnection.send} HEAD.
     * @return true when the packet was queued and the original send must be cancelled
     */
    public static boolean intercept(ClientConnection connection, Packet<?> packet, ChannelFutureListener listener, boolean flush) {
        LagModule module = instance;
        if (module == null || connection.getSide() != NetworkSide.CLIENTBOUND) return false;
        if (RELEASING.get()) {
            module.noteSent(packet);
            return false;
        }
        // Only play-phase traffic is held; anything else (login, configuration) flushes what is queued first.
        if (!(connection.getPacketListener() instanceof ClientPlayNetworkHandler)) {
            module.releaseFor(connection);
            return false;
        }
        boolean queued = module.enqueue(connection, packet, listener, flush);
        if (!queued) module.noteSent(packet);
        return queued;
    }

    private void noteSent(Packet<?> packet) {
        if (packet instanceof PlayerMoveC2SPacket move && move.changesPosition()) {
            serverPos = new Vec3d(move.getX(0), move.getY(0), move.getZ(0));
        }
    }

    /** Called from {@code ClientConnection.transitionOutbound} HEAD: held packets belong to the old state. */
    public static void beforeOutboundTransition(ClientConnection connection) {
        LagModule module = instance;
        if (module != null) module.releaseFor(connection);
    }

    private void releaseFor(ClientConnection connection) {
        synchronized (lock) {
            if (owner == connection) releaseAll();
        }
    }

    private boolean enqueue(ClientConnection connection, Packet<?> packet, ChannelFutureListener listener, boolean flush) {
        synchronized (lock) {
            if (owner != null && owner != connection) dropQueue();
            if (!delaying() || !holding || (settings().flushOnAttack && isAttack(packet))) {
                releaseAll();
                return false;
            }
            if (settings().movementOnly && !(packet instanceof PlayerMoveC2SPacket)) {
                // The server ignores moves until it gets the teleport confirm, then expects moves from the
                // new position; held pre-teleport moves after the confirm would rubber-band you.
                if (packet instanceof TeleportConfirmC2SPacket) releaseAll();
                return false;
            }
            // Held keep-alive replies get you kicked for timing out (~15 s), so they skip an infinite hold.
            if (settings().infiniteDelay && packet instanceof KeepAliveC2SPacket) return false;
            long now = System.nanoTime();
            owner = connection;
            releaseDue(now);
            int offset = settings().transmissionOffsetMs;
            int jitterMs = offset > 0 ? ThreadLocalRandom.current().nextInt(offset + 1) : 0;
            long delayNanos = settings().infiniteDelay ? INFINITE_NANOS : (settings().delayMs + jitterMs) * 1_000_000L;
            Queued evicted = queue.offer(new Queued(packet, listener, flush), now, delayNanos);
            if (evicted != null) {
                sendNow(connection, evicted);
                connection.flush();
            }
            int threshold = settings().autoSendThreshold;
            if (threshold > 0 && queue.size() >= threshold) releaseAll();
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
        if (queue.isEmpty() && !delaying()) owner = null;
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
