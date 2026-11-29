package dev.bimbimbambam.inject;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.List;

import dev.bimbimbambam.client.KeyEdge;
import dev.bimbimbambam.client.ModSettings;
import dev.bimbimbambam.client.SettingsStore;
import dev.bimbimbambam.client.module.FlickModule;
import dev.bimbimbambam.client.module.Module;
import dev.bimbimbambam.client.module.SpearModule;
import dev.bimbimbambam.client.ui.ClickGuiScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.InputUtil;

/**
 * Runtime side of the injector. Replaces {@code BimbimbambamClient} and the two mixins:
 * the injected prologue in {@code MinecraftClient.tick()} calls {@link #onTick}, and the
 * prologue in {@code MinecraftClient.doAttack()} calls {@link #onDoAttack}.
 *
 * <p>All method/field names resolved here are the yarn (named) forms, so this runs against a
 * named runtime — a loom dev client, or any deobfuscated/remapped-to-named launch. Against an
 * intermediary or obfuscated client the reflective lookups and the injected call site names
 * miss; that build needs a mapping pass, flagged in {@link HookTransformer}.
 */
public final class Bridge {
    private static volatile boolean installed;

    private static ModSettings settings;
    private static SettingsStore store;
    private static List<Module> modules;
    private static final KeyEdge menuEdge = new KeyEdge();

    /** Guards the re-entrant vanilla doAttack the spear swap drives (was the mixin's {@code inSpearSwap}). */
    private static final ThreadLocal<Boolean> inSpearSwap = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /** MinecraftClient.doAttack(), resolved once; the spear swap re-runs it for the vanilla jab. */
    private static Method doAttack;

    private Bridge() {
    }

    /** Called from {@code Agent} before the transformer goes in. Idempotent. */
    public static synchronized void init() {
        if (installed) return;
        store = SettingsStore.forDirectory(configDir());
        settings = store.load();
        // Same order as BimbimbambamClient.
        modules = List.of(new FlickModule(settings, store), new SpearModule(settings, store));
        // No ClientPlayerInteractionManagerAccessor mixin here; sync the held slot by reflection.
        SpearModule.setSlotSync(Bridge::syncSelectedSlot);
        installed = true;
    }

    // -------------------------------------------------------------- injected call sites

    /** HEAD of {@code MinecraftClient.tick()}. Mirrors {@code BimbimbambamClient.onStartTick}. */
    public static void onTick(Object clientObj) {
        if (!installed) return;
        MinecraftClient client = (MinecraftClient) clientObj;

        boolean inGame = client.player != null && client.currentScreen == null && client.isWindowFocused();
        for (Module module : modules) module.onTick(client, inGame);

        boolean menu = menuEdge.update(isDown(client, settings.menuKey));
        if (inGame && menu) {
            for (Module module : modules) module.cancel(client);
            client.setScreen(new ClickGuiScreen(modules, settings, store));
        }
    }

    /**
     * HEAD of {@code MinecraftClient.doAttack()}. Mirrors {@code MinecraftClientMixin}.
     *
     * @return the attack result to force, or {@code null} to let vanilla run untouched.
     */
    public static Boolean onDoAttack(Object clientObj) {
        if (!installed) return null;
        if (inSpearSwap.get()) return null; // the swap's own re-entry: straight to vanilla

        MinecraftClient client = (MinecraftClient) clientObj;
        inSpearSwap.set(Boolean.TRUE);
        try {
            return SpearModule.tryAttack(client, () -> vanillaDoAttack(client));
        } finally {
            inSpearSwap.set(Boolean.FALSE);
        }
    }

    // -------------------------------------------------------------- reflection bridges

    private static boolean vanillaDoAttack(MinecraftClient client) {
        try {
            if (doAttack == null) {
                doAttack = MinecraftClient.class.getDeclaredMethod("doAttack");
                doAttack.setAccessible(true);
            }
            // Re-enters the injected prologue, which short-circuits on inSpearSwap and runs vanilla.
            return (Boolean) doAttack.invoke(client);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("doAttack re-invoke failed", e);
        }
    }

    private static void syncSelectedSlot(Object interactionManager) {
        try {
            Method m = interactionManager.getClass().getDeclaredMethod("syncSelectedSlot");
            m.setAccessible(true);
            m.invoke(interactionManager);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("syncSelectedSlot failed", e);
        }
    }

    // -------------------------------------------------------------- helpers

    private static boolean isDown(MinecraftClient client, int key) {
        return key != ModSettings.UNBOUND && InputUtil.isKeyPressed(client.getWindow(), key);
    }

    /** {@code <gameDir>/config}, matching the mod's FabricLoader config dir; falls back to CWD. */
    private static Path configDir() {
        try {
            File runDir = MinecraftClient.getInstance().runDirectory;
            if (runDir != null) return new File(runDir, "config").toPath();
        } catch (RuntimeException ignored) {
            // getInstance null or field shape changed; fall through.
        }
        return new File(System.getProperty("user.dir", "."), "config").toPath();
    }
}
