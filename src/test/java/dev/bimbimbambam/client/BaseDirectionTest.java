package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class BaseDirectionTest {
    @Test
    void arrowsFollowRelativeAngle() {
        assertEquals("↑", BaseDirection.arrow(0));
        assertEquals("↑", BaseDirection.arrow(20));
        assertEquals("↗", BaseDirection.arrow(45));
        assertEquals("→", BaseDirection.arrow(90));
        assertEquals("↓", BaseDirection.arrow(180));
        assertEquals("↓", BaseDirection.arrow(-180));
        assertEquals("←", BaseDirection.arrow(-90));
        assertEquals("↖", BaseDirection.arrow(-45));
    }

    @Test
    void arrowWrapsUnboundedYaw() {
        assertEquals("→", BaseDirection.arrow(90 + 720));
        assertEquals("←", BaseDirection.arrow(270));
    }

    @Test
    void yawTowardMatchesArrowConvention() {
        // Facing south (yaw 0), a target to the west (-X) is to your right in Minecraft (yaw 90 = west).
        float toWest = Rotations.yawToward(0, 0, -100, 0);
        assertEquals("→", BaseDirection.arrow(toWest - 0f));
    }

    @Test
    void logLineFormat() {
        assertEquals("2026-11-29T12:00:00Z server=play.example dim=minecraft:overworld pos=8,64,-24 blocks=6 entities=2 spawners=1",
                BaseDirection.logLine("2026-11-29T12:00:00Z", "play.example", "minecraft:overworld", 8, 64, -24, 6, 2, 1));
    }
}
