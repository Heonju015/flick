package dev.bimbimbambam.client.module.combat;

import dev.bimbimbambam.client.module.Category;
import java.util.List;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SafeAnchorSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.client.MinecraftClient;

/** Switch read by {@link AnchorMacroModule}: shield the anchor with glowstone before it is blown. */
public final class SafeAnchorModule extends SimpleModule<SafeAnchorSettings> {
    public SafeAnchorModule(ModSettings root, SettingsStore store) {
        super(root, store, "safeanchor", Category.COMBAT, s -> s.safeanchor, KeySlot.SAFEANCHOR_TOGGLE);
    }

    @Override
    protected List<Opt> rows() {
        return List.of(new Opt.Note(key("note"), key("note.desc")));
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) {
    }
}
