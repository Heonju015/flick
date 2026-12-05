package dev.bimbimbambam.client.module.combat;

import dev.bimbimbambam.client.module.Category;
import java.util.ArrayDeque;
import java.util.List;

import dev.bimbimbambam.client.BlinkSettings;
import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.Opt;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.KeepAliveC2SPacket;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.network.packet.c2s.play.TeleportConfirmC2SPacket;
import net.minecraft.network.packet.c2s.play.VehicleMoveC2SPacket;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * Blink. While on, outgoing play packets (or only movement, per setting) are held in order; the server
 * keeps you where you turned it on. Turning it off sends them all at once, or, with "release" off,
 * drops the held moves (the rest still go out, in order) and puts you back at the start client-side.
 *
 * <p>Always sent immediately: keep-alives (a held reply times you out in ~15 s). A teleport confirm
 * sends everything first, so moves never land after a server teleport. Held packets go out before a
 * protocol transition and are dropped if their connection closes. Same send hook as FakeLag; Blink's
 * check runs first, so FakeLag's releases are held too while Blink is on.
 *
 * <p>Classification: outgoing timing only. On release the server replays every move and checks it
 * like normal movement; anticheats flag the burst. online: any detection = account ban, use an alt.
 */
public final class BlinkModule extends SimpleModule<BlinkSettings> {
    private static final int MAX_QUEUED = 16384;
    private static final ThreadLocal<Boolean> RELEASING = ThreadLocal.withInitial(() -> false);

    private static BlinkModule instance;

    private record Queued(Packet<?> packet, ChannelFutureListener listener, boolean flush) {}

    private final Object lock = new Object();
    private final ArrayDeque<Queued> queue = new ArrayDeque<>();
    private ClientConnection owner;
    private volatile boolean holding;
    /** Where the server still has you (position when held moves started), or null. */
    private volatile Vec3d start;
    private long lastPulseMs;

    public BlinkModule(ModSettings root, SettingsStore store) {
        super(root, store, "blink", Category.MOVEMENT, s -> s.blink, KeySlot.BLINK_TOGGLE);
        instance = this;
    }

    @Override
    protected List<Opt> rows() {
        return List.of(
                new Opt.Choice<>(key("hold"), key("hold.desc"), BlinkSettings.Hold.values(),
                        () -> settings().hold, v -> settings().hold = v),
                new Opt.Toggle(key("release"), key("release.desc"),
                        () -> settings().releaseOnDisable, v -> settings().releaseOnDisable = v),
                new Opt.Slider(key("pulse"), key("pulse.desc"), 0, 5000, 100, "%.0fms",
                        () -> settings().pulseMs, v -> settings().pulseMs = (int) v),
                new Opt.Toggle(key("flush_attack"), key("flush_attack.desc"),
                        () -> settings().flushOnAttack, v -> settings().flushOnAttack = v),
                new Opt.Toggle(key("start"), key("start.desc"),
                        () -> settings().showStart, v -> settings().showStart = v));
    }

    @Override
    public void setEnabled(boolean enabled) {
        if (enabled && !isEnabled()) {
            ClientPlayerEntity p = MinecraftClient.getInstance().player;
            start = p == null ? null : p.getEntityPos();
            lastPulseMs = System.currentTimeMillis();
        }
        super.setEnabled(enabled);
        holding = settings().enabled;
    }

    @Override
    protected void onDisable(MinecraftClient client) {
        holding = false;
        synchronized (lock) {
            if (settings().releaseOnDisable) releaseAll();
            else cancelMoves(client);
        }
        start = null;
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
        holding = settings().enabled;
        synchronized (lock) {
            if (owner != null) {
                ClientPlayNetworkHandler handler = client.getNetworkHandler();
                if (!owner.isOpen() || handler == null || handler.getConnection() != owner) {
                    queue.clear();
                    owner = null;
                }
            }
            if (!settings().enabled) return;
            ClientPlayerEntity p = client.player;
            if (p == null) {
                start = null;
                return;
            }
            if (start == null) start = p.getEntityPos();
            long now = System.currentTimeMillis();
            if (settings().pulseMs > 0 && now - lastPulseMs >= settings().pulseMs) {
                lastPulseMs = now;
                releaseAll();
                start = p.getEntityPos();
            }
        }
    }

    /** Where the server still has you, while moves are held; else null. */
    public Box startBox() {
        if (!settings().enabled || !settings().showStart) return null;
        ClientPlayerEntity self = MinecraftClient.getInstance().player;
        Vec3d pos = start;
        if (self == null || pos == null) return null;
        synchronized (lock) {
            if (queue.isEmpty()) return null;
        }
        return self.getDimensions(self.getPose()).getBoxAt(pos);
    }

    // ---------------------------------------------------------------- send path

    /** From {@code ClientConnection.send} HEAD; true = held, cancel the send. */
    public static boolean intercept(ClientConnection connection, Packet<?> packet, ChannelFutureListener listener, boolean flush) {
        BlinkModule m = instance;
        if (m == null || RELEASING.get() || connection.getSide() != NetworkSide.CLIENTBOUND) return false;
        if (!(connection.getPacketListener() instanceof ClientPlayNetworkHandler)) {
            m.releaseFor(connection);
            return false;
        }
        if (!m.holding) return false;
        synchronized (m.lock) {
            if (m.owner != null && m.owner != connection) {
                m.queue.clear();
                m.owner = null;
            }
            if (packet instanceof KeepAliveC2SPacket) return false;
            if (packet instanceof TeleportConfirmC2SPacket
                    || (m.settings().flushOnAttack && LagModule.isAttack(packet))) {
                m.releaseAll();
                m.start = null; // re-taken next tick
                return false;
            }
            if (m.settings().hold == BlinkSettings.Hold.MOVEMENT && !isMove(packet)) return false;
            m.owner = connection;
            m.queue.add(new Queued(packet, listener, flush));
            if (m.queue.size() >= MAX_QUEUED) m.releaseAll();
            return true;
        }
    }

    /** From {@code ClientConnection.transitionOutbound} HEAD. */
    public static void beforeOutboundTransition(ClientConnection connection) {
        BlinkModule m = instance;
        if (m != null) m.releaseFor(connection);
    }

    private static boolean isMove(Packet<?> packet) {
        return packet instanceof PlayerMoveC2SPacket || packet instanceof VehicleMoveC2SPacket;
    }

    private void releaseFor(ClientConnection connection) {
        synchronized (lock) {
            if (owner == connection) releaseAll();
        }
    }

    private void releaseAll() {
        if (owner == null) {
            queue.clear();
            return;
        }
        ClientConnection connection = owner;
        boolean sent = false;
        if (connection.isOpen()) {
            for (Queued q : queue) {
                sendNow(connection, q);
                sent = true;
            }
        }
        if (sent) connection.flush();
        queue.clear();
        owner = null;
    }

    /** Drop held moves, send the rest in order, and put the client back where the server has it. */
    private void cancelMoves(MinecraftClient client) {
        Vec3d back = start;
        if (owner != null) {
            ClientConnection connection = owner;
            boolean sent = false;
            if (connection.isOpen()) {
                for (Queued q : queue) {
                    if (isMove(q.packet())) continue;
                    sendNow(connection, q);
                    sent = true;
                }
            }
            if (sent) connection.flush();
        }
        queue.clear();
        owner = null;
        ClientPlayerEntity p = client.player;
        if (p != null && back != null) {
            p.setPosition(back);
            p.setVelocity(Vec3d.ZERO);
        }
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
