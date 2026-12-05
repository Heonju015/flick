package dev.bimbimbambam.client.module;

import java.util.List;
import java.util.function.Function;

import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.feature.ClientState;
import dev.bimbimbambam.client.feature.FeatureSettings.ModuleConfig;
import dev.bimbimbambam.client.module.option.Option;
import dev.bimbimbambam.client.ui.OptionsScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

/**
 * A module backed by a {@link ModuleConfig} inside {@link ModSettings#features}. Name and
 * description come from {@code bimbimbambam.module.<id>[.desc]}; the settings screen is generated
 * from {@link #options()}. Mixin-driven modules (fullbright, no hurt cam, …) need nothing more:
 * the mixin reads the config directly.
 */
public class ConfigModule<C extends ModuleConfig> implements Module {
    protected final ModSettings root;
    protected final SettingsStore store;
    private final String id;
    private final Category category;
    private final Function<ModSettings, C> config;
    private final Function<C, List<Option>> options;

    public ConfigModule(String id, Category category, ModSettings root, SettingsStore store,
                        Function<ModSettings, C> config, Function<C, List<Option>> options) {
        this.id = id;
        this.category = category;
        this.root = root;
        this.store = store;
        this.config = config;
        this.options = options;
    }

    public ConfigModule(String id, Category category, ModSettings root, SettingsStore store,
                        Function<ModSettings, C> config) {
        this(id, category, root, store, config, c -> List.of());
    }

    public String id() {
        return id;
    }

    /** Re-read on every access: the settings object can be replaced only at load, but stay safe. */
    public C config() {
        return config.apply(root);
    }

    /** This module's config as a fresh install would have it. */
    public C defaultConfig() {
        return config.apply(new ModSettings());
    }

    public List<Option> options() {
        return options.apply(config());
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
        return config().enabled;
    }

    @Override
    public void setEnabled(boolean enabled) {
        if (config().enabled == enabled) return;
        config().enabled = enabled;
        store.save(root);
        onToggled(enabled);
        dev.bimbimbambam.client.feature.UiSounds.toggle(enabled);
        if (root.features.notifications.enabled) ClientState.notify(name(), enabled);
    }

    /** Hook for modules that must undo something when switched off. */
    protected void onToggled(boolean enabled) { }

    @Override
    public Screen createSettingsScreen(Screen parent) {
        return new OptionsScreen(parent, root, store, this);
    }

    @Override
    public void onTick(MinecraftClient client, boolean inGame) { }

    @Override
    public void cancel(MinecraftClient client) { }
}
