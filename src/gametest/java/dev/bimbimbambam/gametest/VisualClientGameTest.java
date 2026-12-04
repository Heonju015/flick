package dev.bimbimbambam.gametest;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.feature.FeatureSettings;
import dev.bimbimbambam.client.feature.FeatureSettings.ModuleConfig;
import dev.bimbimbambam.client.ui.ClickGuiScreen;
import dev.bimbimbambam.client.ui.HudEditorScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * Boots the real client, turns every visual module on, joins a flat world and screenshots the
 * HUD, each click-GUI tab, the HUD editor and the zoom. A missing mixin target fails here
 * (mixins apply when their classes load), not in the player's game.
 */
public final class VisualClientGameTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.runOnClient(client -> {
            FeatureSettings f = BimbimbambamClient.settings().features;
            for (ModuleConfig c : new ModuleConfig[] {f.watermark, f.arrayList, f.fps, f.cps, f.coords, f.ping,
                    f.speed, f.clock, f.server, f.keystrokes, f.armor, f.potions, f.targetHud, f.notifications,
                    f.crosshair, f.fullbright, f.noHurtCam, f.lowFire, f.clearWeather, f.timeChanger, f.zoom,
                    f.autoSprint, f.chatTimestamps, f.fpsSaver, f.entityCulling, f.blockEntityCulling, f.particles}) {
                c.enabled = true;
            }
        });

        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getClientWorld().waitForChunksRender();
            // Xvfb has no window manager, so the window never gets focus; the mod (like vanilla
            // input) ignores keys while unfocused. A real player's window is focused.
            ctx.runOnClient(client -> client.onWindowFocusChanged(true));
            // Armor, an effect and a target for the armor / potion / target HUDs.
            world.getServer().runCommand("item replace entity @a armor.head with minecraft:diamond_helmet");
            world.getServer().runCommand("item replace entity @a armor.chest with minecraft:iron_chestplate");
            world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:diamond_sword");
            world.getServer().runCommand("effect give @a minecraft:speed 120 1");
            world.getServer().runCommand("summon minecraft:armor_stand ~ ~ ~3");
            // A wall far ahead (player faces +Z) as a reference for the zoom screenshots.
            world.getServer().runCommand("fill ~-2 ~ ~24 ~2 ~4 ~24 minecraft:diamond_block");
            ctx.waitTicks(20);
            checkPerformancePreset(ctx);
            ctx.runOnClient(client -> {
                for (var e : client.world.getEntities()) {
                    if (e instanceof net.minecraft.entity.decoration.ArmorStandEntity stand) {
                        dev.bimbimbambam.client.feature.ClientState.onAttack(stand);
                    }
                }
            });
            ctx.waitTick();
            // Exercises the chat-timestamp mixin.
            ctx.runOnClient(client -> client.inGameHud.getChatHud().addMessage(
                    net.minecraft.text.Text.literal("chat timestamp check")));
            ctx.waitTick();
            ctx.takeScreenshot("bimbimbambam-hud");

            // Hold W + left-click + jump for keystrokes/CPS.
            ctx.getInput().holdKey(GLFW.GLFW_KEY_W);
            ctx.getInput().holdKey(GLFW.GLFW_KEY_SPACE);
            ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
            ctx.waitTicks(3);
            ctx.takeScreenshot("bimbimbambam-keystrokes");
            ctx.getInput().releaseKey(GLFW.GLFW_KEY_W);
            ctx.getInput().releaseKey(GLFW.GLFW_KEY_SPACE);

            // Zoom: HUD hidden so only the world differs between the two shots.
            ctx.runOnClient(client -> client.options.hudHidden = true);
            ctx.waitTicks(2);
            ctx.takeScreenshot("bimbimbambam-zoom-off");
            ctx.getInput().holdKey(GLFW.GLFW_KEY_C);
            ctx.waitTicks(10);
            ctx.takeScreenshot("bimbimbambam-zoom-on");
            ctx.getInput().releaseKey(GLFW.GLFW_KEY_C);
            ctx.runOnClient(client -> client.options.hudHidden = false);
            ctx.waitTicks(10);

            // Menu key opens the click GUI.
            // Keys are polled once per tick, so hold for a few ticks (a real press lasts longer than a tick).
            ctx.getInput().holdKeyFor(GLFW.GLFW_KEY_P, 3);
            ctx.waitForScreen(ClickGuiScreen.class);
            ctx.waitTicks(5);
            for (int tab = 0; tab < 5; tab++) {
                clickTab(ctx, tab);
                ctx.waitTicks(3);
                ctx.takeScreenshot("bimbimbambam-gui-tab" + tab);
            }

            // CLIENT tab is open: its last row opens the HUD editor.
            clickEditorRow(ctx);
            ctx.waitForScreen(HudEditorScreen.class);
            ctx.waitTicks(3);
            ctx.takeScreenshot("bimbimbambam-hud-editor");
            ctx.setScreen(() -> null);
        }
    }

    /** The FPS preset changes the video settings and puts the player's own back when switched off. */
    private static void checkPerformancePreset(ClientGameTestContext ctx) {
        ctx.runOnClient(client -> {
            var o = client.options;
            o.getCloudRenderMode().setValue(net.minecraft.client.option.CloudRenderMode.FANCY);
            o.getEntityShadows().setValue(true);
            o.getBiomeBlendRadius().setValue(2);
            var preset = new dev.bimbimbambam.client.module.feature.PerformancePresetModule(
                    BimbimbambamClient.settings(), new dev.bimbimbambam.client.SettingsStore());
            preset.setEnabled(true);
            check(o.getCloudRenderMode().getValue() == net.minecraft.client.option.CloudRenderMode.OFF, "clouds off");
            check(!o.getEntityShadows().getValue(), "shadows off");
            check(o.getBiomeBlendRadius().getValue() == 0, "biome blend 0");
            preset.setEnabled(false);
            check(o.getCloudRenderMode().getValue() == net.minecraft.client.option.CloudRenderMode.FANCY, "clouds restored");
            check(o.getEntityShadows().getValue(), "shadows restored");
            check(o.getBiomeBlendRadius().getValue() == 2, "biome blend restored");
        });
    }

    private static void check(boolean condition, String what) {
        if (!condition) throw new AssertionError("FPS preset: " + what);
    }

    /** Mirrors ClickGuiScreen/BaseScreen layout to find a tab's centre, in scaled GUI pixels. */
    private static double[] layout(ClientGameTestContext ctx) {
        return ctx.computeOnClient(client -> {
            int w = client.getWindow().getScaledWidth(), h = client.getWindow().getScaledHeight();
            int visible = Math.max(3, Math.min(6, (h - 38 - 24 - 24 - 24) / 38));
            int content = 24 + Math.max(visible * 38, 5 * 26) + 4;
            int panelH = 38 + content + 24;
            int px = (w - 300) / 2, py = (h - panelH) / 2;
            return new double[] {px, py, client.getWindow().getScaleFactor()};
        });
    }

    private static void clickTab(ClientGameTestContext ctx, int tab) {
        double[] l = layout(ctx);
        int tw = 280 / 5;
        double x = l[0] + 10 + tab * tw + tw / 2.0, y = l[1] + 38 + 4 + 8;
        click(ctx, x * l[2], y * l[2]);
    }

    private static void clickEditorRow(ClientGameTestContext ctx) {
        double[] l = layout(ctx);
        // Rows start below the tabs; the HUD editor row follows the 4 option rows. Click its "Open" button.
        double x = l[0] + 300 - 14 - 45, y = l[1] + 38 + 24 + 4 * 26 + 13;
        click(ctx, x * l[2], y * l[2]);
    }

    private static void click(ClientGameTestContext ctx, double x, double y) {
        ctx.getInput().setCursorPos(x, y);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }
}
