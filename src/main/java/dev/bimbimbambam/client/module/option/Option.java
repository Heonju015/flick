package dev.bimbimbambam.client.module.option;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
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
        return new Choice<>(label, values, get, set);
    }

    static Option color(String label, IntSupplier get, IntConsumer set) {
        return new Color(label, get, set);
    }

    static Option key(KeySlot slot) {
        return new Key(slot);
    }

    record Bool(String label, BooleanSupplier get, Consumer<Boolean> set) implements Option {}

    /** @param valueKey translation key with one %s for the value, e.g. "%s px" */
    record Int(String label, int min, int max, int step, String valueKey, IntSupplier get, IntConsumer set)
            implements Option {
        public void stepBy(int dir) {
            set.accept(clamp(get.getAsInt() + dir * step));
        }

        /** @param t 0..1 along the slider; snapped to the step */
        public void setFraction(double t) {
            int raw = min + (int) Math.round(Math.max(0, Math.min(1, t)) * (max - min) / step) * step;
            set.accept(clamp(raw));
        }

        public float fraction() {
            return max == min ? 0f : (get.getAsInt() - min) / (float) (max - min);
        }

        private int clamp(int v) {
            return Math.max(min, Math.min(max, v));
        }
    }

    record Choice<E extends Enum<E> & Labeled>(String label, E[] values, Supplier<E> get, Consumer<E> set)
            implements Option {
        public void cycle(int dir) {
            int i = get.get().ordinal();
            set.accept(values[Math.floorMod(i + dir, values.length)]);
        }

        public String currentKey() {
            return get.get().translationKey();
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
