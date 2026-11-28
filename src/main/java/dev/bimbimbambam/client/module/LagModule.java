package dev.bimbimbambam.client.module;

import java.util.function.Supplier;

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
import net.minecraft.entity.Entity;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

/**
 * Holds every outgoing play packet for {@link LagSettings#delayMs}, then sends them in order, and can
 * freeze other players on screen. Packets arrive from the main and netty threads, so the queue and its
 * owning connection are guarded by {@link #lock}. The queue is flushed before a protocol transition and
 * dropped when its connection closes or is replaced.
 */
public final class LagModule implements Module {
    private static final int MAX_QUEUED = 4096;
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
        freezer.update(client, playersFrozen(), freezeExclusion.get());
    }

    public boolean playersFrozen() {
        return settings().enabled && settings().freezePlayers;
    }

    public static int frozenCount() {
        LagModule module = instance;
        return module == null ? 0 : module.freezer.frozenCount();
    }

    @Override
    public void cancel(MinecraftClient client) {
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
        if (module == null || RELEASING.get()) return false;
        if (connection.getSide() != NetworkSide.CLIENTBOUND) return false;
        // Only play-phase traffic is held; anything else (login, configuration) flushes what is queued first.
        if (!(connection.getPacketListener() instanceof ClientPlayNetworkHandler)) {
            module.releaseFor(connection);
            return false;
        }
        return module.enqueue(connection, packet, listener, flush);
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
            if (!delaying() || (settings().flushOnAttack && isAttack(packet))) {
                releaseAll();
                return false;
            }
            long now = System.nanoTime();
            owner = connection;
            releaseDue(now);
            Queued evicted = queue.offer(new Queued(packet, listener, flush), now, settings().delayMs * 1_000_000L);
            if (evicted != null) {
                sendNow(connection, evicted);
                connection.flush();
            }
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
