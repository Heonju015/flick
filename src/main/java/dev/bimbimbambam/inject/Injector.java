package dev.bimbimbambam.inject;

import java.io.File;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;

import com.sun.tools.attach.VirtualMachine;
import com.sun.tools.attach.VirtualMachineDescriptor;

/**
 * Attach-API injector. Finds the running Minecraft JVM and loads the agent jar into it.
 *
 * <pre>
 *   java -jar bimbimbambam-injector-&lt;ver&gt;.jar [pid] [agentJar]
 * </pre>
 *
 * No args: auto-pick the client VM and load {@code bimbimbambam-agent-&lt;ver&gt;.jar} from next to
 * this jar. {@code pid} forces a target; {@code agentJar} forces the agent path.
 *
 * Requires the JDK module {@code jdk.attach} (present in any JDK 21 runtime). A JRE-only install
 * has no attach; run the injector under a JDK.
 */
public final class Injector {
    /** Main classes a Minecraft client VM reports, newest-first by how specific the match is. */
    private static final String[] CLIENT_MAINS = {
        "net.minecraft.client.main.Main",      // vanilla / official launcher
        "net.fabricmc.loader.impl.launch.knot.KnotClient", // fabric, deobf dev
        "net.fabricmc.devlaunchinjector.Main", // loom runClient
        "cpw.mods.bootstraplauncher.BootstrapLauncher", // modlauncher-based
    };

    private Injector() {
    }

    public static void main(String[] args) throws Exception {
        String pidArg = args.length > 0 ? args[0] : null;
        String agentArg = args.length > 1 ? args[1] : null;

        String agentJar = agentArg != null ? agentArg : defaultAgentJar();
        if (!new File(agentJar).isFile()) {
            fail("agent jar not found: " + agentJar + " (pass it as the 2nd arg)");
            return;
        }

        String pid = pidArg != null ? pidArg : autoPick();
        if (pid == null) {
            fail("no Minecraft client VM found. Open the game, or pass its pid as the 1st arg.\n"
                    + "List candidates with: jps -l");
            return;
        }

        System.out.println("[bimbim-inject] attaching to pid " + pid);
        VirtualMachine vm = VirtualMachine.attach(pid);
        try {
            vm.loadAgent(agentJar);
            System.out.println("[bimbim-inject] agent loaded: " + agentJar);
        } catch (Exception e) {
            // loadAgent surfaces agentmain's own failure through here on some JDKs.
            fail("loadAgent failed: " + e.getMessage());
        } finally {
            vm.detach();
        }
    }

    /** Scans attachable VMs, returns the pid of the best client match, or null. */
    private static String autoPick() {
        List<VirtualMachineDescriptor> all = VirtualMachine.list();
        List<String> found = new ArrayList<>();
        for (String main : CLIENT_MAINS) {
            for (VirtualMachineDescriptor d : all) {
                String name = d.displayName();
                if (name != null && name.startsWith(main)) return d.id();
                if (name != null && name.contains("minecraft")) found.add(d.id());
            }
        }
        return found.isEmpty() ? null : found.get(0);
    }

    private static String defaultAgentJar() {
        try {
            File self = new File(Injector.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI());
            File dir = self.getParentFile();
            File[] hits = dir.listFiles((d, n) ->
                    n.startsWith("bimbimbambam-agent") && n.endsWith(".jar"));
            if (hits != null && hits.length > 0) return hits[0].getAbsolutePath();
            return new File(dir, "bimbimbambam-agent.jar").getAbsolutePath();
        } catch (URISyntaxException | NullPointerException e) {
            return "bimbimbambam-agent.jar";
        }
    }

    private static void fail(String msg) {
        System.err.println("[bimbim-inject] " + msg);
        System.exit(1);
    }
}
