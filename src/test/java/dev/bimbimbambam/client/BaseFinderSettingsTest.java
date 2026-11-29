package dev.bimbimbambam.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BaseFinderSettingsTest {
    @Test
    void defaultScansBelowY0() {
        assertEquals(-64, new BaseFinderSettings().scanFromY);
    }

    @Test
    void oldMinYZeroConfigMigratesToFullDepth(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("bimbimbambam.json");
        Files.writeString(file, "{\"basefinder\": {\"enabled\": true, \"minY\": 0}}");
        ModSettings loaded = new SettingsStore(file).load();
        assertEquals(-64, loaded.basefinder.scanFromY);
    }

    @Test
    void savedScanFloorIsKeptAndClamped(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("bimbimbambam.json");
        Files.writeString(file, "{\"basefinder\": {\"scanFromY\": -500}}");
        assertEquals(-64, new SettingsStore(file).load().basefinder.scanFromY);
        Files.writeString(file, "{\"basefinder\": {\"scanFromY\": 16}}");
        assertEquals(16, new SettingsStore(file).load().basefinder.scanFromY);
    }
}
