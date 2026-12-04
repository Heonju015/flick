package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
