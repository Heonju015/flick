package dev.bimbimbambam.client.feature;

import java.util.ArrayDeque;
import java.util.Deque;

import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Util;

/**
 * Runtime state shared between modules, mixins and the HUD. Everything here is touched on the
 * render/client thread only, except the CPS counters (input callbacks run on the same thread
 * in practice, but the counter is synchronized anyway).
 */
public final class ClientState {
    private ClientState() {}

    public static final CpsCounter LEFT_CPS = new CpsCounter();
    public static final CpsCounter RIGHT_CPS = new CpsCounter();

    // ------------------------------------------------------------ target HUD

    private static LivingEntity target;
    private static long targetAt;

    public static void onAttack(LivingEntity entity) {
        target = entity;
        targetAt = Util.getMeasuringTimeMs();
    }

    /** @return the last hit entity if it was hit within {@code holdMs} and is still alive, else null */
    public static LivingEntity target(long holdMs) {
        LivingEntity t = target;
        if (t == null) return null;
        if (t.isRemoved() || !t.isAlive() || Util.getMeasuringTimeMs() - targetAt > holdMs) {
            target = null;
            return null;
        }
        return t;
    }

    public static void clearTarget() {
        target = null;
    }

    // ------------------------------------------------------------ zoom

    /** True while the zoom key is held (set every tick by the Zoom module). */
    public static boolean zoomHeld;
    /** Current zoom divisor, adjusted by scrolling while zoomed; reset on each new zoom. */
    public static float zoomFactor = 4f;
    /** 0 = no zoom, 1 = fully zoomed; animated per frame by the FOV mixin. */
    public static float zoomProgress;
    public static long zoomLastFrameMs;

    // ------------------------------------------------------------ notifications

    public record Notification(Text text, boolean on, long createdAt) {}

    public static final long NOTIFICATION_MS = 2200;
    private static final int MAX_NOTIFICATIONS = 5;
    private static final Deque<Notification> NOTIFICATIONS = new ArrayDeque<>();

    public static void notify(Text text, boolean on) {
        if (NOTIFICATIONS.size() >= MAX_NOTIFICATIONS) NOTIFICATIONS.pollFirst();
        NOTIFICATIONS.addLast(new Notification(text, on, Util.getMeasuringTimeMs()));
    }

    /** Live notifications, oldest first; expired ones are dropped. */
    public static Deque<Notification> notifications() {
        long now = Util.getMeasuringTimeMs();
        while (!NOTIFICATIONS.isEmpty() && now - NOTIFICATIONS.peekFirst().createdAt() > NOTIFICATION_MS) {
            NOTIFICATIONS.pollFirst();
        }
        return NOTIFICATIONS;
    }
}
