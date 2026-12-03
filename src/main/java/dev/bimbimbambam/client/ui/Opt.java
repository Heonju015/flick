package dev.bimbimbambam.client.ui;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.ModuleSettings;

/**
 * One row of an {@link OptionsScreen}. Labels and descriptions are translation keys.
 * Getters/setters read and write the live settings object; the screen saves on exit.
 */
public sealed interface Opt {
    record Toggle(String label, String desc, BooleanSupplier get, Consumer<Boolean> set) implements Opt {}

    /** {@code format} is a {@link String#format} pattern for the value, e.g. {@code "%.1f"}. */
    record Slider(String label, String desc, double min, double max, double step, String format,
                  DoubleSupplier get, DoubleConsumer set) implements Opt {
        public double clamp(double value) {
            return ModuleSettings.snap(value, min, max, step);
        }
    }

    /** Click cycles forward, right-click backward. Value label: {@code <label>.<enum name lowercased>}. */
    record Choice<E extends Enum<E>>(String label, String desc, E[] values, Supplier<E> get, Consumer<E> set)
            implements Opt {
        void cycle(int dir) {
            int i = get.get().ordinal();
            set.accept(values[Math.floorMod(i + dir, values.length)]);
        }
    }

    record Key(KeySlot slot) implements Opt {}

    /** Read-only explanatory row. */
    record Note(String label, String desc) implements Opt {}
}
