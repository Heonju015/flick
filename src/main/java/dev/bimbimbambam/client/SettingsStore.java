package dev.bimbimbambam.client;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Loads/saves {@code config/bimbimbambam.json}.
 * Missing file or fields → defaults. Malformed file → defaults, file left untouched until the next save.
 * Write failure → logged, in-memory settings stay active for the session.
 */
public final class SettingsStore {
    private static final Logger LOG = LoggerFactory.getLogger("bimbimbambam");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;

    public SettingsStore() {
        this(FabricLoader.getInstance().getConfigDir().resolve("bimbimbambam.json"));
    }

    SettingsStore(Path file) {
        this.file = file;
    }

    /**
     * Store rooted at {@code configDir/bimbimbambam.json}, without touching FabricLoader.
     * Used by the injector, which runs with no Fabric on the classpath.
     */
    public static SettingsStore forDirectory(Path configDir) {
        return new SettingsStore(configDir.resolve("bimbimbambam.json"));
    }

    public ModSettings load() {
        if (!Files.exists(file)) return new ModSettings();
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            ModSettings loaded = GSON.fromJson(in, ModSettings.class);
            return (loaded == null ? new ModSettings() : loaded).sanitize();
        } catch (IOException | JsonParseException e) {
            LOG.warn("Could not read {}, using defaults: {}", file, e.toString());
            return new ModSettings();
        }
    }

    public void save(ModSettings settings) {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            try (Writer out = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(settings, out);
            }
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOG.error("Could not save {}: {}", file, e.toString());
        }
    }
}
