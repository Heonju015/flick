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
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.entity.Entity;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.play.PlayerInteractEntityC2SPacket;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

/**
 * Lag: while enabled, every packet the client sends to the server is held for
 * {@link LagSettings#delayMs} and then sent in the original order.
 *
 * Driven from {@code ClientConnectionMixin} at the head of
 * {@code ClientConnection.send(Packet, ChannelFutureListener, boolean)}; the 1- and 2-argument
 * overloads delegate to it, so every outgoing packet passes through {@link #intercept}.
 *
 * Only the client's own connection in the PLAY phase is delayed: handshake, login and
 * configuration go out untouched, and in singleplayer the integrated server's connections
 * (side SERVERBOUND) are ignored.
 *
 * Threading: send() is called from the render thread and occasionally from Netty threads, so
 * the queue and its connection are guarded by {@link #lock}. Releases happen while holding the
 * lock so a packet sent concurrently can't overtake queued ones.
 *
 * Freeze: with {@link LagSettings#freezePlayers} on, other players are also pinned in place on
 * this client while Lag is enabled ({@link PlayerFreezer}). Hitting the frozen image sends a
 * normal attack for that entity, but the server checks reach against its own, current
 * positions: the hit only lands if the real player is within reach of where the server
 * thinks you are (your delayed position).
 *
 * Attacks: with {@link LagSettings#flushOnAttack} on, an attack packet first releases the whole
 * queue and is then sent immediately, so the server judges the hit from your current position.
 * Vanilla servers accept a hit when the target's server-side hitbox is within your entity
 * interaction range + 3 blocks of your server-side eyes; plugins/anti-cheats may be stricter.
 *
 * The freeze covers every other player except the one BackTrack is delaying right now (it shows
 * its delayed position while moving away and is frozen again, where it stands, afterwards).
 *
 * Timing: queued packets are released at the start of each client tick and whenever a new
 * packet is sent, so the effective delay is the setting rounded up to the next release point
 * (at most one tick, 50 ms, late).
 */
public final class LagModule implements Module {
    /** Safety cap: past this, the oldest packet is sent immediately instead of growing without bound. */
    private static final int MAX_QUEUED = 4096;

    /** Read by the mixin; set once at client init. */
    private static LagModule instance;
    /** True on a thread while it re-sends a released packet, so the hook lets it through. */
    private static final ThreadLocal<Boolean> RELEASING = ThreadLocal.withInitial(() -> false);

    private record Queued(Packet<?> packet, ChannelFutureListener listener, boolean flush) {}

    private final ModSettings root;
    private final SettingsStore store;
    /** Main thread only. */
    private final PlayerFreezer freezer = new PlayerFreezer();

    private final Object lock = new Object();
    private final PacketDelayQueue<Queued> queue = new PacketDelayQueue<>(MAX_QUEUED);
    /** Connection the queued packets belong to; null when the queue is empty and unowned. */
    private ClientConnection owner;

    /** Player BackTrack is delaying right now (left out of the freeze), or null. */
    private final Supplier<Entity> freezeExclusion;

    public LagModule(ModSettings root, SettingsStore store, Supplier<Entity> freezeExclusion) {
        this.root = root;
        this.store = store;
        this.freezeExclusion = freezeExclusion;
        instance = this;
    }

    /** Whether outgoing packets are being delayed right now. */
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
                // Disconnected or switched servers: the held packets have nowhere to go.
                dropQueue();
                return;
            }
            // The settings screen flips the flag directly, so disabling is also noticed here.
            if (!delaying()) releaseAll();
            else releaseDue(System.nanoTime());
        }
    }

    @Override
    public void onEndTick(MinecraftClient client) {
        LagSettings s = settings();
        freezer.update(client, playersFrozen(), freezeExclusion.get());
    }

    /** Whether other players are being frozen right now. */
    public boolean playersFrozen() {
        return settings().enabled && settings().freezePlayers;
    }

    /** Players currently pinned. For the settings screen; main thread only. */
    public static int frozenCount() {
        LagModule module = instance;
        return module == null ? 0 : module.freezer.frozenCount();
    }

    @Override
    public void cancel(MinecraftClient client) {
        // Opening the GUI doesn't interrupt the delay; packets keep flowing out on schedule.
    }

    /** Packets currently held. For the settings screen. */
    public static int queuedCount() {
        LagModule module = instance;
        if (module == null) return 0;
        synchronized (module.lock) {
            return module.queue.size();
        }
    }

    // ---------------------------------------------------------------- send hook

    /**
     * Called by the mixin at the head of {@code ClientConnection.send(Packet, ChannelFutureListener, boolean)}.
     *
     * @return true if the packet was taken into the queue (the mixin cancels the send), false to send normally
     */
    public static boolean intercept(ClientConnection connection, Packet<?> packet, ChannelFutureListener listener,
            boolean flush) {
        LagModule module = instance;
        if (module == null || RELEASING.get()) return false;
        if (connection.getSide() != NetworkSide.CLIENTBOUND) return false;
        if (!(connection.getPacketListener() instanceof ClientPlayNetworkHandler)) {
            // Leaving PLAY (reconfiguration on a server switch: the inbound listener changes first,
            // then the acknowledgement is sent, then the encoder switches). Held PLAY packets must
            // go out before this one, while the encoder is still in PLAY, or they get encoded in
            // the new phase and the server disconnects with a network protocol error.
            module.releaseFor(connection);
            return false;
        }
        return module.enqueue(connection, packet, listener, flush);
    }

    /**
     * Called by the mixin before {@code ClientConnection.transitionOutbound}: everything held for
     * {@code connection} is sent while the encoder is still in the old phase. The transition is
     * itself written through the channel, so it stays behind these sends.
     */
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
                // Anything still held goes out first so this packet doesn't overtake it.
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

    /** True for the melee-attack variant of the entity interaction packet (not right-click interacts). */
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

    // ---------------------------------------------------------------- release (callers hold lock)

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
