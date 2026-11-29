package dev.bimbimbambam.inject;

import java.lang.instrument.Instrumentation;
import java.lang.instrument.UnmodifiableClassException;
import java.lang.reflect.Method;

/**
 * Java agent entry. {@code agentmain} runs when {@link Injector} attaches to a live client;
 * {@code premain} runs when launched with {@code -javaagent} (transform fires on class load,
 * no retransform needed).
 *
 * Manifest (set by the {@code agentJar} task): Agent-Class, Premain-Class,
 * Can-Retransform-Classes, Can-Redefine-Classes.
 */
public final class Agent {
    private Agent() {
    }

    public static void premain(String args, Instrumentation inst) {
        install(inst, false);
    }

    public static void agentmain(String args, Instrumentation inst) {
        install(inst, true);
    }

    private static void install(Instrumentation inst, boolean attach) {
        Bridge.init();

        HookTransformer transformer = new HookTransformer();
        inst.addTransformer(transformer, true);

        if (!attach) {
            System.out.println("[bimbim-inject] premain: transformer armed, waiting for MinecraftClient load");
            return;
        }

        Class<?> target = findLoaded(inst, HookTransformer.TARGET_BINARY);
        if (target == null) {
            System.err.println("[bimbim-inject] MinecraftClient not loaded yet; attach after the client window is up");
            return;
        }
        if (!inst.isModifiableClass(target) || !validate(target)) return;

        try {
            inst.retransformClasses(target);
        } catch (UnmodifiableClassException e) {
            System.err.println("[bimbim-inject] retransform refused: " + e);
            return;
        }
        if (transformer.touched()) {
            System.out.println("[bimbim-inject] hooks installed on " + target.getName());
        } else {
            System.err.println("[bimbim-inject] retransform ran but target was not rewritten; "
                    + "names likely intermediary/obf -- see HookTransformer grades");
        }
    }

    /** Confirms the two hook targets exist by their yarn names before retransforming. */
    private static boolean validate(Class<?> mc) {
        boolean tick = hasMethod(mc, "tick");
        boolean doAttack = hasMethod(mc, "doAttack");
        if (tick && doAttack) return true;
        System.err.println("[bimbim-inject] target method missing (tick=" + tick + " doAttack=" + doAttack
                + "): this client is not named-mapped. Supply intermediary names in HookTransformer.");
        return false;
    }

    private static boolean hasMethod(Class<?> c, String name) {
        for (Method m : c.getDeclaredMethods()) {
            if (m.getName().equals(name)) return true;
        }
        return false;
    }

    private static Class<?> findLoaded(Instrumentation inst, String binaryName) {
        for (Class<?> c : inst.getAllLoadedClasses()) {
            if (binaryName.equals(c.getName())) return c;
        }
        return null;
    }
}
