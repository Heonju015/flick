package dev.bimbimbambam.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;

/** The last living thing you hit (Target HUD, Target Aura). Main thread only. */
public final class TargetTracker {
    private static LivingEntity target;
    private static long lastHitMs;

    private TargetTracker() {}

    /** From attackEntity HEAD. */
    public static void onAttack(Entity entity) {
        if (entity instanceof LivingEntity living && !(entity instanceof ArmorStandEntity)) {
            target = living;
            lastHitMs = System.currentTimeMillis();
        }
    }

    /** The last target if it was hit within {@code timeoutMs}, is still in this world and alive; else null. */
    public static LivingEntity get(long timeoutMs) {
        LivingEntity t = target;
        MinecraftClient client = MinecraftClient.getInstance();
        if (t == null || client.world == null || client.player == null) return null;
        if (t.getEntityWorld() != client.world || t.isRemoved() || !t.isAlive()) return null;
        if (System.currentTimeMillis() - lastHitMs > timeoutMs) return null;
        return t;
    }
}
