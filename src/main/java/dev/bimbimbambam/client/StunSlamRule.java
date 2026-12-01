package dev.bimbimbambam.client;

import java.util.function.BooleanSupplier;

/**
 * AutoMace's stun slam decision for a target in reach. A stun slam needs the feature on, the target's
 * shield raised (an axe hit only disables a shield that is blocking) and an axe in the hotbar.
 *
 * <p>With "only stun slam" on, a target that cannot be stun slammed is not hit at all, and the chance
 * setting is ignored: every possible stun slam fires.
 */
public final class StunSlamRule {
    private StunSlamRule() {}

    /** True when "only stun slam" forbids hitting this target. */
    public static boolean skipsHit(boolean enabled, boolean only, boolean shieldRaised, boolean hasAxe) {
        return enabled && only && !(shieldRaised && hasAxe);
    }

    /** True when the hit should be a stun slam; {@code roll} is evaluated only when the chance applies. */
    public static boolean stunSlams(boolean enabled, boolean only, boolean shieldRaised, boolean hasAxe, BooleanSupplier roll) {
        if (!enabled || !shieldRaised || !hasAxe) return false;
        return only || roll.getAsBoolean();
    }
}
