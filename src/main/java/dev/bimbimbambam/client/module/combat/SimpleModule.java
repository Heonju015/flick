package dev.bimbimbambam.client.module.combat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.ModuleSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.module.ConfigModule;
import dev.bimbimbambam.client.module.option.Option;
import dev.bimbimbambam.client.ui.Opt;
import net.minecraft.client.MinecraftClient;

/**
 * A combat / movement module whose settings rows are listed as {@link Opt}s ({@link #rows()}) and
 * shown through the regular {@link Option} pane, below the module's toggle key. Translation keys
 * follow {@code bimbimbambam.module.<id>} and {@code bimbimbambam.gui.<id>.*}.
 */
public abstract class SimpleModule<S extends ModuleSettings> extends ConfigModule<S> {
    private final String id;
    private final KeySlot toggleKey;

    protected SimpleModule(ModSettings root, SettingsStore store, String id, Category category,
                           Function<ModSettings, S> settings, KeySlot toggleKey) {
        super(id, category, root, store, settings);
        this.id = id;
        this.toggleKey = toggleKey;
    }

    protected final S settings() {
        return config();
    }

    /** Translation key under {@code bimbimbambam.gui.<id>.}. */
    protected final String key(String suffix) {
        return "bimbimbambam.gui." + id + "." + suffix;
    }

    /** Module-specific rows, shown below the module key. */
    protected abstract List<Opt> rows();

    /** Called when the module is switched off (GUI, key); release anything held. */
    protected void onDisable(MinecraftClient client) {
    }

    @Override
    protected void onToggled(boolean enabled) {
        if (!enabled) onDisable(MinecraftClient.getInstance());
    }

    @Override
    public KeySlot toggleKey() {
        return toggleKey;
    }

    @Override
    public List<Option> options() {
        List<Option> out = new ArrayList<>();
        if (toggleKey != null) out.add(Option.key(toggleKey));
        for (Opt o : rows()) out.add(convert(o));
        return out;
    }

    /** Maps an {@link Opt} row to the {@link Option} the settings pane draws. */
    public static Option convert(Opt o) {
        return switch (o) {
            case Opt.Toggle t -> Option.bool(t.label(), t.get(), t.set());
            case Opt.Slider s -> Option.decimal(s.label(), s.min(), s.max(), s.step(), s.format(), null,
                    s.get(), s.set());
            case Opt.Choice<?> c -> choice(c);
            case Opt.Key k -> Option.key(k.slot());
            case Opt.Note n -> Option.note(n.label(), n.desc());
        };
    }

    private static <E extends Enum<E>> Option choice(Opt.Choice<E> c) {
        return Option.choice(c.label(), c.label(), c.values(), c.get(), c.set());
    }
}
