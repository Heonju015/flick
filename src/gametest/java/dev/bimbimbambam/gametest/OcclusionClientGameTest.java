package dev.bimbimbambam.gametest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.bimbimbambam.client.feature.OcclusionCulling;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.PigEntity;

/**
 * Occlusion culling in a real world: pigs and chests behind a stone wall are culled, a pig behind
 * glass and one in the open are not; then frame time with culling off vs on for the same scene.
 */
public final class OcclusionClientGameTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("bimbimbambam-gametest");

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            ctx.runOnClient(client -> {
                client.onWindowFocusChanged(true);
                client.options.getMaxFps().setValue(260);
                client.options.getEnableVsync().setValue(false);
            });
            var server = world.getServer();
            // Player faces +Z. Stone wall at z+6, crowd and chests behind it; a glass window on the left whose
            // sightline (to a pig at x-22) does not cross the crowd's.
            server.runCommand("execute at @p run fill ~-20 ~ ~6 ~20 ~12 ~6 minecraft:stone");
            server.runCommand("execute at @p run fill ~-16 ~ ~6 ~-13 ~3 ~6 minecraft:glass");
            server.runCommand("execute at @p run fill ~-12 ~ ~10 ~12 ~ ~16 minecraft:chest");
            for (int x = -12; x <= 12; x += 2) {
                for (int z = 18; z <= 30; z += 2) {
                    server.runCommand("execute at @p run summon minecraft:pig ~" + x + " ~ ~" + z
                            + " {NoAI:1b,Silent:1b}");
                }
            }
            server.runCommand("execute at @p run summon minecraft:pig ~-22 ~ ~9 {NoAI:1b}");
            server.runCommand("execute at @p run summon minecraft:pig ~2 ~ ~3 {NoAI:1b}");
            ctx.waitTicks(40);
            world.getClientWorld().waitForChunksRender();

            // Verdicts for the tagged pigs, from the camera.
            String verdicts = ctx.computeOnClient(client -> {
                var cam = client.gameRenderer.getCamera().getCameraPos();
                int hiddenSeen = 0, hiddenTotal = 0;
                Boolean glass = null, open = null;
                for (Entity e : client.world.getEntities()) {
                    if (!(e instanceof PigEntity)) continue;
                    boolean v = OcclusionCulling.isVisible(OcclusionCulling.entityKey(e.getId()), e.getBoundingBox(),
                            cam.x, cam.y, cam.z);
                    // Told apart by position: crowd behind the stone, one behind the glass window, one in the open.
                    double dz = e.getZ() - client.player.getZ(), dx = e.getX() - client.player.getX();
                    if (dz > 15) {
                        hiddenTotal++;
                        if (v) hiddenSeen++;
                    } else if (dx < -18) {
                        glass = v;
                    } else if (dz < 5) {
                        open = v;
                    }
                }
                return hiddenSeen + "/" + hiddenTotal + " " + glass + " " + open;
            });
            LOG.info("[occlusion] behind stone visible {} | behind glass, in the open: {}", verdicts.split(" ")[0],
                    verdicts.substring(verdicts.indexOf(' ') + 1));
            String[] parts = verdicts.split(" ");
            String[] hidden = parts[0].split("/");
            if (Integer.parseInt(hidden[1]) < 50) throw new AssertionError("scene not built: " + verdicts);
            if (!hidden[0].equals("0")) throw new AssertionError("pigs behind the wall not culled: " + verdicts);
            if (!"true".equals(parts[1])) throw new AssertionError("pig behind glass culled: " + verdicts);
            if (!"true".equals(parts[2])) throw new AssertionError("pig in the open culled: " + verdicts);

            // The render hooks really cull (entities and chests).
            ctx.runOnClient(client -> OcclusionCulling.culledCount = 0);
            ctx.waitTicks(2);
            int culled = ctx.computeOnClient(client -> OcclusionCulling.culledCount);
            LOG.info("[occlusion] culled in 2 frames: {}", culled);
            if (culled < 50) throw new AssertionError("render hooks cull too little: " + culled);
            ctx.takeScreenshot("bimbimbambam-occlusion-on");

            // Frame time (MinecraftClient.render), culling off vs on, alternating to even out drift.
            double[] ms = new double[6];
            for (int round = 0; round < ms.length; round++) {
                boolean on = round % 2 == 1;
                ctx.runOnClient(client -> OcclusionCulling.enabled = on);
                ctx.waitTicks(20);
                ctx.runOnClient(client -> FrameTimer.reset());
                ctx.waitTicks(100);
                ms[round] = ctx.computeOnClient(client -> FrameTimer.meanMs());
            }
            ctx.runOnClient(client -> OcclusionCulling.enabled = true);
            double off = (ms[0] + ms[2] + ms[4]) / 3, on = (ms[1] + ms[3] + ms[5]) / 3;
            LOG.info("[occlusion] frame ms off {} {} {} | on {} {} {} | mean off {} on {} ({}% less)",
                    fmt(ms[0]), fmt(ms[2]), fmt(ms[4]), fmt(ms[1]), fmt(ms[3]), fmt(ms[5]), fmt(off), fmt(on),
                    fmt(100 * (off - on) / off));
            ctx.takeScreenshot("bimbimbambam-occlusion-after");

            // Particles: a cell behind the wall is hidden, one in the open is not; then frame time with a
            // dense particle cloud behind the wall, culling off vs on.
            server.runCommand("kill @e[type=minecraft:pig]");
            server.runCommand("execute at @p run fill ~-12 ~ ~10 ~12 ~ ~16 minecraft:air");
            String cells = ctx.computeOnClient(client -> {
                var cam = client.gameRenderer.getCamera().getCameraPos();
                var p = client.player;
                return OcclusionCulling.isParticleVisible(p.getX(), p.getY() + 1.5, p.getZ() + 20, cam.x, cam.y, cam.z)
                        + " " + OcclusionCulling.isParticleVisible(p.getX() + 1.5, p.getY() + 1.5, p.getZ() + 3,
                        cam.x, cam.y, cam.z);
            });
            LOG.info("[occlusion] particle cell behind wall / in the open visible: {}", cells);
            if (!"false true".equals(cells)) throw new AssertionError("particle cells: " + cells);
            double[] pms = new double[6];
            for (int round = 0; round < pms.length; round++) {
                boolean pOn = round % 2 == 1;
                ctx.runOnClient(client -> OcclusionCulling.enabled = pOn);
                for (int i = 0; i < 6; i++) {
                    server.runCommand("execute at @p run particle minecraft:end_rod ~ ~4 ~20 8 4 6 0 4000 force");
                    if (i == 1) ctx.runOnClient(client -> FrameTimer.reset());
                    ctx.waitTicks(20);
                }
                pms[round] = ctx.computeOnClient(client -> FrameTimer.meanMs());
            }
            ctx.runOnClient(client -> OcclusionCulling.enabled = true);
            double poff = (pms[0] + pms[2] + pms[4]) / 3, pon = (pms[1] + pms[3] + pms[5]) / 3;
            LOG.info("[occlusion] particles frame ms off {} {} {} | on {} {} {} | mean off {} on {} ({}% less)",
                    fmt(pms[0]), fmt(pms[2]), fmt(pms[4]), fmt(pms[1]), fmt(pms[3]), fmt(pms[5]), fmt(poff), fmt(pon),
                    fmt(100 * (poff - pon) / poff));
            ctx.runOnClient(client -> OcclusionCulling.enabled = false);
            ctx.waitTicks(2);
            ctx.takeScreenshot("bimbimbambam-particles-off");
            ctx.runOnClient(client -> OcclusionCulling.enabled = true);
            ctx.waitTicks(2);
            ctx.takeScreenshot("bimbimbambam-particles-on");
        }
    }

    private static String fmt(double v) {
        return String.format(java.util.Locale.ROOT, "%.2f", v);
    }
}
