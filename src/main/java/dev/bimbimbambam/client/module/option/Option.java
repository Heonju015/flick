package dev.bimbimbambam.client.module.option;

import java.util.function.BooleanSupplier;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import dev.bimbimbambam.client.KeySlot;
import dev.bimbimbambam.client.feature.FeatureSettings.Labeled;

/**
 * One row of a module's settings screen. Options read and write the live config object;
 * the screen saves the file when it closes.
 */
public sealed interface Option {
    /** Translation key of the row label. */
    String label();

    static Option bool(String label, BooleanSupplier get, Consumer<Boolean> set) {
        return new Bool(label, get, set);
    }

    static Option integer(String label, int min, int max, int step, String valueKey, IntSupplier get, IntConsumer set) {
        return new Int(label, min, max, step, valueKey, get, set);
    }

    static <E extends Enum<E> & Labeled> Option choice(String label, E[] values, Supplier<E> get, Consumer<E> set) {
        return new Choice<>(label, values, get, set, Labeled::translationKey);
    }

    /** Choice over any enum; the value label is {@code <valuePrefix>.<constant name lowercased>}. */
    static <E extends Enum<E>> Option choice(String label, String valuePrefix, E[] values, Supplier<E> get,
                                              Consumer<E> set) {
        return new Choice<>(label, values, get, set, e -> valuePrefix + "." + e.name().toLowerCase(Locale.ROOT));
    }

    /** Choice over any enum with its own translation key per constant. */
    static <E extends Enum<E>> Option choice(String label, E[] values, Supplier<E> get, Consumer<E> set,
                                              Function<E, String> keyOf) {
        return new Choice<>(label, values, get, set, keyOf);
    }

    /**
     * Slider over a double. The shown value is {@code String.format(pattern, value)}, put into the
     * translation {@code valueKey} (one %s) when that is not null.
     */
    static Option decimal(String label, double min, double max, double step, String pattern, String valueKey,
                          DoubleSupplier get, DoubleConsumer set) {
        return new Decimal(label, min, max, step, pattern, valueKey, get, set);
    }

    /** Read-only explanatory row. */
    static Option note(String label, String desc) {
        return new Note(label, desc);
    }

    static Option color(String label, IntSupplier get, IntConsumer set) {
        return new Color(label, get, set);
    }

    static Option key(KeySlot slot) {
        return new Key(slot);
    }

    record Bool(String label, BooleanSupplier get, Consumer<Boolean> set) implements Option {}

    /** A row drawn as a slider with -/+ steppers. */
    sealed interface Slider extends Option permits Int, Decimal {
        void stepBy(int dir);

        /** @param t 0..1 along the slider; snapped to the step */
        void setFraction(double t);

        float fraction();

        boolean atMin();

        boolean atMax();

        /** Value as shown on the slider. */
        net.minecraft.text.Text display();
    }

    /** @param valueKey translation key with one %s for the value, e.g. "%s px" */
    record Int(String label, int min, int max, int step, String valueKey, IntSupplier get, IntConsumer set)
            implements Slider {
        @Override
        public boolean atMin() {
            return get.getAsInt() <= min;
        }

        @Override
        public boolean atMax() {
            return get.getAsInt() >= max;
        }

        @Override
        public net.minecraft.text.Text display() {
            return net.minecraft.text.Text.translatable(valueKey, get.getAsInt());
        }

        @Override
        public void stepBy(int dir) {
            set.accept(clamp(get.getAsInt() + dir * step));
        }

        /** @param t 0..1 along the slider; snapped to the step */
        @Override
        public void setFraction(double t) {
            int raw = min + (int) Math.round(Math.max(0, Math.min(1, t)) * (max - min) / step) * step;
            set.accept(clamp(raw));
        }

        @Override
        public float fraction() {
            return max == min ? 0f : (get.getAsInt() - min) / (float) (max - min);
        }

        private int clamp(int v) {
            return Math.max(min, Math.min(max, v));
        }
    }

    record Decimal(String label, double min, double max, double step, String pattern, String valueKey,
                   DoubleSupplier get, DoubleConsumer set) implements Slider {
        @Override
        public void stepBy(int dir) {
            set.accept(snap(get.getAsDouble() + dir * step));
        }

        @Override
        public void setFraction(double t) {
            set.accept(snap(min + Math.max(0, Math.min(1, t)) * (max - min)));
        }

        @Override
        public float fraction() {
            return max == min ? 0f : (float) ((get.getAsDouble() - min) / (max - min));
        }

        @Override
        public boolean atMin() {
            return get.getAsDouble() <= min + 1e-9;
        }

        @Override
        public boolean atMax() {
            return get.getAsDouble() >= max - 1e-9;
        }

        @Override
        public net.minecraft.text.Text display() {
            String v = String.format(Locale.ROOT, pattern, get.getAsDouble());
            return valueKey == null ? net.minecraft.text.Text.literal(v) : net.minecraft.text.Text.translatable(valueKey, v);
        }

        /** Clamp to [min, max] and snap to the step grid above min; NaN becomes min. */
        public double snap(double v) {
            if (Double.isNaN(v)) return min;
            double c = Math.max(min, Math.min(max, v));
            if (step > 0) c = min + Math.round((c - min) / step) * step;
            c = Math.round(c * 1e6) / 1e6; // binary noise: 0.1 steps print and compare cleanly
            return Math.max(min, Math.min(max, c));
        }
    }

    /** @param desc translation key of the explanation, or null */
    record Note(String label, String desc) implements Option {}

    record Choice<E extends Enum<E>>(String label, E[] values, Supplier<E> get, Consumer<E> set,
                                     Function<E, String> keyOf) implements Option {
        public void cycle(int dir) {
            int i = get.get().ordinal();
            set.accept(values[Math.floorMod(i + dir, values.length)]);
        }

        public String currentKey() {
            return keyOf.apply(get.get());
        }
    }

    record Color(String label, IntSupplier get, IntConsumer set) implements Option {}

    record Key(KeySlot slot) implements Option {
        @Override
        public String label() {
            return slot.labelKey();
        }
    }
}
