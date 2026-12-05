package dev.bimbimbambam.client.module.combat;

import dev.bimbimbambam.client.module.Category;
import java.util.List;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.PlayerFreezeSettings;
import dev.bimbimbambam.client.PlayerFreezer;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.client.MinecraftClient;

/**
 * PlayerFreeze. Pins every other player on your screen to the pose it had when freezing started,
 * optionally re-pinning to the real server position every {@code refreshMs}. Purely local: the
 * server and other players see nothing. Formerly FakeLag's "freeze players" option.
 */
public final class PlayerFreezeModule extends SimpleModule<PlayerFreezeSettings> {
    private final PlayerFreezer freezer = new PlayerFreezer();

    public PlayerFreezeModule(ModSettings root, SettingsStore store) {
        super(root, store, "playerfreeze", Category.VISUAL, s -> s.playerfreeze, KeySlot.PLAYERFREEZE_TOGGLE);
    }

    @Override
    protected List<Opt> rows() {
        return List.of(
                new Opt.Slider(key("refresh"), key("refresh.desc"), 0, 10000, 500, "%.0fms",
                        () -> settings().refreshMs, v -> settings().refreshMs = (int) v),
                new Opt.Toggle(key("with_lag"), key("with_lag.desc"),
                        () -> settings().withFakeLag, v -> settings().withFakeLag = v));
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }

    @Override
    public void onEndTick(MinecraftClient client) {
        PlayerFreezeSettings s = settings();
        boolean active = s.enabled && (!s.withFakeLag || LagModule.isHolding());
        freezer.update(client, active, null, s.refreshMs);
    }
}
