package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import dev.bimbimbambam.client.feature.Theme;
import dev.bimbimbambam.client.module.option.Option;

class OptionTest {
    @Test
    void intStepsAndClamps() {
        AtomicInteger v = new AtomicInteger(50);
        Option.Int o = (Option.Int) Option.integer("x", 50, 200, 10, "v", v::get, v::set);
        o.stepBy(-1);
        assertEquals(50, v.get());
        o.stepBy(1);
        assertEquals(60, v.get());
        o.setFraction(1.0);
        assertEquals(200, v.get());
        o.setFraction(0.5); // 125 snaps to the 10-step grid from min
        assertEquals(130, v.get());
        o.setFraction(-3);
        assertEquals(50, v.get());
    }

    @Test
    void choiceCyclesBothWays() {
        AtomicReference<Theme.Mode> m = new AtomicReference<>(Theme.Mode.STATIC);
        Option.Choice<?> o = (Option.Choice<?>) Option.choice("x", Theme.Mode.values(), m::get, m::set);
        o.cycle(-1);
        assertEquals(Theme.Mode.RAINBOW, m.get());
        o.cycle(1);
        assertEquals(Theme.Mode.STATIC, m.get());
    }

    @Test
    void decimalSnapsToStepAndFormats() {
        double[] v = {3.0};
        Option.Decimal o = (Option.Decimal) Option.decimal("x", 2.0, 6.0, 0.5, "%.1f", null, () -> v[0], d -> v[0] = d);
        o.stepBy(1);
        assertEquals(3.5, v[0], 1e-9);
        o.setFraction(1.0);
        assertEquals(6.0, v[0], 1e-9);
        assertTrue(o.atMax());
        o.stepBy(1);
        assertEquals(6.0, v[0], 1e-9);
        o.setFraction(0.3); // 3.2 snaps to 3.0
        assertEquals(3.0, v[0], 1e-9);
        assertEquals("3.0", o.display().getString());
        assertEquals(2.0, o.snap(Double.NaN), 1e-9);
    }

    @Test
    void enumChoiceUsesPrefixedKeys() {
        AtomicReference<Theme.Mode> m = new AtomicReference<>(Theme.Mode.STATIC);
        Option.Choice<?> o = (Option.Choice<?>) Option.choice("x", "bimbimbambam.gui.x", Theme.Mode.values(), m::get, m::set);
        assertEquals("bimbimbambam.gui.x.static", o.currentKey());
    }
}
