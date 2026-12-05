package dev.bimbimbambam.gametest;

import org.lwjgl.glfw.GLFW;

import dev.bimbimbambam.client.BimbimbambamClient;
import dev.bimbimbambam.client.feature.FeatureSettings;
import dev.bimbimbambam.client.feature.FeatureSettings.ModuleConfig;
import dev.bimbimbambam.client.module.Category;
import dev.bimbimbambam.client.ui.ClickGuiScreen;
import dev.bimbimbambam.client.ui.HudEditorScreen;
import dev.bimbimbambam.client.ui.Ui.Rect;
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
                    f.crosshair, f.targetAura, f.hitParticles, f.fullbright, f.noHurtCam, f.lowFire, f.clearWeather, f.timeChanger, f.zoom,
                    f.autoSprint, f.chatTimestamps}) {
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
            world.getServer().runCommand("execute at @p run summon minecraft:armor_stand ~1 ~ ~4 "
                    + "{equipment:{head:{id:\"minecraft:golden_helmet\"},mainhand:{id:\"minecraft:iron_sword\"}}}");
            // A wall far ahead (player faces +Z) as a reference for the zoom screenshots.
            world.getServer().runCommand("fill ~-2 ~ ~24 ~2 ~4 ~24 minecraft:diamond_block");
            ctx.waitTicks(20);
            ctx.runOnClient(client -> {
                for (var e : client.world.getEntities()) {
                    if (e instanceof net.minecraft.entity.decoration.ArmorStandEntity stand) {
                        dev.bimbimbambam.client.feature.ClientState.onAttack(stand);
                        f0().hitParticles.amount = 30;
                        dev.bimbimbambam.client.feature.HitParticles.onHit(BimbimbambamClient.settings(), stand);
                    }
                }
            });
            ctx.waitTick();
            // Exercises the chat-timestamp mixin.
            ctx.runOnClient(client -> client.inGameHud.getChatHud().addMessage(
                    net.minecraft.text.Text.literal("chat timestamp check")));
            ctx.waitTick();
            ctx.takeScreenshot("bimbimbambam-hud");
            ctx.waitTicks(7); // ring at another height
            ctx.takeScreenshot("bimbimbambam-target-aura");
            for (var style : new dev.bimbimbambam.client.feature.FeatureSettings.TargetAuraConfig.Style[] {
                    dev.bimbimbambam.client.feature.FeatureSettings.TargetAuraConfig.Style.ORBIT,
                    dev.bimbimbambam.client.feature.FeatureSettings.TargetAuraConfig.Style.HALO,
                    dev.bimbimbambam.client.feature.FeatureSettings.TargetAuraConfig.Style.PULSE,
                    dev.bimbimbambam.client.feature.FeatureSettings.TargetAuraConfig.Style.HELIX}) {
                ctx.runOnClient(client -> {
                    f0().targetHud.enabled = false; // it sits over the target; aura only here
                    f0().targetAura.style = style;
                    for (var e : client.world.getEntities()) {
                        if (e instanceof net.minecraft.entity.decoration.ArmorStandEntity stand) {
                            dev.bimbimbambam.client.feature.ClientState.onAttack(stand);
                            f0().hitParticles.style = dev.bimbimbambam.client.feature.FeatureSettings.HitParticlesConfig.Style
                                    .values()[style.ordinal() * 2 % 10];
                            dev.bimbimbambam.client.feature.HitParticles.onHit(BimbimbambamClient.settings(), stand);
                        }
                    }
                });
                ctx.waitTicks(3);
                ctx.takeScreenshot("bimbimbambam-aura-" + style.name().toLowerCase());
            }
            ctx.runOnClient(client -> {
                f0().targetHud.enabled = true;
                f0().targetAura.style = dev.bimbimbambam.client.feature.FeatureSettings.TargetAuraConfig.Style.RING;
            });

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

            // A debug line set to "always show" (F3 closed) must not hide the HUD (a player's bug report).
            ctx.runOnClient(client -> client.debugHudEntryList.setEntryVisibility(
                    net.minecraft.client.gui.hud.debug.DebugHudEntries.FPS,
                    net.minecraft.client.gui.hud.debug.DebugHudEntryVisibility.ALWAYS_ON));
            ctx.waitTicks(5);
            int drawnWithDebugLine = ctx.computeOnClient(client -> BimbimbambamClient.hud().drawn());
            ctx.takeScreenshot("bimbimbambam-hud-debug-line");
            ctx.runOnClient(client -> client.debugHudEntryList.setEntryVisibility(
                    net.minecraft.client.gui.hud.debug.DebugHudEntries.FPS,
                    net.minecraft.client.gui.hud.debug.DebugHudEntryVisibility.IN_OVERLAY));
            if (drawnWithDebugLine == 0) throw new AssertionError("an always-on debug line hides the HUD");

            // Combat modules: ESP (2D box) on a second player is not possible in singleplayer, so this
            // only checks that the combat hooks (render, HUD, mixins) run without crashing.
            ctx.runOnClient(client -> {
                BimbimbambamClient.settings().esp.enabled = true;
                BimbimbambamClient.settings().noslow.enabled = true;
                BimbimbambamClient.settings().crit.enabled = true;
            });
            ctx.waitTicks(5);
            ctx.takeScreenshot("bimbimbambam-combat-on");
            ctx.runOnClient(client -> {
                BimbimbambamClient.settings().esp.enabled = false;
                BimbimbambamClient.settings().noslow.enabled = false;
                BimbimbambamClient.settings().crit.enabled = false;
            });

            // Ported visuals: swing animation + view model, jump circle, title size, scoreboard.
            world.getServer().runCommand("scoreboard objectives add bbtest dummy \"Bambam\"");
            world.getServer().runCommand("scoreboard objectives setdisplay sidebar bbtest");
            world.getServer().runCommand("scoreboard players set Kills bbtest 3");
            world.getServer().runCommand("scoreboard players set Coins bbtest 250");
            world.getServer().runCommand("title @a times 0 100 0");
            world.getServer().runCommand("title @a title \"Title Size\"");
            ctx.runOnClient(client -> {
                FeatureSettings f = f0();
                f.animations.enabled = true;
                f.animations.swing = dev.bimbimbambam.client.feature.SwingAnimation.SPIN;
                f.viewModel.enabled = true;
                f.viewModel.right.offX = -20;
                f.viewModel.right.scale = 80;
                f.jumpCircles.enabled = true;
                f.jumpCircles.lifetimeMs = 3000;
                f.titleSize.enabled = true;
                f.scoreboard.enabled = true;
                f.scoreboard.x = 0.5f;
                f.scoreboard.y = 1f;
                f.hitSound.enabled = true;
                f.hitSound.timing = dev.bimbimbambam.client.feature.FeatureSettings.HitSoundConfig.Timing.INSTANT;
                dev.bimbimbambam.client.feature.HitSound.preview();
                BimbimbambamClient.jumpCircles().spawn(client.player.getEntityPos().add(0, 0, 2));
            });
            ctx.waitTicks(10);
            ctx.runOnClient(client -> client.player.swingHand(net.minecraft.util.Hand.MAIN_HAND));
            ctx.waitTicks(3);
            ctx.takeScreenshot("bimbimbambam-ported-visuals");
            ctx.runOnClient(client -> {
                f0().scoreboard.enabled = false;
                f0().titleSize.enabled = false;
            });
            ctx.waitTicks(3);
            ctx.takeScreenshot("bimbimbambam-ported-visuals-off");
            world.getServer().runCommand("title @a clear");
            ctx.runOnClient(client -> {
                f0().scoreboard.enabled = true;
                f0().viewModel.enabled = false;
                f0().animations.enabled = false;
            });

            // Menu key opens the click GUI.
            // Keys are polled once per tick, so hold for a few ticks (a real press lasts longer than a tick).
            ctx.getInput().holdKeyFor(GLFW.GLFW_KEY_P, 3);
            ctx.waitForScreen(ClickGuiScreen.class);
            ctx.waitTicks(5);
            for (int tab = 0; tab <= Category.values().length; tab++) {
                clickTab(ctx, tab);
                ctx.waitTicks(8);
                ctx.takeScreenshot("bimbimbambam-gui-tab" + tab);
            }

            // Combat module settings: right-click the AutoMace card (decimal slider, choices, keys).
            clickTab(ctx, Category.COMBAT.ordinal());
            ctx.waitTicks(3);
            rightClickRect(ctx, gui -> gui.cardRect(3));
            ctx.waitTicks(8);
            ctx.takeScreenshot("bimbimbambam-gui-combat-settings");
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            ctx.waitTicks(2);

            // Turning a module on with a click shows it on the HUD (players reported "nothing shows").
            clickTab(ctx, Category.HUD.ordinal());
            ctx.waitTicks(3);
            ctx.runOnClient(client -> {
                FeatureSettings f = f0();
                for (ModuleConfig c : new ModuleConfig[] {f.watermark, f.arrayList, f.fps, f.cps, f.coords, f.ping,
                        f.speed, f.clock, f.server, f.keystrokes, f.armor, f.potions, f.targetHud}) {
                    c.enabled = false;
                }
            });
            ctx.waitTicks(3);
            clickRect(ctx, gui -> gui.cardRect(0));
            ctx.waitTicks(3);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            ctx.waitTicks(10);
            boolean shown = ctx.computeOnClient(client -> !dev.bimbimbambam.client.hud.HudRenderer.layout(
                    client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight(), client,
                    client.textRenderer, BimbimbambamClient.hud().elements(), false).isEmpty());
            ctx.takeScreenshot("bimbimbambam-hud-after-toggle");
            if (!shown) throw new AssertionError("a module switched on in the GUI is not on the HUD");
            ctx.getInput().holdKeyFor(GLFW.GLFW_KEY_P, 3);
            ctx.waitForScreen(ClickGuiScreen.class);
            ctx.waitTicks(5);

            // Module settings inside the window: right-click the first card of the HUD page.
            clickTab(ctx, Category.HUD.ordinal());
            ctx.waitTicks(3);
            double[] card = ctx.computeOnClient(client -> {
                Rect r = ((ClickGuiScreen) client.currentScreen).cardRect(1); // module list
                double f = client.getWindow().getScaleFactor();
                return new double[] {(r.x() + r.w() / 2.0) * f, (r.y() + r.h() / 2.0) * f};
            });
            ctx.getInput().setCursorPos(card[0], card[1]);
            ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
            ctx.waitTicks(8);
            ctx.takeScreenshot("bimbimbambam-gui-settings");
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            ctx.waitTicks(2);

            // Type to search.
            ctx.getInput().typeChars("zo");
            ctx.waitTicks(8);
            ctx.takeScreenshot("bimbimbambam-gui-search");
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
            ctx.waitTicks(2);

            clickEditorRow(ctx);
            ctx.waitForScreen(HudEditorScreen.class);
            ctx.waitTicks(3);
            ctx.takeScreenshot("bimbimbambam-hud-editor");
            ctx.setScreen(() -> null);
        }
    }

    /** Clicks the centre of a rect the click GUI reports, in scaled GUI pixels. */
    private static void clickRect(ClientGameTestContext ctx, java.util.function.Function<ClickGuiScreen, Rect> which) {
        double[] p = ctx.computeOnClient(client -> {
            Rect r = which.apply((ClickGuiScreen) client.currentScreen);
            double f = client.getWindow().getScaleFactor();
            return new double[] {(r.x() + r.w() / 2.0) * f, (r.y() + r.h() / 2.0) * f};
        });
        click(ctx, p[0], p[1]);
    }

    private static void rightClickRect(ClientGameTestContext ctx, java.util.function.Function<ClickGuiScreen, Rect> which) {
        double[] p = ctx.computeOnClient(client -> {
            Rect r = which.apply((ClickGuiScreen) client.currentScreen);
            double f = client.getWindow().getScaleFactor();
            return new double[] {(r.x() + r.w() / 2.0) * f, (r.y() + r.h() / 2.0) * f};
        });
        ctx.getInput().setCursorPos(p[0], p[1]);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_RIGHT);
    }

    private static void clickTab(ClientGameTestContext ctx, int tab) {
        clickRect(ctx, gui -> gui.navRect(tab));
    }

    private static void clickEditorRow(ClientGameTestContext ctx) {
        clickRect(ctx, ClickGuiScreen::editorButton);
    }

    private static void click(ClientGameTestContext ctx, double x, double y) {
        ctx.getInput().setCursorPos(x, y);
        ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    private static FeatureSettings f0() {
        return BimbimbambamClient.settings().features;
    }
}
