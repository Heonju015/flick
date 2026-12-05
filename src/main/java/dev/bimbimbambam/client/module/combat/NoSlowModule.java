package dev.bimbimbambam.client.module.combat;

import dev.bimbimbambam.client.module.Category;
import java.util.List;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.NoSlowSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.client.MinecraftClient;

/**
 * NoSlow. Hooks {@code ClientPlayerEntity.getActiveItemSpeedMultiplier} (the item-use factor in
 * {@code applyMovementSpeedFactors}) and the {@code isUsingItem} check in
 * {@code isBlockedFromSprinting}. Movement is client-simulated; the vanilla server does not check
 * item-use speed, but movement anticheats (e.g. prediction-based ones) do.
 */
public final class NoSlowModule extends SimpleModule<NoSlowSettings> {
    private static NoSlowModule instance;

    public NoSlowModule(ModSettings root, SettingsStore store) {
        super(root, store, "noslow", Category.MOVEMENT, s -> s.noslow, KeySlot.NOSLOW_TOGGLE);
        instance = this;
    }

    @Override
    protected List<Opt> rows() {
        return List.of(
                new Opt.Slider(key("speed"), key("speed.desc"), 0.2, 1.0, 0.05, "%.2f",
                        () -> settings().itemSpeed, v -> settings().itemSpeed = v),
                new Opt.Toggle(key("sprint"), key("sprint.desc"), () -> settings().keepSprint, v -> settings().keepSprint = v));
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    /** Item-use speed multiplier to use instead of vanilla's, or null when off. */
    public static Float itemSpeed() {
        NoSlowModule m = instance;
        return m != null && m.settings().enabled ? (float) m.settings().itemSpeed : null;
    }

    public static boolean keepSprint() {
        NoSlowModule m = instance;
        return m != null && m.settings().enabled && m.settings().keepSprint;
    }
}
