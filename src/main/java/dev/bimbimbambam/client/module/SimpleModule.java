package dev.bimbimbambam.client.module;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.ModuleSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.ui.Opt;
import dev.bimbimbambam.client.ui.OptionsScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * Module whose settings pane is generated from {@link #options()}. Translation keys follow
 * {@code bimbimbambam.module.<id>}, {@code .desc}, and {@code bimbimbambam.gui.<id>.*}.
 * The Enabled switch and the module key row are added automatically.
 */
public abstract class SimpleModule<S extends ModuleSettings> implements Module {
    protected final ModSettings root;
    protected final SettingsStore store;
    private final String id;
    private final Category category;
    private final Function<ModSettings, S> settings;
    private final KeySlot toggleKey;

    protected SimpleModule(ModSettings root, SettingsStore store, String id, Category category,
                           Function<ModSettings, S> settings, KeySlot toggleKey) {
        this.root = root;
        this.store = store;
        this.id = id;
        this.category = category;
        this.settings = settings;
        this.toggleKey = toggleKey;
    }

    protected final S settings() {
        return settings.apply(root);
    }

    /** Translation key under {@code bimbimbambam.gui.<id>.}. */
    protected final String key(String suffix) {
        return "bimbimbambam.gui." + id + "." + suffix;
    }

    /** Module-specific rows, shown below Enabled / module key. */
    protected abstract List<Opt> options();

    /** Called when the module is switched off (GUI, key, or unload); release anything held. */
    protected void onDisable(MinecraftClient client) {
    }

    @Override
    public Text name() {
        return Text.translatable("bimbimbambam.module." + id);
    }

    @Override
    public Text description() {
        return Text.translatable("bimbimbambam.module." + id + ".desc");
    }

    @Override
    public Category category() {
        return category;
    }

    @Override
    public boolean isEnabled() {
        return settings().enabled;
    }

    @Override
    public void setEnabled(boolean enabled) {
        boolean was = settings().enabled;
        settings().enabled = enabled;
        store.save(root);
        if (was && !enabled) onDisable(MinecraftClient.getInstance());
    }

    @Override
    public KeySlot toggleKey() {
        return toggleKey;
    }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        List<Opt> rows = new ArrayList<>();
        rows.add(new Opt.Toggle("bimbimbambam.gui.enabled", key("enabled.desc"),
                () -> settings().enabled, v -> setEnabled(v)));
        rows.add(new Opt.Key(toggleKey));
        rows.addAll(options());
        return new OptionsScreen(parent, root, store, name(), key("subtitle"), rows);
    }

    @Override
    public void cancel(MinecraftClient client) {
    }
}
